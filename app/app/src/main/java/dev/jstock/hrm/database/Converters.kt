package dev.jstock.hrm.database

import androidx.room.TypeConverter
import kotlinx.serialization.json.Json
import kotlin.time.ExperimentalTime
import kotlinx.datetime.Instant

class Converters {
    @OptIn(ExperimentalTime::class)
    @TypeConverter
    fun instantToLong(instant: Instant): Long {
        return instant.toEpochMilliseconds()
    }

    @OptIn(ExperimentalTime::class)
    @TypeConverter
    fun longToInstant(long: Long): Instant {
        return Instant.fromEpochMilliseconds(long)
    }

    @TypeConverter
    fun hrPointToString(hrPoints: List<HrPoint>): String {
        return Json.encodeToString(hrPoints)
    }
    @TypeConverter
    fun stringToHrPoint(value: String): List<HrPoint> {
        return Json.decodeFromString(value)
    }
}