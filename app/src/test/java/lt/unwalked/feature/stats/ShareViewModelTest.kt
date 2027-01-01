package lt.unwalked.feature.stats

import java.time.LocalDate
import kotlinx.coroutines.CompletableDeferred
import lt.unwalked.core.error.AppError
import lt.unwalked.core.error.ErrorReporter
import lt.unwalked.core.error.Outcome
import lt.unwalked.data.share.ShareRepository
import lt.unwalked.data.share.SharedLink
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
        vm.open(3) { drawn.await() }
        assertEquals(ShareState.Open(3), vm.state.value)

        drawn.complete(picture)

        assertEquals(ShareState.Open(3, pictures = mapOf(0 to picture)), vm.state.value)
        assertTrue(repository.calls.isEmpty())
    }

    @Test
    fun eachPageIsDrawnOnceWhenItIsShown() {
        val drawn = mutableListOf<Int>()
        vm.open(3) { page -> SharePicture("page $page", byteArrayOf(page.toByte())).also { drawn += page } }

        vm.show(2)
        vm.show(0)
        vm.show(2)

        assertEquals(listOf(0, 2), drawn)
        assertEquals("page 2", (vm.state.value as ShareState.Open).picture?.name)
    }

    @Test
    fun publishesThePictureOnTheCurrentPage() {
        repository.answer = Outcome.Success("https://example.test/s/1")
        vm.open(2) { page -> if (page == 1) picture else SharePicture("other", byteArrayOf(9)) }
        vm.show(1)

        vm.publish()

        assertEquals(ShareState.Published(picture.name, "https://example.test/s/1"), vm.state.value)
        assertEquals(listOf(Triple(picture.name, LocalDate.of(2026, 12, 21), 3)), repository.calls)
    }

    @Test
    fun failureKeepsThePictureAndExplainsWhy() {
        repository.answer = Outcome.Failure(AppError.Network("offline"))
        vm.open(1) { picture }

        vm.publish()

        assertEquals(ShareState.Open(1, pictures = mapOf(0 to picture), error = ErrorReporter.userText(AppError.Network("offline"))), vm.state.value)
    }

    @Test
    fun endedSessionClosesTheDialog() {
        repository.answer = Outcome.Failure(AppError.Unauthorized("expired"))
        vm.open(1) { picture }

        vm.publish()

        assertEquals(ShareState.Closed, vm.state.value)
    }

    @Test
    fun pictureThatCannotBeDrawnIsMarkedAndCannotBeSent() {
        vm.open(2) { null }

        vm.publish()

        assertEquals(ShareState.Open(2, failed = setOf(0)), vm.state.value)
        assertTrue(repository.calls.isEmpty())
    }

    @Test
    fun cancellingWhileDrawingIgnoresTheLatePicture() {
        val drawn = CompletableDeferred<SharePicture?>()
        vm.open(1) { drawn.await() }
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

        override suspend fun delete(link: SharedLink): Outcome<Unit> = Outcome.Success(Unit)
    }
}
