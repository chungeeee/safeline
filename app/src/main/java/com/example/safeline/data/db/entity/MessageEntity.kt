package com.example.safeline.data.db.entity

import android.net.Uri
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "messages")
data class MessageEntity(
        @PrimaryKey(autoGenerate = true) val id: Long = 0,
        val type: String, // "SMS" 또는 "MMS"
        val text: String?, // SMS 텍스트 내용, MMS의 경우 null일 수 있음
        val attachments: MutableList<String>, // 첨부 파일의 절대 경로 목록
        val messageDatetime: String, // 수발신시간
        val opponentPhoneNumber: String, // 상대전화번호
        val isSuccess: String, // Api 송수신여부
        val uri: String, // uri,
        val saveStatus : String,
        val memo : String,
        val dataIndex : String
)