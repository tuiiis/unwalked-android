package lt.unwalked.data.share

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class SharedLink(val id: String, val name: String, val sharedOn: String)

object SharedLinks {
    fun write(links: List<SharedLink>): String = Json.encodeToString(links)

    fun read(text: String?): List<SharedLink> = text?.let { runCatching { Json.decodeFromString<List<SharedLink>>(it) }.getOrNull() }.orEmpty()
}
