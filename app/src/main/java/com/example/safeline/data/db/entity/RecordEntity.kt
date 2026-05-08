package com.example.safeline.data.db.entity

import android.util.Log
import androidx.room.Entity
import androidx.room.PrimaryKey
import java.time.Duration

@Entity(tableName = "records")
data class RecordEntity(
        @PrimaryKey(autoGenerate = true) val id: Long = 0,
        val recordingTime: String, // 녹음 시간
        val recordDate: String, // 녹음한 시간
        val fileName : String, // 녹음 파일명
        val recordFilePath : String, //녹음파일 경로
        val isSuccess : String, // Api 송수신여부
        val saveStatus : String,
        val memo : String,
        val dataIndex : String,
        val productCode: String,
)