package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        AcademicYearEntity::class,
        SemesterEntity::class,
        SubjectEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class AcademicDatabase : RoomDatabase() {
    abstract fun academicDao(): AcademicDao

    companion object {
        @Volatile
        private var INSTANCE: AcademicDatabase? = null

        fun getInstance(context: Context): AcademicDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AcademicDatabase::class.java,
                    "grade_ledger.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
