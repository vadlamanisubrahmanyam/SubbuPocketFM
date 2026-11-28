package com.subbu.pocketwave.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface StationDao {
    @Upsert suspend fun upsertAll(list: List<StationEntity>)
    @Upsert suspend fun upsert(station: StationEntity)

    @Query("SELECT * FROM stations WHERE uuid = :uuid")
    suspend fun get(uuid: String): StationEntity?

    @Query("SELECT * FROM stations WHERE uuid IN (:ids)")
    suspend fun getAll(ids: List<String>): List<StationEntity>

    @Query("SELECT * FROM stations WHERE onDial = 1 AND band = :band ORDER BY khz, name")
    fun dial(band: Band): Flow<List<StationEntity>>

    @Query("SELECT * FROM stations WHERE onDial = 1 AND band = :band ORDER BY khz, name")
    suspend fun dialNow(band: Band): List<StationEntity>

    @Query("UPDATE stations SET onDial = 0 WHERE band = :band AND khzSource != 'user'")
    suspend fun clearDial(band: Band)

    @Query("SELECT * FROM stations WHERE name LIKE '%' || :q || '%' ORDER BY onDial DESC, clicks DESC LIMIT 40")
    suspend fun searchByName(q: String): List<StationEntity>

    @Query(
        "SELECT * FROM stations WHERE band = :band AND khz BETWEEN :lo AND :hi " +
            "ORDER BY onDial DESC, ABS(khz - :center), distanceKm LIMIT 40"
    )
    suspend fun nearFrequency(band: Band, lo: Int, hi: Int, center: Int): List<StationEntity>

    @Query("SELECT COUNT(*) FROM stations WHERE onDial = 1 AND band = :band")
    suspend fun dialCount(band: Band): Int
}

@Dao
interface PresetDao {
    @Transaction
    @Query("SELECT * FROM presets WHERE folder = :folder ORDER BY position, id")
    fun inFolder(folder: String): Flow<List<PresetWithStation>>

    @Transaction
    @Query("SELECT * FROM presets WHERE folder = :folder ORDER BY position, id")
    suspend fun inFolderNow(folder: String): List<PresetWithStation>

    @Transaction
    @Query("SELECT * FROM presets ORDER BY folder, position, id")
    suspend fun allNow(): List<PresetWithStation>

    @Query("SELECT COALESCE(MAX(position), -1) FROM presets WHERE folder = :folder")
    suspend fun maxPosition(folder: String): Int

    @Insert suspend fun insert(p: PresetEntity): Long
    @Insert suspend fun insertAll(list: List<PresetEntity>)
    @Update suspend fun update(p: PresetEntity)
    @Update suspend fun updateAll(list: List<PresetEntity>)
    @Delete suspend fun delete(p: PresetEntity)

    @Query("DELETE FROM presets WHERE folder = :folder")
    suspend fun clearFolder(folder: String)

    @Query("UPDATE presets SET folder = :to WHERE folder = :from")
    suspend fun renameFolder(from: String, to: String)

    @Query("SELECT COUNT(*) FROM presets WHERE folder = :folder AND stationUuid = :uuid")
    suspend fun countIn(folder: String, uuid: String): Int

    @Query("DELETE FROM presets WHERE folder = :folder AND position = :position")
    suspend fun clearSlot(folder: String, position: Int)

    @Query("DELETE FROM presets WHERE folder = :folder AND stationUuid = :uuid")
    suspend fun removeFrom(folder: String, uuid: String)
}

@Dao
interface HistoryDao {
    @Upsert suspend fun touch(r: RecentEntity)

    @Query("SELECT s.* FROM stations s JOIN recents r ON r.stationUuid = s.uuid ORDER BY r.playedAt DESC LIMIT 40")
    fun recent(): Flow<List<StationEntity>>

    @Insert suspend fun addSong(s: SongEntity)

    @Query("SELECT * FROM songs ORDER BY playedAt DESC LIMIT 1")
    suspend fun lastSong(): SongEntity?

    @Query("SELECT * FROM songs ORDER BY playedAt DESC LIMIT 300")
    fun songs(): Flow<List<SongEntity>>

    @Query("DELETE FROM songs")
    suspend fun clearSongs()
}

@Dao
interface RecordingDao {
    @Insert suspend fun insert(r: RecordingEntity): Long
    @Delete suspend fun delete(r: RecordingEntity)

    @Query("SELECT * FROM recordings ORDER BY startedAt DESC")
    fun all(): Flow<List<RecordingEntity>>

    @Insert suspend fun insertSchedule(s: ScheduleEntity): Long
    @Update suspend fun updateSchedule(s: ScheduleEntity)

    @Query("DELETE FROM schedules WHERE id = :id")
    suspend fun deleteSchedule(id: Long)

    @Query("SELECT * FROM schedules WHERE startAt + durationMin * 60000 > :now ORDER BY startAt")
    fun upcoming(now: Long): Flow<List<ScheduleEntity>>

    @Query("SELECT * FROM schedules WHERE startAt + durationMin * 60000 > :now ORDER BY startAt")
    suspend fun upcomingNow(now: Long): List<ScheduleEntity>

    @Query("SELECT * FROM schedules WHERE id = :id")
    suspend fun getSchedule(id: Long): ScheduleEntity?
}
