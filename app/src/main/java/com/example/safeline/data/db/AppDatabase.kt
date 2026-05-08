package com.example.safeline.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import com.example.safeline.data.db.dao.MessageDao
import com.example.safeline.data.db.entity.MessageEntity
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.safeline.data.db.dao.CallRecordDao
import com.example.safeline.data.db.dao.RecordDao
import com.example.safeline.data.db.entity.CallRecordEntity
import com.example.safeline.data.db.entity.RecordEntity
import com.example.safeline.data.utils.Converters

@Database(entities = [MessageEntity::class, CallRecordEntity::class, RecordEntity::class], version = 1)
@TypeConverters(Converters::class) // TypeConverter 적용
abstract class AppDatabase : RoomDatabase() {
    abstract fun messageDao(): MessageDao
    abstract fun callRecordDao(): CallRecordDao
    abstract fun recordDao(): RecordDao
}
