package lt.unwalked.data.share

import java.time.LocalDate
import java.util.Base64
import lt.unwalked.core.error.Outcome
import lt.unwalked.core.error.map
import lt.unwalked.core.network.CreateShareRequest
import lt.unwalked.core.network.SafeApiCall
import lt.unwalked.core.network.ShareImageDto
import lt.unwalked.core.network.UnwalkedApi

interface ShareRepository {
    suspend fun publish(name: String, on: LocalDate, jpeg: ByteArray): Outcome<String>
}

class RemoteShareRepository(private val api: UnwalkedApi, private val call: SafeApiCall) : ShareRepository {
    override suspend fun publish(name: String, on: LocalDate, jpeg: ByteArray): Outcome<String> =
        call { api.createShare(CreateShareRequest(name, on.toString(), ShareImageDto(JPEG, Base64.getEncoder().encodeToString(jpeg)))) }
            .map { it.pageUrl }

    private companion object {
        const val JPEG = "image/jpeg"
    }
}
