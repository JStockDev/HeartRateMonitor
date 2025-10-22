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

@Entity
data class HrSession @OptIn(ExperimentalTime::class) constructor(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    @ColumnInfo("start_date") val startDate: Instant,
    @ColumnInfo("end_date") val endDate: Instant,
    @ColumnInfo("name") val name: String,
    @ColumnInfo("data") val data: List<HrPoint>,
)

@Dao
interface HrSessionDao {
    @Query("SELECT * FROM HrSession")
    fun getAll(): List<HrSession>

    @Query("SELECT * FROM HrSession")
    fun getAllFlow(): Flow<List<HrSession>>

    @Insert
    fun insertSession(session: HrSession)
}