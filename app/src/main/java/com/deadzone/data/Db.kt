package com.deadzone.data

import android.content.Context
import androidx.room.*
import com.deadzone.core.Cell
import com.deadzone.core.Reading
import com.deadzone.core.SignalKind
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "places")
data class PlaceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val cols: Int = 6,
    val rows: Int = 6,
    val routerCol: Int = 5,
    val routerRow: Int = 5,
    val walls: String = "",
    val type: String = "Indoor",
)

@Entity(tableName = "readings", indices = [Index("placeId")])
data class ReadingEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val placeId: Long,
    val floor: Int,
    val col: Int,
    val row: Int,
    val timeMillis: Long,
    val downMbps: Double?,
    val upMbps: Double?,
    val delayMs: Double?,
    val jitterMs: Double?,
    val lossPct: Double?,
    val signalDbm: Int?,
    val signalIsCellular: Boolean,
    val signalOnly: Boolean,
)

fun ReadingEntity.toCore() = Reading(
    id, placeId, floor, Cell(col, row), timeMillis, downMbps, upMbps, delayMs, jitterMs, lossPct,
    signalDbm, if (signalIsCellular) SignalKind.CELLULAR else SignalKind.WIFI, signalOnly,
)

fun Reading.toEntity() = ReadingEntity(
    id, placeId, floor, cell.col, cell.row, timeMillis, downMbps, upMbps, delayMs, jitterMs, lossPct,
    signalDbm, signalKind == SignalKind.CELLULAR, signalOnly,
)

@Dao
interface PlaceDao {
    @Query("SELECT * FROM places ORDER BY id") fun places(): Flow<List<PlaceEntity>>
    @Query("SELECT * FROM places WHERE id = :id") suspend fun place(id: Long): PlaceEntity?
    @Insert suspend fun insert(p: PlaceEntity): Long
    @Update suspend fun update(p: PlaceEntity)
    @Query("DELETE FROM places WHERE id = :id") suspend fun delete(id: Long)
}

@Dao
interface ReadingDao {
    @Query("SELECT * FROM readings WHERE placeId = :placeId ORDER BY timeMillis DESC")
    fun forPlace(placeId: Long): Flow<List<ReadingEntity>>
    @Query("SELECT * FROM readings ORDER BY timeMillis DESC") fun all(): Flow<List<ReadingEntity>>
    @Insert suspend fun insert(r: ReadingEntity): Long
    @Query("DELETE FROM readings WHERE id = :id") suspend fun delete(id: Long)
    @Query("DELETE FROM readings WHERE placeId = :placeId") suspend fun deleteForPlace(placeId: Long)
    @Query("DELETE FROM readings") suspend fun deleteAll()
}

@Database(entities = [PlaceEntity::class, ReadingEntity::class], version = 3, exportSchema = false)
abstract class AppDb : RoomDatabase() {
    abstract fun places(): PlaceDao
    abstract fun readings(): ReadingDao

    companion object {
        @Volatile private var instance: AppDb? = null
        fun get(context: Context): AppDb = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, AppDb::class.java, "deadzone.db")
                .fallbackToDestructiveMigration().build().also { instance = it }
        }
    }
}
