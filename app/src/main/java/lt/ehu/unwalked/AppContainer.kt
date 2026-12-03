package lt.ehu.unwalked

import android.content.Context
import androidx.room.withTransaction
import com.uber.h3core.H3Core
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import lt.ehu.unwalked.core.error.ErrorReporter
import lt.ehu.unwalked.core.network.NetworkModule
import lt.ehu.unwalked.core.network.SafeApiCall
import lt.ehu.unwalked.core.network.UnwalkedApi
import lt.ehu.unwalked.core.session.KeystoreTokenStore
import lt.ehu.unwalked.core.session.TokenStore
import lt.ehu.unwalked.core.ui.map.MapStyle
import lt.ehu.unwalked.data.account.Accounts
import lt.ehu.unwalked.data.auth.AuthRepository
import lt.ehu.unwalked.data.auth.RemoteAuthRepository
import lt.ehu.unwalked.data.feedback.FeedbackRepository
import lt.ehu.unwalked.data.feedback.VisitQuestions
import lt.ehu.unwalked.data.history.Cells
import lt.ehu.unwalked.data.history.HistoryRepository
import lt.ehu.unwalked.data.local.UnwalkedDatabase
import lt.ehu.unwalked.data.photos.PhotoPrefetch
import lt.ehu.unwalked.data.photos.PlacePhotos
import lt.ehu.unwalked.data.places.KnownAreas
import lt.ehu.unwalked.data.places.PlacesRepository
import lt.ehu.unwalked.data.places.RemotePlacesRepository
import lt.ehu.unwalked.data.places.StoredAreas
import lt.ehu.unwalked.data.route.ActiveWalkStore
import lt.ehu.unwalked.data.route.RemoteRouteRepository
import lt.ehu.unwalked.data.route.RouteRepository
import lt.ehu.unwalked.data.settings.Preferences
import lt.ehu.unwalked.data.settings.ThemePreference
import lt.ehu.unwalked.data.streets.CachedTileSource
import lt.ehu.unwalked.data.streets.WalkedStreets
import lt.ehu.unwalked.domain.recommendation.CandidateCells
import lt.ehu.unwalked.domain.route.LatLon
import lt.ehu.unwalked.domain.route.WalkRoute
import lt.ehu.unwalked.domain.stats.Gazetteer
import lt.ehu.unwalked.domain.stats.Period
import lt.ehu.unwalked.domain.tracking.Streak
import lt.ehu.unwalked.tracking.LocationService
import okhttp3.OkHttpClient

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val h3: H3Core get() = Cells.h3
    val database: UnwalkedDatabase get() = account.database
    val preferences: Preferences get() = account.preferences
    val theme: ThemePreference by lazy { ThemePreference(appContext) }
    val errors = ErrorReporter()
    val activeWalk: MutableStateFlow<WalkRoute?> get() = account.activeWalk
    val shownStreaks = MutableStateFlow<List<Streak>>(emptyList())
    val mapFocus = MutableStateFlow<LatLon?>(null)
    val mapPeriod = MutableStateFlow(Period.Month)
    val shownSince = MutableStateFlow(0L)
    val dataVersion = MutableStateFlow(0)
    val askVisit = MutableStateFlow<Long?>(null)
    val background = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val accounts by lazy { Accounts(appContext.getSharedPreferences("accounts", Context.MODE_PRIVATE)) }
    private val opened = mutableMapOf<String, Account>()
    val account: Account get() = synchronized(opened) { opened.getOrPut(accounts.suffix) { Account(accounts.suffix) } }

    fun openLastAccount() {
        if (!accounts.known) tokens.read()?.let { accounts.switchTo(it.email) }
    }

    private fun signedIn(email: String) {
        val previous = account
        if (!accounts.switchTo(email)) return
        if (previous.preferences.recording.value) {
            LocationService.stop(appContext)
            previous.preferences.setRecording(false)
        }
        askVisit.value = null
        dataVersion.value++
        background.launch {
            forgetCaches()
            history.applyRetention(preferences.retention.value.days)
        }
    }

    suspend fun forgetDerived() {
        activeWalk.value = null
        forgetCaches()
    }

    private suspend fun forgetCaches() {
        mapFocus.value = null
        shownStreaks.value = emptyList()
        knownAreas.clear()
        walkedStreets.forget()
        photos.forget()
    }

    private val tokens: TokenStore by lazy { KeystoreTokenStore(appContext) }
    private val http: OkHttpClient by lazy { NetworkModule.okHttp(tokens, BuildConfig.DEBUG) }
    private val api: UnwalkedApi by lazy { NetworkModule.api(BuildConfig.API_BASE_URL, http) }
    private val call by lazy { SafeApiCall(NetworkModule.json) }

    val auth: AuthRepository by lazy { RemoteAuthRepository(api, call, tokens, onSignedIn = ::signedIn) }
    val history: HistoryRepository get() = account.history
    val knownAreas: KnownAreas by lazy { StoredAreas(appContext.getSharedPreferences("areas", Context.MODE_PRIVATE)) }
    val places: PlacesRepository by lazy { RemotePlacesRepository(api, call, h3, known = knownAreas) }
    val photos: PlacePhotos by lazy { PlacePhotos(BuildConfig.MAPILLARY_TOKEN, appContext.getSharedPreferences("photos", Context.MODE_PRIVATE)) }
    val photoPrefetch: PhotoPrefetch get() = PhotoPrefetch(appContext, history, places, CandidateCells(h3, Cells.NEAR_QUERY_RESOLUTION), photos, near = history::lastKnownPosition)
    val routes: RouteRepository by lazy { RemoteRouteRepository(api, call) }
    val gazetteer: Gazetteer by lazy { appContext.assets.open("cities.tsv").bufferedReader().useLines { Gazetteer.parse(it) } }
    val walkedStreets: WalkedStreets by lazy { WalkedStreets(CachedTileSource(OkHttpClient(), File(appContext.cacheDir, "streets"), MapStyle.TILES), File(appContext.cacheDir, "walked")) }
    val feedback: FeedbackRepository get() = account.feedback

    inner class Account(val suffix: String) {
        val database: UnwalkedDatabase by lazy { UnwalkedDatabase.create(appContext, suffix) }
        val preferences: Preferences by lazy { Preferences(appContext, suffix) }
        val history: HistoryRepository by lazy { HistoryRepository(appContext, database.tracks(), h3) { block -> database.withTransaction { block() } } }
        val feedback: FeedbackRepository by lazy {
            FeedbackRepository(database.feedbackOutbox(), api, call, consent = { preferences.studyConsent.value }, ask = VisitQuestions(appContext)::ask)
        }
        val activeWalk: MutableStateFlow<WalkRoute?> by lazy {
            val store = ActiveWalkStore(File(appContext.filesDir, "walk$suffix.json"))
            val saved = store.load()
            MutableStateFlow(saved).also { walk ->
                background.launch(Dispatchers.IO) {
                    var last = saved
                    walk.collect {
                        if (it != last) store.save(it)
                        last = it
                    }
                }
            }
        }
    }
}
