package lt.unwalked.data.share

import java.time.LocalDate
import java.util.Base64
import lt.unwalked.core.error.AppError
import lt.unwalked.core.error.Outcome
import lt.unwalked.core.error.map
import lt.unwalked.core.network.CreateShareRequest
import lt.unwalked.core.network.SafeApiCall
import lt.unwalked.core.network.ShareImageDto
import lt.unwalked.core.network.UnwalkedApi
import retrofit2.HttpException

interface ShareRepository {
    suspend fun publish(name: String, on: LocalDate, jpeg: ByteArray): Outcome<String>

    suspend fun delete(link: SharedLink): Outcome<Unit>
}

class RemoteShareRepository(
    private val api: UnwalkedApi,
    private val call: SafeApiCall,
    private val remember: (SharedLink) -> Unit = {},
    private val forget: (SharedLink) -> Unit = {},
) : ShareRepository {
    override suspend fun publish(name: String, on: LocalDate, jpeg: ByteArray): Outcome<String> =
        call { api.createShare(CreateShareRequest(name, on.toString(), ShareImageDto(JPEG, Base64.getEncoder().encodeToString(jpeg)))) }
            .map { share ->
                remember(SharedLink(share.id, share.achievementName, share.achievedOn))
                share.pageUrl
            }

    override suspend fun delete(link: SharedLink): Outcome<Unit> {
        val outcome = call {
            val response = api.deleteShare(link.id)
            if (!response.isSuccessful) throw HttpException(response)
        }
        val gone = outcome is Outcome.Success || (outcome as? Outcome.Failure)?.error is AppError.NotFound
        if (!gone) return outcome
        forget(link)
        return Outcome.Success(Unit)
    }

    private companion object {
        const val JPEG = "image/jpeg"
    }
}
