package lt.ehu.unwalked.data.local

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [PointEntity::class, CellEntity::class, StayEntity::class, HiddenPlaceEntity::class, FeedbackOutboxEntity::class, PendingVisitEntity::class, GuessedVisitEntity::class],
    version = 3,
    exportSchema = true,
    autoMigrations = [AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3)],
)
abstract class UnwalkedDatabase : RoomDatabase() {
    abstract fun tracks(): TrackDao
    abstract fun hiddenPlaces(): HiddenPlaceDao
    abstract fun feedbackOutbox(): FeedbackOutboxDao

    companion object {
        fun create(context: Context, suffix: String = ""): UnwalkedDatabase =
            Room.databaseBuilder(context, UnwalkedDatabase::class.java, "unwalked$suffix.db").build()
    }
}
