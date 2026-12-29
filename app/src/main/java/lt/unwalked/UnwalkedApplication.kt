package lt.unwalked

import android.app.Application
import coil3.SingletonImageLoader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import lt.unwalked.core.error.launchCatching
import lt.unwalked.data.photos.PhotoLoader
import org.maplibre.android.MapLibre
import timber.log.Timber

class UnwalkedApplication : Application() {
    lateinit var container: AppContainer
        private set

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        if (BuildConfig.DEBUG) Timber.plant(Timber.DebugTree())
        container = AppContainer(this)
        container.openLastAccount()
        SingletonImageLoader.setSafe(PhotoLoader::create)
        MapLibre.getInstance(this)
        scope.launchCatching(container.errors) {
            container.history.applyRetention(container.preferences.retention.value.days)
            container.feedback.checkVisits(container.history.stays())
            container.feedback.flush()
        }
        scope.launchCatching(container.errors) {
            delay(PREFETCH_DELAY_MILLIS)
            container.photoPrefetch.warm()
        }
    }
}

private const val PREFETCH_DELAY_MILLIS = 2_000L
