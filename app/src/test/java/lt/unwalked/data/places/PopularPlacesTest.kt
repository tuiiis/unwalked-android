package lt.unwalked.data.places

import com.uber.h3core.H3Core
import kotlinx.coroutines.test.runTest
import lt.unwalked.core.error.AppError
import lt.unwalked.core.error.Outcome
import lt.unwalked.core.network.NetworkModule
import lt.unwalked.core.network.SafeApiCall
import lt.unwalked.core.session.InMemoryTokenStore
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class PopularPlacesTest {
    private val server = MockWebServer()
    private lateinit var places: RemotePlacesRepository

    @Before
    fun start() {
        server.start()
        val api = NetworkModule.api(server.url("/").toString(), NetworkModule.okHttp(InMemoryTokenStore(null), verbose = false))
        places = RemotePlacesRepository(api, SafeApiCall(NetworkModule.json), H3Core.newInstance())
    }

    @After
    fun stop() = server.close()

    private suspend fun answer(code: Int, body: String) = server.enqueue(MockResponse.Builder().code(code).body(body).build()).let { places.popular(54.6872, 25.2797) }

    @Test
    fun readsTheSights() = runTest {
        val found = answer(200, """[{"id":"Q2","name":"Gediminas Tower","category":"tower","lat":54.6867,"lon":25.2906,"articles":48,"osmUrl":"https://www.openstreetmap.org/node/2"}]""")

        val place = (found as Outcome.Success).value!!.single()
        assertEquals("Gediminas Tower", place.name)
        assertEquals(48, place.articles)
    }

    @Test
    fun acceptedMeansTheServerIsStillLooking() = runTest {
        assertEquals(Outcome.Success(null), answer(202, "[]"))
    }

    @Test
    fun unavailableIsAServerError() = runTest {
        assertTrue((answer(503, "{}") as Outcome.Failure).error is AppError.Server)
    }

    @Test
    fun anyOtherCodeIsUnexpected() = runTest {
        assertTrue((answer(404, "{}") as Outcome.Failure).error is AppError.Unexpected)
    }

    @Test
    fun theExactPositionIsNotSent() = runTest {
        answer(200, "[]")
        server.enqueue(MockResponse.Builder().code(200).body("[]").build())
        places.near(54.6872, 25.2797, 1_500.0, 50)

        repeat(2) {
            val url = server.takeRequest().url
            assertEquals("54.687", url.queryParameter("lat"))
            assertEquals("25.28", url.queryParameter("lon"))
        }
    }
}
