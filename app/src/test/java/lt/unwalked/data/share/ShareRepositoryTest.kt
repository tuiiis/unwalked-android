package lt.unwalked.data.share

import java.time.LocalDate
import java.util.Base64
import kotlinx.coroutines.test.runTest
import lt.unwalked.core.error.AppError
import lt.unwalked.core.error.Outcome
import lt.unwalked.core.network.NetworkModule
import lt.unwalked.core.network.SafeApiCall
import lt.unwalked.core.session.AccessToken
import lt.unwalked.core.session.InMemoryTokenStore
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class ShareRepositoryTest {
    private val server = MockWebServer()
    private lateinit var shares: RemoteShareRepository
    private val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 1, 2)

    @Before
    fun start() {
        server.start()
        val tokens = InMemoryTokenStore(AccessToken("secret", Long.MAX_VALUE, "ona@example.test"))
        shares = RemoteShareRepository(NetworkModule.api(server.url("/").toString(), NetworkModule.okHttp(tokens, verbose = false)), SafeApiCall(NetworkModule.json))
    }

    @After
    fun stop() = server.close()

    @Test
    fun publishesWithTheTokenAndReturnsThePageLink() = runTest {
        server.enqueue(
            MockResponse.Builder().code(201).body(
                """{"id":"185affbe-18ad-4510-a624-8945c4c100ff","achievementName":"December 2026: 42 new streets","achievedOn":"2026-12-21","imageUrl":"/api/v1/shares/185affbe-18ad-4510-a624-8945c4c100ff/image","pageUrl":"https://example.test/s/185affbe-18ad-4510-a624-8945c4c100ff","createdAt":"2026-12-21T10:00:00+00:00"}""",
            ).build(),
        )

        val outcome = shares.publish("December 2026: 42 new streets", LocalDate.of(2026, 12, 21), jpeg)

        val request = server.takeRequest()
        assertEquals(Outcome.Success("https://example.test/s/185affbe-18ad-4510-a624-8945c4c100ff"), outcome)
        assertEquals("POST /api/v1/shares HTTP/1.1", request.requestLine)
        assertEquals("Bearer secret", request.headers["Authorization"])
        assertEquals(
            """{"achievementName":"December 2026: 42 new streets","achievedOn":"2026-12-21","image":{"contentType":"image/jpeg","data":"${Base64.getEncoder().encodeToString(jpeg)}"}}""",
            request.body?.utf8(),
        )
    }

    @Test
    fun mapsFailures() = runTest {
        server.enqueue(MockResponse.Builder().code(401).body("{}").build())
        assertTrue((shares.publish("x", LocalDate.of(2026, 12, 21), jpeg) as Outcome.Failure).error is AppError.Unauthorized)
        server.enqueue(MockResponse.Builder().code(400).body("{}").build())
        assertTrue((shares.publish("x", LocalDate.of(2026, 12, 21), jpeg) as Outcome.Failure).error is AppError.Validation)
    }
}
