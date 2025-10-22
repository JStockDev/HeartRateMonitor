package dev.jstock.hrm.database

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow
import kotlin.time.ExperimentalTime
import kotlinx.datetime.Instant
import kotlinx.serialization.Serializable

@OptIn(ExperimentalTime::class)
@Entity
@Serializable
data class HrPoint(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    @ColumnInfo("timestamp") val timestamp: Instant,
    @ColumnInfo("heart_rate") val heartRate: Int?,
    @ColumnInfo("ecg") val ecg: Double,
)

@Dao
interface HrPointDao {
    @Query("SELECT * FROM HrPoint ORDER BY id")
    fun getAllECGData(): List<HrPoint>

    @Query("SELECT * FROM HrPoint ORDER BY id DESC LIMIT :size")
    fun getECGData(size: Int): List<HrPoint>

    @Query("SELECT *  FROM HrPoint ORDER BY ID")
    fun getECGData(): Flow<HrPoint>

    @Insert
    fun insertPoint(ecgPoint: HrPoint)
    @Insert
    fun insertPoints(ecgPoints: List<HrPoint>)

    @Query("DELETE FROM HrPoint")
    fun clear()
}