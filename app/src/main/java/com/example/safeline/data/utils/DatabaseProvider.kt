package com.example.safeline.data.utils

import android.content.Context
import androidx.room.Room
import com.example.safeline.data.db.AppDatabase

object DatabaseProvider {
    private var instance: AppDatabase? = null

    fun getInstance(context: Context): AppDatabase {
        synchronized(this) {
            return instance ?: buildDatabase(context).also { instance = it }
        }
    }

    private fun buildDatabase(context: Context): AppDatabase {
        return Room.databaseBuilder(
                context.applicationContext,
                AppDatabase::class.java,
                "app_database"
        ).build()
    }
}