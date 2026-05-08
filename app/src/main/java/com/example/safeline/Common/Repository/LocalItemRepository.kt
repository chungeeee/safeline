package com.example.safeline.Common.Repository

import com.example.safeline.data.model.CallItem
import com.example.safeline.data.model.MessageItem
import com.example.safeline.data.model.RecordingItem

// 통화내역 데이터를 가져오기 위한것
interface LocalItemRepository {
    fun getCallLog(): List<CallItem>

    fun getMessageLog(): List<MessageItem>

    fun getRecordingLog(): List<RecordingItem>
}