package com.example.safeline.data.db.entity

import android.util.Log
import androidx.room.Entity
import androidx.room.PrimaryKey
import java.time.Duration

@Entity(tableName = "callRecords")
data class CallRecordEntity(
        @PrimaryKey(autoGenerate = true) val id: Long = 0,
        val type: String, // "R(수신) S(발신)"
        val duration: String, // 통화시간
        val callDateTime : String, // 수발신시간
        val opponentPhoneNumber : String, // 상대전화번호
        val isSuccess : String, // Api 송수신여부
        val recordFilePath : String, //녹취파일 경로
        val saveStatus : String,
        val memo : String,
        val dataIndex : String,
)