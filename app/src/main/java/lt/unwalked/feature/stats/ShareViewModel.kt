package lt.unwalked.feature.stats

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import java.time.LocalDate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import lt.unwalked.core.error.AppError
import lt.unwalked.core.error.ErrorReporter
import lt.unwalked.core.error.Outcome
import lt.unwalked.data.share.ShareRepository

class SharePicture(val name: String, val jpeg: ByteArray)

sealed interface ShareState {
    data object Closed : ShareState

    data object Preparing : ShareState

    data class Ready(val picture: SharePicture, val publishing: Boolean = false, val error: String? = null) : ShareState

    data class Published(val name: String, val url: String) : ShareState
}

class ShareViewModel(
    private val shares: ShareRepository,
    private val errors: ErrorReporter,
    private val today: () -> LocalDate = LocalDate::now,
) : ViewModel() {
    private val mutableState = MutableStateFlow<ShareState>(ShareState.Closed)
    val state: StateFlow<ShareState> = mutableState.asStateFlow()

    fun open(draw: suspend () -> SharePicture?) {
        if (mutableState.value != ShareState.Closed) return
        mutableState.value = ShareState.Preparing
        viewModelScope.launch {
            val picture = runCatching { draw() }.getOrNull()
            if (mutableState.value != ShareState.Preparing) return@launch
            mutableState.value = picture?.let { ShareState.Ready(it) } ?: ShareState.Closed
            if (picture == null) errors.info("Could not draw the picture. Try again.")
        }
    }

    fun publish() {
        val ready = mutableState.value as? ShareState.Ready ?: return
        if (ready.publishing) return
        mutableState.value = ready.copy(publishing = true, error = null)
        viewModelScope.launch {
            mutableState.value = when (val outcome = shares.publish(ready.picture.name, today(), ready.picture.jpeg)) {
                is Outcome.Success -> ShareState.Published(ready.picture.name, outcome.value)
                is Outcome.Failure -> failed(ready, outcome.error)
            }
        }
    }

    fun close() {
        mutableState.value = ShareState.Closed
    }

    private fun failed(ready: ShareState.Ready, error: AppError): ShareState {
        if (error is AppError.Unauthorized) {
            errors.report(error)
            return ShareState.Closed
        }
        errors.log(error)
        return ready.copy(publishing = false, error = ErrorReporter.userText(error))
    }
}
