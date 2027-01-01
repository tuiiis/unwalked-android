package lt.unwalked.feature.privacy

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import java.io.InputStream
import java.io.OutputStream
import java.text.NumberFormat
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import lt.unwalked.core.error.ErrorReporter
import lt.unwalked.core.error.Outcome
import lt.unwalked.core.error.launchCatching
import lt.unwalked.data.auth.AuthRepository
import lt.unwalked.data.feedback.FeedbackRepository
import lt.unwalked.data.history.HistoryRepository
import lt.unwalked.data.history.SampleWalks
import lt.unwalked.data.local.FeedbackOutboxDao
import lt.unwalked.data.local.HiddenPlaceDao
import lt.unwalked.data.settings.AppDataExport
import lt.unwalked.data.settings.Preferences
import lt.unwalked.data.settings.Retention
import lt.unwalked.data.settings.ThemeMode
import lt.unwalked.data.share.SharedLink
import lt.unwalked.domain.route.LatLon
import timber.log.Timber

enum class LongTask(val title: String, val body: String, val cancelled: String, val failed: String) {
    Timeline("Importing Google Timeline", "This can take a minute. Keep the app open.", "Import cancelled. Nothing was added.", "Could not read this file. Choose the Timeline.json exported from Android settings."),
    Sample("Generating sample walks", "Building walks on real streets around you and in 5 capitals. This takes a minute or two. Keep the app open.", "Generation cancelled. Nothing was added.", "Could not build sample walks. Check the internet connection and try again."),
}

data class PrivacyUiState(
    val email: String? = null,
    val guest: Boolean = false,
    val studyConsent: Boolean = false,
    val recording: Boolean = false,
    val retention: Retention = Retention.Forever,
    val busy: Boolean = false,
    val task: LongTask? = null,
    val sharedLinks: List<SharedLink> = emptyList(),
)

class PrivacyViewModel(
    private val preferences: Preferences,
    private val history: HistoryRepository,
    private val auth: AuthRepository,
    private val outbox: FeedbackOutboxDao,
    private val hidden: HiddenPlaceDao,
    private val errors: ErrorReporter,
    private val stopRecording: () -> Unit,
    private val sample: SampleWalks,
    private val forgetAreas: suspend () -> Unit = {},
    private val changed: () -> Unit = {},
    private val endWalk: () -> Unit = {},
    private val startingPoint: suspend () -> LatLon? = { null },
    private val discardRecording: () -> Unit = stopRecording,
    private val restart: () -> Unit = {},
    private val now: () -> Long = System::currentTimeMillis,
    private val theme: () -> ThemeMode = { ThemeMode.System },
    private val removeLink: suspend (SharedLink) -> Outcome<Unit> = { Outcome.Success(Unit) },
) : ViewModel() {
    private val busy = MutableStateFlow(false)
    private val task = MutableStateFlow<LongTask?>(null)
    private var taskJob: Job? = null

    val state: StateFlow<PrivacyUiState> = combine(
        auth.session,
        preferences.studyConsent,
        preferences.recording,
        combine(preferences.retention, busy, task, preferences.sharedLinks, ::Extra),
    ) { session, consent, recording, extra ->
        PrivacyUiState(session?.email, session == null, consent, recording, extra.retention, extra.busy || extra.task != null, extra.task, extra.links)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PrivacyUiState())

    fun stopRecordingWalks() {
        stopRecording()
        preferences.setRecording(false)
    }

    fun setStudyConsent(value: Boolean) {
        preferences.setStudyConsent(value)
        if (!value) viewModelScope.launchCatching(errors) { outbox.clear() }
    }

    fun setRetention(value: Retention) {
        preferences.setRetention(value)
        viewModelScope.launchCatching(errors) { history.applyRetention(value.days) }
    }

    fun export(output: OutputStream) = work("export", "Your data was saved.", "Could not save your data. Try another folder.") {
        val app = AppDataExport(preferences, outbox, hidden).build(auth.session.value?.email, theme())
        output.use { history.export(it, app) }
    }

    fun deleteAll() = work("delete history", null, "Could not delete the history. Try again.") {
        eraseHistory()
        restart()
    }

    fun deleteAccount() {
        if (busy.value) return
        busy.value = true
        viewModelScope.launchCatching(errors, onFailure = { errors.info("Your account was deleted, but some data is still on this phone. Uninstall the app to remove it.") }) {
            try {
                withContext(NonCancellable) { deleteAccountAndPhoneData() }
            } finally {
                busy.value = false
            }
        }
    }

    private suspend fun deleteAccountAndPhoneData() {
        val deleted = auth.deleteAccount()
        if (deleted is Outcome.Failure) {
            errors.report(deleted.error, retry = ::deleteAccount)
            return
        }
        try {
            eraseHistory()
            hidden.clear()
            preferences.clear()
            errors.info("Your account and the data on this phone were deleted.")
        } finally {
            auth.signOut()
        }
    }

    private suspend fun eraseHistory() {
        discardRecording()
        preferences.setRecording(false)
        history.deleteAll()
        outbox.clear()
        forgetAreas()
        changed()
    }

    fun deleteLink(link: SharedLink) {
        if (busy.value) return
        busy.value = true
        viewModelScope.launchCatching(errors) {
            try {
                when (val outcome = removeLink(link)) {
                    is Outcome.Success -> errors.info("The link was deleted. It no longer opens.")
                    is Outcome.Failure -> errors.report(outcome.error, retry = { deleteLink(link) })
                }
            } finally {
                busy.value = false
            }
        }
    }

    fun importGoogleTimeline(input: InputStream) = run(LongTask.Timeline, { added ->
        if (added == 0) "Nothing new to add from this file." else "Added ${NumberFormat.getIntegerInstance(Locale.US).format(added)} walking points from Google Timeline."
    }) { history.importGoogleTimeline(input) }

    fun loadSample() = run(LongTask.Sample, { added ->
        if (added == 0) "Could not build sample walks. Check the internet connection and try again." else "Added half a year of sample walks around you and in other capitals."
    }) {
        val home = history.lastKnownPosition()?.let { LatLon(it.lat, it.lon) } ?: startingPoint() ?: LatLon.VILNIUS
        history.importSample(sample.generate(home, now()))
    }

    fun cancelTask() {
        taskJob?.cancel()
    }

    fun signOut() {
        stopRecording()
        preferences.setRecording(false)
        endWalk()
        auth.signOut()
    }

    private fun run(kind: LongTask, done: (Int) -> String, block: suspend () -> Int) {
        if (busy.value || task.value != null) return
        task.value = kind
        taskJob = viewModelScope.launch {
            val started = now()
            try {
                val added = block()
                if (added > 0) changed()
                Timber.i("%s finished in %d ms, %d points added", kind, now() - started, added)
                errors.info(done(added))
            } catch (cancelled: CancellationException) {
                Timber.i("%s cancelled after %d ms", kind, now() - started)
                errors.info(kind.cancelled)
                throw cancelled
            } catch (failure: Exception) {
                Timber.e(failure, "%s failed after %d ms", kind, now() - started)
                errors.info(kind.failed)
            } finally {
                task.value = null
                taskJob = null
            }
        }
    }

    private fun work(operation: String, done: String?, failed: String, block: suspend () -> Unit) {
        if (busy.value) return
        busy.value = true
        viewModelScope.launch {
            try {
                block()
                done?.let { errors.info(it) }
                Timber.i("%s finished", operation)
            } catch (cancelled: CancellationException) {
                Timber.i("%s cancelled", operation)
                throw cancelled
            } catch (failure: Exception) {
                Timber.e(failure, "%s failed", operation)
                errors.info(failed)
            } finally {
                busy.value = false
            }
        }
    }

    private data class Extra(val retention: Retention, val busy: Boolean, val task: LongTask?, val links: List<SharedLink>)
}
