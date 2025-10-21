package dev.jstock.hrm.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

@Database(entities = [HrPoint::class, HrSession::class], version = 1)
@TypeConverters(Converters::class)
abstract class HrDatabase : RoomDatabase() {
    abstract fun hrPointDao(): HrPointDao
    abstract fun hrSessionDao(): HrSessionDao

    companion object {
        private var instance: HrDatabase? = null

        @Synchronized
        fun get(context: Context): HrDatabase {
            return instance ?: Room.databaseBuilder(
                context,
                HrDatabase::class.java,
                "hr_db"
            ).allowMainThreadQueries().build().also { instance = it }
        }
    }
}