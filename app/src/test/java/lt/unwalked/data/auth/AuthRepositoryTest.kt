package lt.unwalked.data.auth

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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class AuthRepositoryTest {
    private val server = MockWebServer()
    private lateinit var auth: RemoteAuthRepository

    @Before
    fun start() {
        server.start()
        val tokens = InMemoryTokenStore(AccessToken("secret", Long.MAX_VALUE, "ona@example.test"))
        auth = RemoteAuthRepository(NetworkModule.api(server.url("/").toString(), NetworkModule.okHttp(tokens, verbose = false)), SafeApiCall(NetworkModule.json), tokens)
    }

    @After
    fun stop() = server.close()

    @Test
    fun deletesTheSignedInAccount() = runTest {
        server.enqueue(MockResponse.Builder().code(204).build())

        assertEquals(Outcome.Success(Unit), auth.deleteAccount())

        val request = server.takeRequest()
        assertEquals("DELETE /api/v1/account HTTP/1.1", request.requestLine)
        assertEquals("Bearer secret", request.headers["Authorization"])
    }

    @Test
    fun mapsFailuresAndKeepsTheSession() = runTest {
        server.enqueue(MockResponse.Builder().code(401).body("{}").build())
        assertTrue((auth.deleteAccount() as Outcome.Failure).error is AppError.Unauthorized)
        server.enqueue(MockResponse.Builder().code(500).body("{}").build())
        assertTrue((auth.deleteAccount() as Outcome.Failure).error is AppError.Server)
        assertNotNull(auth.session.value)
    }

    @Test
    fun exchangesTheGoogleToken() = runTest {
        server.enqueue(MockResponse.Builder().code(200).body("""{"accessToken":"fresh","tokenType":"Bearer","expiresAt":"2030-01-01T00:00:00Z"}""").build())

        assertEquals(Outcome.Success(Unit), auth.signInWithGoogle(GoogleToken("id-token", "Ona@Example.test")))

        val request = server.takeRequest()
        assertEquals("POST /api/v1/auth/google HTTP/1.1", request.requestLine)
        assertEquals("""{"idToken":"id-token"}""", request.body?.utf8())
        assertEquals("fresh", auth.session.value?.value)
        assertEquals("ona@example.test", auth.session.value?.email)
    }
}
