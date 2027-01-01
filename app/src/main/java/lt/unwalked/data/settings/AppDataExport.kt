package lt.unwalked.data.settings

import kotlinx.coroutines.flow.first
import lt.unwalked.data.local.FeedbackOutboxDao
import lt.unwalked.data.local.HiddenPlaceDao
import org.json.JSONArray
import org.json.JSONObject

class AppDataExport(private val preferences: Preferences, private val outbox: FeedbackOutboxDao, private val hidden: HiddenPlaceDao) {
    suspend fun build(email: String?, theme: ThemeMode): JSONObject = JSONObject()
        .put("account", email ?: JSONObject.NULL)
        .put("settings", settings(theme))
        .put("hiddenPlaces", array(hidden.all()) { JSONObject().put("placeId", it.placeId).put("hiddenUntil", it.hiddenUntil) })
        .put("sharedLinks", array(preferences.sharedLinks.value) { JSONObject().put("id", it.id).put("name", it.name).put("sharedOn", it.sharedOn) })
        .put(
            "openedPlaces",
            array(outbox.pendingVisits()) {
                JSONObject().put("placeId", it.placeId).put("name", it.name ?: JSONObject.NULL).put("lat", it.lat).put("lon", it.lon).put("openedAt", it.acceptedAt)
            },
        )
        .put(
            "suggestedPlacesVisited",
            array(outbox.guessedVisits().first()) {
                JSONObject()
                    .put("placeId", it.placeId)
                    .put("name", it.name)
                    .put("visitedAt", it.visitedAt)
                    .put("answer", it.answer ?: JSONObject.NULL)
                    .put("rating", it.rating ?: JSONObject.NULL)
            },
        )

    private fun settings(theme: ThemeMode) = JSONObject()
        .put("theme", theme.name)
        .put("keepHistory", preferences.retention.value.name)
        .put("period", preferences.period.value.name)
        .put("interests", JSONArray(preferences.interests.value.map { it.name }.sorted()))
        .put("usualWalkKm", preferences.usualWalkKm)
        .put("helpTheStudy", preferences.studyConsent.value)
        .put("recording", preferences.recording.value)

    private fun <T> array(items: List<T>, entry: (T) -> JSONObject) = JSONArray(items.map(entry))
}
