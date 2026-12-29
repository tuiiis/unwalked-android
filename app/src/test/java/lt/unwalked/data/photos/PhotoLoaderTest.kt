package lt.unwalked.data.photos

import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.Request
import org.junit.Assert.assertEquals
import org.junit.Test

class PhotoLoaderTest {
    @Test
    fun picturesAreRequestedWithTheNameOfTheApp() {
        MockWebServer().use { server ->
            server.enqueue(MockResponse())
            server.start()
            PhotoLoader.client().newCall(Request.Builder().url(server.url("/photo.jpg")).build()).execute().close()
            assertEquals(PlacePhotos.USER_AGENT, server.takeRequest().headers["User-Agent"])
        }
    }
}
