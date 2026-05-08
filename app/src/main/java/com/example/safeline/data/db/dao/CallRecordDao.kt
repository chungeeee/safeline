package com.example.safeline.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.example.safeline.data.db.entity.CallRecordEntity


@Dao
interface CallRecordDao {
    @Insert
    suspend fun insertCallRecord(callRecord:CallRecordEntity):Long

    @Query("UPDATE callRecords SET saveStatus = :saveStatus WHERE id = :id")
    suspend fun insertSuccess(saveStatus: String, id:Long)

    @Query("SELECT * FROM callRecords WHERE saveStatus = 'Y' ORDER BY callDatetime DESC")
    suspend fun getAllMessages(): List<CallRecordEntity>

    @Query("UPDATE callRecords SET isSuccess = :isSuccess, dataIndex = :dataIndex WHERE id = :id")
    suspend fun updateSuccess(isSuccess: String, dataIndex: String, id:Long)

    @Query("UPDATE callRecords SET saveStatus = :saveStatus WHERE isSuccess = 'Y' AND saveStatus = 'Y'")
    suspend fun deleteSentData(saveStatus : String)

    @Query("SELECT * FROM callRecords WHERE saveStatus='Y' AND isSuccess = 'N' ORDER BY callDateTime ASC")
    suspend fun getFailedDataList(): List<CallRecordEntity>

    @Query("UPDATE callRecords SET memo = :memo WHERE id = :id")
    suspend fun updateMemo(memo: String, id: Long)

    @Query("SELECT * FROM callRecords WHERE opponentPhoneNumber Like '%' || :search || '%' AND saveStatus = 'Y' ORDER BY callDatetime DESC")
    suspend fun getSearchMessages(search: String): List<CallRecordEntity>

}