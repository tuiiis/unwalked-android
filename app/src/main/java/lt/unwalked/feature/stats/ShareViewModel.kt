package lt.unwalked.feature.stats

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import java.time.LocalDate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import lt.unwalked.core.error.AppError
import lt.unwalked.core.error.ErrorReporter
import lt.unwalked.core.error.Outcome
import lt.unwalked.data.share.ShareRepository

class SharePicture(val name: String, val jpeg: ByteArray)

sealed interface ShareState {
    data object Closed : ShareState

    data class Open(
        val count: Int,
        val page: Int = 0,
        val pictures: Map<Int, SharePicture> = emptyMap(),
        val failed: Set<Int> = emptySet(),
        val publishing: Boolean = false,
        val error: String? = null,
    ) : ShareState {
        val picture: SharePicture? get() = pictures[page]
    }

    data class Published(val name: String, val url: String) : ShareState
}

class ShareViewModel(
    private val shares: ShareRepository,
    private val errors: ErrorReporter,
    private val today: () -> LocalDate = LocalDate::now,
) : ViewModel() {
    private val mutableState = MutableStateFlow<ShareState>(ShareState.Closed)
    val state: StateFlow<ShareState> = mutableState.asStateFlow()

    private var draw: suspend (Int) -> SharePicture? = { null }
    private val drawing = mutableSetOf<Int>()

    fun open(count: Int, draw: suspend (Int) -> SharePicture?) {
        if (mutableState.value != ShareState.Closed || count == 0) return
        this.draw = draw
        drawing.clear()
        mutableState.value = ShareState.Open(count)
        prepare(0)
    }

    fun show(page: Int) {
        val open = mutableState.value as? ShareState.Open ?: return
        if (page !in 0 until open.count || open.publishing) return
        mutableState.value = open.copy(page = page, error = null)
        prepare(page)
    }

    fun publish() {
        val open = mutableState.value as? ShareState.Open ?: return
        val picture = open.picture ?: return
        if (open.publishing) return
        mutableState.value = open.copy(publishing = true, error = null)
        viewModelScope.launch {
            mutableState.value = when (val outcome = shares.publish(picture.name, today(), picture.jpeg)) {
                is Outcome.Success -> ShareState.Published(picture.name, outcome.value)
                is Outcome.Failure -> failed(open, outcome.error)
            }
        }
    }

    fun close() {
        mutableState.value = ShareState.Closed
    }

    private fun prepare(page: Int) {
        val open = mutableState.value as? ShareState.Open ?: return
        if (page in open.pictures || page in open.failed || !drawing.add(page)) return
        val current = draw
        viewModelScope.launch {
            val picture = runCatching { current(page) }.getOrNull()
            drawing.remove(page)
            mutableState.update { state ->
                if (state !is ShareState.Open || current !== draw) {
                    state
                } else if (picture == null) {
                    state.copy(failed = state.failed + page)
                } else {
                    state.copy(pictures = state.pictures + (page to picture))
                }
            }
        }
    }

    private fun failed(open: ShareState.Open, error: AppError): ShareState {
        if (error is AppError.Unauthorized) {
            errors.report(error)
            return ShareState.Closed
        }
        errors.log(error)
        return open.copy(publishing = false, error = ErrorReporter.userText(error))
    }
}
