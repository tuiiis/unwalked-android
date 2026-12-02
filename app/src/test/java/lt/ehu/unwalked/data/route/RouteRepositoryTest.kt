package lt.ehu.unwalked.data.route

import kotlinx.coroutines.test.runTest
import lt.ehu.unwalked.core.error.AppError
import lt.ehu.unwalked.core.error.Outcome
import lt.ehu.unwalked.core.network.NetworkModule
import lt.ehu.unwalked.core.network.SafeApiCall
import lt.ehu.unwalked.core.session.AccessToken
import lt.ehu.unwalked.core.session.InMemoryTokenStore
import lt.ehu.unwalked.domain.route.LatLon
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class RouteRepositoryTest {
    private val server = MockWebServer()
    private lateinit var routes: RemoteRouteRepository
    private val waypoints = listOf(LatLon(54.6858, 25.2877), LatLon(54.6867, 25.2906))

    @Before
    fun start() {
        server.start()
        val tokens = InMemoryTokenStore(AccessToken("secret", Long.MAX_VALUE, "ona@example.test"))
        routes = RemoteRouteRepository(NetworkModule.api(server.url("/").toString(), NetworkModule.okHttp(tokens, verbose = false)), SafeApiCall(NetworkModule.json))
    }

    @After
    fun stop() = server.close()

    @Test
    fun readsTheRoute() = runTest {
        server.enqueue(MockResponse.Builder().code(200).body("""{"distanceMeters":312.4,"path":[{"lat":54.6858,"lon":25.2877},{"lat":54.6867,"lon":25.2906}]}""").build())

        assertEquals(Outcome.Success(RoutedPath(waypoints, 312.4)), routes.walking(waypoints))
    }

    @Test
    fun requestCarriesNoAccountAndNoCoordinatesInTheAddress() = runTest {
        server.enqueue(MockResponse.Builder().code(200).body("""{"distanceMeters":1.0,"path":[]}""").build())

        routes.walking(waypoints)

        val request = server.takeRequest()
        assertEquals("POST /api/v1/routes/walking HTTP/1.1", request.requestLine)
        assertNull(request.headers["Authorization"])
        assertEquals("""{"waypoints":[{"lat":54.6858,"lon":25.2877},{"lat":54.6867,"lon":25.2906}]}""", request.body?.utf8())
    }

    @Test
    fun mapsFailures() = runTest {
        server.enqueue(MockResponse.Builder().code(404).body("{}").build())
        assertTrue((routes.walking(waypoints) as Outcome.Failure).error is AppError.NotFound)
        server.enqueue(MockResponse.Builder().code(503).body("{}").build())
        assertTrue((routes.walking(waypoints) as Outcome.Failure).error is AppError.Server)
    }
}
