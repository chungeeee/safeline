package com.example.safeline.Common.Repository

import com.example.safeline.Common.Helper.LocalDatabaseHelper
import com.example.safeline.data.model.CallItem
import com.example.safeline.data.model.MessageItem
import com.example.safeline.data.model.RecordingItem

// CallLogRepository 인터페이스 구현하여 생성자를 통해 LocalDatabaseHelper 에서 데이터 가져오는 역할
class LocalItemListRepository(private val localDatabaseHelper: LocalDatabaseHelper) : LocalItemRepository{
    override fun getCallLog(): List<CallItem> {
        return localDatabaseHelper.getCallLog()
    }

    override fun getMessageLog(): List<MessageItem> {
        return localDatabaseHelper.getSMSList()
    }

    override fun getRecordingLog(): List<RecordingItem> {
        return localDatabaseHelper.getRecordingList()
    }
}