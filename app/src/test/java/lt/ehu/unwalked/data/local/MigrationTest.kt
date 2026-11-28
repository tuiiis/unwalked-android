package lt.ehu.unwalked.data.local

import android.app.Application
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import java.io.File
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class MigrationTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()

    @Test
    fun version1OutboxAndHistorySurviveTheUpgrade() = runBlocking {
        val file = context.getDatabasePath(NAME).apply { parentFile?.mkdirs() }
        createVersion1(file)

        val database = Room.databaseBuilder(context, UnwalkedDatabase::class.java, NAME).allowMainThreadQueries().build()
        try {
            val outbox = database.feedbackOutbox()
            assertEquals(listOf("e1"), outbox.pending(10).map { it.eventId })
            assertEquals(null, outbox.pending(10).single().noveltyDistance)
            assertEquals(1, database.tracks().staysNow().size)
            assertEquals(0, outbox.pendingVisits().size)
        } finally {
            database.close()
        }
    }

    private fun createVersion1(file: File) {
        val schema = JSONObject(File("schemas/lt.ehu.unwalked.data.local.UnwalkedDatabase/1.json").readText()).getJSONObject("database")
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            val entities = schema.getJSONArray("entities")
            for (i in 0 until entities.length()) {
                val entity = entities.getJSONObject(i)
                val table = entity.getString("tableName")
                db.execSQL(entity.getString("createSql").replace("\${TABLE_NAME}", table))
                val indices = entity.optJSONArray("indices") ?: continue
                for (j in 0 until indices.length()) db.execSQL(indices.getJSONObject(j).getString("createSql").replace("\${TABLE_NAME}", table))
            }
            val setup = schema.getJSONArray("setupQueries")
            for (i in 0 until setup.length()) db.execSQL(setup.getString(i))
            db.version = 1
            db.execSQL("INSERT INTO feedback_outbox (eventId, recommendationType, action, category, createdAt) VALUES ('e1', 'nearby_new_place', 'accepted', 'cafe', 5)")
            db.execSQL("INSERT INTO stay (start, `end`, lat, lon, points, source) VALUES (1, 2, 54.68, 25.27, 3, 'live')")
        }
    }

    private companion object {
        const val NAME = "migration-test.db"
    }
}
