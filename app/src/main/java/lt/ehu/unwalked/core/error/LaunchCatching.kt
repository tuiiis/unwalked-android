package lt.ehu.unwalked.core.error

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

fun CoroutineScope.launchCatching(errors: ErrorReporter, onFailure: (AppError) -> Unit = {}, block: suspend CoroutineScope.() -> Unit): Job = launch {
    try {
        coroutineScope(block)
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (failure: Exception) {
        val error = AppError.Unexpected(failure.message ?: failure.javaClass.simpleName)
        errors.log(error)
        onFailure(error)
    }
}
