package lt.unwalked

import android.content.Context
import androidx.room.withTransaction
import com.uber.h3core.H3Core
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import lt.unwalked.core.error.ErrorReporter
import lt.unwalked.core.network.NetworkModule
import lt.unwalked.core.network.SafeApiCall
import lt.unwalked.core.network.UnwalkedApi
import lt.unwalked.core.session.KeystoreTokenStore
import lt.unwalked.core.session.TokenStore
import lt.unwalked.core.ui.map.MapStyle
import lt.unwalked.data.account.Accounts
import lt.unwalked.data.auth.AuthRepository
import lt.unwalked.data.auth.GoogleSignIn
import lt.unwalked.data.auth.RemoteAuthRepository
import lt.unwalked.data.feedback.FeedbackRepository
import lt.unwalked.data.feedback.VisitQuestions
import lt.unwalked.data.history.Cells
import lt.unwalked.data.history.HistoryRepository
import lt.unwalked.data.local.UnwalkedDatabase
import lt.unwalked.data.photos.PhotoPrefetch
import lt.unwalked.data.photos.PlacePhotos
import lt.unwalked.data.places.KnownAreas
import lt.unwalked.data.places.PlacesRepository
import lt.unwalked.data.places.RemotePlacesRepository
import lt.unwalked.data.places.StoredAreas
import lt.unwalked.data.route.ActiveWalkStore
import lt.unwalked.data.route.RemoteRouteRepository
import lt.unwalked.data.route.RouteRepository
import lt.unwalked.data.settings.Preferences
import lt.unwalked.data.settings.ThemeMode
import lt.unwalked.data.settings.ThemePreference
import lt.unwalked.data.share.RemoteShareRepository
import lt.unwalked.data.share.ShareRepository
import lt.unwalked.data.streets.CachedTileSource
import lt.unwalked.data.streets.WalkedStreets
import lt.unwalked.domain.recommendation.CandidateCells
import lt.unwalked.domain.route.LatLon
import lt.unwalked.domain.route.WalkRoute
import lt.unwalked.domain.stats.Gazetteer
import lt.unwalked.domain.tracking.Streak
import lt.unwalked.tracking.GapWatch
import lt.unwalked.tracking.LocationService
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
    val shownSince = MutableStateFlow(0L)
    val dataVersion = MutableStateFlow(0)
    val askVisit = MutableStateFlow<Long?>(null)
    val background = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val accounts by lazy { Accounts(appContext.getSharedPreferences("accounts", Context.MODE_PRIVATE)) }
    private val opened = mutableMapOf<String, Account>()
    val account: Account get() = synchronized(opened) { opened.getOrPut(accounts.suffix) { Account(accounts.suffix) } }
    private val mutableGuest by lazy { MutableStateFlow(accounts.guest) }
    val guest: StateFlow<Boolean> get() = mutableGuest
    val choosingAccount = MutableStateFlow(false)

    fun useDark(dark: Boolean) = theme.setTheme(if (dark) ThemeMode.Dark else ThemeMode.Light)

    fun openLastAccount() {
        if (!accounts.known) tokens.read()?.let { accounts.switchTo(it.email) }
    }

    fun continueAsGuest() {
        changeAccount { accounts.continueAsGuest() }
        mutableGuest.value = true
        choosingAccount.value = false
    }

    private fun signedIn(email: String) {
        changeAccount { accounts.switchTo(email) }
        mutableGuest.value = false
        choosingAccount.value = false
    }

    private fun changeAccount(change: () -> Boolean) {
        val previous = account
        if (!change()) return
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
        chosenStreets.forget()
        photos.forget()
    }

    private val tokens: TokenStore by lazy { KeystoreTokenStore(appContext) }
    private val http: OkHttpClient by lazy { NetworkModule.okHttp(tokens, BuildConfig.DEBUG) }
    private val api: UnwalkedApi by lazy { NetworkModule.api(BuildConfig.API_BASE_URL, http) }
    private val call by lazy { SafeApiCall(NetworkModule.json) }

    val auth: AuthRepository by lazy { RemoteAuthRepository(api, call, tokens, onSignedIn = ::signedIn) }
    val googleSignIn: GoogleSignIn? by lazy { BuildConfig.GOOGLE_CLIENT_ID.takeIf { it.isNotEmpty() }?.let(::GoogleSignIn) }
    val history: HistoryRepository get() = account.history
    val knownAreas: KnownAreas by lazy { StoredAreas(appContext.getSharedPreferences("areas", Context.MODE_PRIVATE)) }
    val places: PlacesRepository by lazy { RemotePlacesRepository(api, call, h3, known = knownAreas) }
    val photos: PlacePhotos by lazy { PlacePhotos(BuildConfig.MAPILLARY_TOKEN, appContext.getSharedPreferences("photos", Context.MODE_PRIVATE)) }
    val photoPrefetch: PhotoPrefetch get() = PhotoPrefetch(appContext, history, places, CandidateCells(h3, Cells.NEAR_QUERY_RESOLUTION), photos, near = history::lastKnownPosition)
    val routes: RouteRepository by lazy { RemoteRouteRepository(api, call) }
    val shares: ShareRepository by lazy { RemoteShareRepository(api, call, { preferences.addSharedLink(it) }, { preferences.removeSharedLink(it) }) }
    val gazetteer: Gazetteer by lazy { appContext.assets.open("cities.tsv").bufferedReader().useLines { Gazetteer.parse(it) } }
    private val streetTiles by lazy { CachedTileSource(OkHttpClient(), File(appContext.cacheDir, "streets"), MapStyle.TILES) }
    val walkedStreets: WalkedStreets by lazy { WalkedStreets(streetTiles, File(appContext.cacheDir, "walked")) }
    val chosenStreets: WalkedStreets by lazy { WalkedStreets(streetTiles) }
    val feedback: FeedbackRepository get() = account.feedback
    val gapWatch: GapWatch get() = GapWatch(appContext, preferences, history.lastLiveFix)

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
