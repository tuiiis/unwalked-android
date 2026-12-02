package lt.ehu.unwalked.core.error

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LaunchCatchingTest {
    private val logged = mutableListOf<String>()
    private val errors = ErrorReporter(log = { _, text -> logged += text })

    @Test
    fun failureIsLoggedAndHandedOver() = runTest {
        val seen = mutableListOf<AppError>()
        launchCatching(errors, onFailure = { seen += it }) { error("disk is full") }.join()
        assertEquals(listOf<AppError>(AppError.Unexpected("disk is full")), seen)
        assertEquals(1, logged.size)
    }

    @Test
    fun failureOfAChildIsCaughtToo() = runTest {
        val seen = mutableListOf<AppError>()
        launchCatching(errors, onFailure = { seen += it }) { async { error("child") }.await() }.join()
        assertEquals(listOf<AppError>(AppError.Unexpected("child")), seen)
    }

    @Test
    fun cancellationIsNotAFailure() = runTest {
        val job = launchCatching(errors, onFailure = { error("must not be called") }) { CompletableDeferred<Unit>().await() }
        runCurrent()
        job.cancelAndJoin()
        assertTrue(job.isCancelled)
        assertEquals(emptyList<String>(), logged)
    }
}
