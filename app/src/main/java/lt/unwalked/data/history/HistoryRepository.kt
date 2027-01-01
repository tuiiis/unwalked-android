package lt.unwalked.data.history

import android.content.Context
import com.uber.h3core.H3Core
import java.io.InputStream
import java.io.OutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import lt.unwalked.data.local.CellEntity
import lt.unwalked.data.local.TrackDao
import lt.unwalked.domain.recommendation.Habits
import lt.unwalked.domain.recommendation.HabitualPoint
import lt.unwalked.domain.recommendation.HabitualSource
import lt.unwalked.domain.recommendation.NoveltyHistory
import lt.unwalked.domain.recommendation.NoveltyScorer
import lt.unwalked.domain.recommendation.NoveltySource
import lt.unwalked.domain.recommendation.PlaceCandidate
import lt.unwalked.domain.recommendation.Recommendation
import lt.unwalked.domain.recommendation.UsualCells
import lt.unwalked.domain.recommendation.VisitedCell
import lt.unwalked.domain.stats.CellVisit
import lt.unwalked.domain.stats.StayVisit
import lt.unwalked.domain.stats.TimedPoint
import lt.unwalked.domain.tracking.Fix
import lt.unwalked.domain.tracking.GpxParser
import lt.unwalked.domain.tracking.Stay
import lt.unwalked.domain.tracking.Streak
import lt.unwalked.domain.tracking.Streaks
import org.json.JSONArray
import org.json.JSONObject

class HistoryRepository(
    private val context: Context,
    private val dao: TrackDao,
    private val h3: H3Core,
    private val transaction: suspend (suspend () -> Unit) -> Unit = { it() },
) : HabitualSource,
    NoveltySource {
    val cells: Flow<List<CellEntity>> = dao.cells(Cells.RESOLUTION)

    val lastLiveFix: Flow<Long?> = dao.lastLiveFix()

    val latestLiveFix: Flow<Fix?> = dao.latestLivePoint().map { it?.let { point -> Fix(point.time, point.lat, point.lon, point.accuracy) } }

    val cellVisits: Flow<List<CellVisit>> = cells.map { list ->
        list.map { CellVisit(it.h3, h3.cellToParent(it.h3, Cells.AREA_RESOLUTION), it.firstSeen, it.lastSeen, it.passes) }
    }

    val stayVisits: Flow<List<StayVisit>> = dao.stays().map { stays ->
        stays.map { StayVisit(it.start, h3.latLngToCell(it.lat, it.lon, PLACE_KEY_RESOLUTION)) }
    }

    suspend fun pointsSince(since: Long): List<TimedPoint> = withContext(Dispatchers.IO) {
        dao.pointsSince(since).map { TimedPoint(it.time, it.lat, it.lon, it.accuracy) }
    }

    override suspend fun habitual(since: Long): Habits = withContext(Dispatchers.Default) {
        val cells = dao.cellsNow(Cells.RESOLUTION).filter { it.lastSeen >= since }
        val walks = streaks(since)
        val usual = UsualCells.from(walks, cellOf = { lat, lon -> h3.latLngToCell(lat, lon, Cells.RESOLUTION) })
            .ifEmpty { cells.associate { it.h3 to it.passes } }
        val centres = usual.map { (cell, walks) -> h3.cellToLatLng(cell).let { centre -> HabitualPoint(centre.lat, centre.lng, walks) } }
        Habits(cells.map { it.h3 }.toSet(), usual, centres)
    }

    override suspend fun withNovelty(recommendations: List<Recommendation>, places: List<PlaceCandidate>, now: Long): List<Recommendation> =
        withContext(Dispatchers.Default) {
            val history = NoveltyHistory(
                dao.cellsNow(Cells.RESOLUTION).map { VisitedCell(it.h3, it.lastSeen) },
                dao.staysNow().map { HabitualPoint(it.lat, it.lon) },
            )
            val scorer = NoveltyScorer(
                areaOf = { h3.cellToParent(it, Cells.QUERY_RESOLUTION) },
                areasAround = { h3.gridDisk(it, 1).toSet() },
                cellsPerArea = Cells.CELLS_PER_QUERY_AREA,
            )
            scorer.score(recommendations, places, history, now)
        }

    suspend fun stays(): List<Stay> = withContext(Dispatchers.IO) {
        dao.staysNow().map { Stay(it.start, it.end, it.lat, it.lon, it.points) }
    }

    suspend fun streaks(since: Long): List<Streak> = withContext(Dispatchers.Default) {
        val passes = dao.cellsNow(Cells.RESOLUTION).associate { it.h3 to it.passes }
        val fixes = dao.pointsSince(since).map { Fix(it.time, it.lat, it.lon, it.accuracy) }
        Streaks.build(fixes, passesAt = { lat, lon -> passes[h3.latLngToCell(lat, lon, Cells.RESOLUTION)] ?: 1 })
    }

    suspend fun pointsBetween(from: Long, to: Long): List<TimedPoint> = withContext(Dispatchers.IO) {
        dao.pointsBetween(from, to).map { TimedPoint(it.time, it.lat, it.lon, it.accuracy) }
    }

    suspend fun streaksDuring(walks: List<LongRange>): List<Streak> = withContext(Dispatchers.Default) {
        if (walks.isEmpty()) return@withContext emptyList()
        val sorted = walks.sortedBy { it.first }
        val walksByCell = HashMap<Long, MutableSet<Int>>()
        val fixes = mutableListOf<Fix>()
        var current = 0
        dao.pointsBetween(sorted.first().first, sorted.maxOf { it.last }).forEach { point ->
            while (current < sorted.lastIndex && point.time > sorted[current].last) current++
            if (point.time !in sorted[current]) return@forEach
            fixes += Fix(point.time, point.lat, point.lon, point.accuracy)
            walksByCell.getOrPut(h3.latLngToCell(point.lat, point.lon, Cells.RESOLUTION)) { mutableSetOf() } += current
        }
        Streaks.build(fixes, passesAt = { lat, lon ->
            h3.gridDisk(h3.latLngToCell(lat, lon, Cells.RESOLUTION), 1).maxOf { walksByCell[it]?.size ?: 1 }
        })
    }

    suspend fun hasHistory(): Boolean = dao.pointCount() > 0

    suspend fun lastKnownPosition(): HabitualPoint? = withContext(Dispatchers.IO) {
        dao.pointsSince(0).lastOrNull()?.let { HabitualPoint(it.lat, it.lon) }
    }

    suspend fun importSample(fixes: List<Fix>): Int = withContext(Dispatchers.IO) {
        if (fixes.isEmpty()) return@withContext 0
        val pipeline = TrackPipeline(dao, h3, SAMPLE)
        transaction {
            fixes.sortedBy { it.time }.forEach {
                ensureActive()
                pipeline.accept(it)
            }
            pipeline.finish()
        }
        fixes.size
    }

    suspend fun importTrack(input: InputStream, source: String): Int = withContext(Dispatchers.IO) {
        if (dao.pointCount(source) > 0) return@withContext 0
        val fixes = input.use { GpxParser.parse(it) }.sortedBy { it.time }
        val pipeline = TrackPipeline(dao, h3, source)
        fixes.chunked(IMPORT_BATCH).forEach { batch -> transaction { batch.forEach { pipeline.accept(it) } } }
        transaction { pipeline.finish() }
        fixes.size
    }

    suspend fun importGoogleTimeline(input: InputStream): Int = withContext(Dispatchers.IO) {
        val after = dao.lastPointTime(GOOGLE) ?: Long.MIN_VALUE
        val before = dao.firstPointTimeExcept(listOf(GOOGLE, SAMPLE)) ?: Long.MAX_VALUE
        val fixes = input.use { GoogleTimeline.parse(it) }.filter { it.time > after && it.time < before }
        ensureActive()
        val pipeline = TrackPipeline(dao, h3, GOOGLE)
        transaction {
            fixes.forEach {
                ensureActive()
                pipeline.accept(it)
            }
            pipeline.finish()
        }
        fixes.size
    }

    suspend fun deleteAll() = withContext(Dispatchers.IO) { dao.clearAll() }

    suspend fun applyRetention(days: Long?, nowMillis: Long = System.currentTimeMillis()) = withContext(Dispatchers.IO) {
        if (days != null) dao.deleteOlderThan(nowMillis - days * DAY_MILLIS)
    }

    suspend fun export(output: OutputStream, app: JSONObject = JSONObject()) = withContext(Dispatchers.IO) {
        val root = JSONObject()
        root.put("format", "unwalked-export-1")
        root.put("app", app)
        root.put(
            "cells",
            JSONArray(
                dao.cellsNow(Cells.RESOLUTION).map {
                    JSONObject().put("h3", h3.h3ToString(it.h3)).put("passes", it.passes).put("firstSeen", it.firstSeen).put("lastSeen", it.lastSeen)
                },
            ),
        )
        root.put(
            "visits",
            JSONArray(
                dao.staysNow().map {
                    JSONObject().put("start", it.start).put("end", it.end).put("lat", it.lat).put("lon", it.lon)
                },
            ),
        )
        root.put(
            "points",
            JSONArray(
                dao.pointsSince(0).map {
                    JSONObject().put("time", it.time).put("lat", it.lat).put("lon", it.lon).put("accuracy", it.accuracy.toDouble())
                },
            ),
        )
        output.write(root.toString().toByteArray(Charsets.UTF_8))
    }

    private companion object {
        const val SAMPLE = "sample"
        const val PLACE_KEY_RESOLUTION = 10
        const val DAY_MILLIS = 24 * 60 * 60_000L
        const val IMPORT_BATCH = 2_000
        const val GOOGLE = "google"
    }
}
