package lt.unwalked.feature.stats

import java.time.LocalDate
import kotlinx.coroutines.CompletableDeferred
import lt.unwalked.core.error.AppError
import lt.unwalked.core.error.ErrorReporter
import lt.unwalked.core.error.Outcome
import lt.unwalked.data.share.ShareRepository
import lt.unwalked.testing.MainDispatcherRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ShareViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val picture = SharePicture("December 2026: 42 new streets", byteArrayOf(1, 2, 3))
    private val repository = FakeShares()
    private val reporter = ErrorReporter(log = { _, _ -> })
    private val vm = ShareViewModel(repository, reporter, today = { LocalDate.of(2026, 12, 21) })

    @Test
    fun drawsThePictureBeforeAnythingIsSent() {
        val drawn = CompletableDeferred<SharePicture?>()
        vm.open { drawn.await() }
        assertEquals(ShareState.Preparing, vm.state.value)

        drawn.complete(picture)

        assertEquals(ShareState.Ready(picture), vm.state.value)
        assertTrue(repository.calls.isEmpty())
    }

    @Test
    fun publishedLinkIsHandedOverWithTheName() {
        repository.answer = Outcome.Success("https://example.test/s/1")
        vm.open { picture }

        vm.publish()

        assertEquals(ShareState.Published(picture.name, "https://example.test/s/1"), vm.state.value)
        assertEquals(listOf(Triple(picture.name, LocalDate.of(2026, 12, 21), 3)), repository.calls)
    }

    @Test
    fun failureKeepsThePictureAndExplainsWhy() {
        repository.answer = Outcome.Failure(AppError.Network("offline"))
        vm.open { picture }

        vm.publish()

        assertEquals(ShareState.Ready(picture, publishing = false, error = ErrorReporter.userText(AppError.Network("offline"))), vm.state.value)
    }

    @Test
    fun endedSessionClosesTheDialog() {
        repository.answer = Outcome.Failure(AppError.Unauthorized("expired"))
        vm.open { picture }

        vm.publish()

        assertEquals(ShareState.Closed, vm.state.value)
    }

    @Test
    fun pictureThatCannotBeDrawnClosesTheDialog() {
        vm.open { null }

        assertEquals(ShareState.Closed, vm.state.value)
    }

    @Test
    fun cancellingWhileDrawingIgnoresTheLatePicture() {
        val drawn = CompletableDeferred<SharePicture?>()
        vm.open { drawn.await() }
        vm.close()

        drawn.complete(picture)

        assertEquals(ShareState.Closed, vm.state.value)
    }

    private class FakeShares : ShareRepository {
        var answer: Outcome<String> = Outcome.Success("https://example.test/s/0")
        val calls = mutableListOf<Triple<String, LocalDate, Int>>()

        override suspend fun publish(name: String, on: LocalDate, jpeg: ByteArray): Outcome<String> {
            calls += Triple(name, on, jpeg.size)
            return answer
        }
    }
}
