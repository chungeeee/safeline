package com.example.safeline.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.example.safeline.data.db.entity.CallRecordEntity
import com.example.safeline.data.db.entity.MessageEntity

@Dao
interface MessageDao {
    @Insert
    suspend fun insertMessage(message: MessageEntity):Long

    @Query("UPDATE messages SET saveStatus = :saveStatus WHERE id = :id")
    suspend fun insertSuccess(saveStatus: String, id:Long)

    @Query("SELECT * FROM messages WHERE saveStatus = 'Y' ORDER BY messageDatetime DESC")
    suspend fun getAllMessages(): List<MessageEntity>

    @Query("UPDATE messages SET isSuccess = :isSuccess, dataIndex = :dataIndex WHERE id = :id")
    suspend fun updateSuccess(isSuccess : String, dataIndex: String, id:Long)

    @Query("UPDATE messages SET saveStatus = :saveStatus WHERE isSuccess = 'Y' AND saveStatus = 'Y'")
    suspend fun deleteSentData(saveStatus : String)

    @Query("SELECT * FROM messages WHERE saveStatus='Y' AND isSuccess = 'N' ORDER BY messageDatetime ASC")
    suspend fun getFailedDataList(): List<MessageEntity>

    @Query("UPDATE messages SET memo = :memo WHERE id = :id")
    suspend fun updateMemo(memo: String, id: Long)

    @Query("SELECT * FROM messages WHERE opponentPhoneNumber Like '%' || :search || '%' AND saveStatus = 'Y' ORDER BY id DESC")
    suspend fun getSearchMessages(search: String): List<MessageEntity>
}