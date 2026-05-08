package com.example.safeline.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.example.safeline.data.db.entity.CallRecordEntity
import com.example.safeline.data.db.entity.MessageEntity
import com.example.safeline.data.db.entity.RecordEntity


@Dao
interface RecordDao {
    @Insert
    suspend fun insertRecord(record: RecordEntity):Long

    @Query("UPDATE records SET saveStatus = :saveStatus WHERE id = :id")
    suspend fun insertSuccess(saveStatus: String, id:Long)

    @Query("SELECT * FROM records WHERE saveStatus = 'Y' ORDER BY recordDate DESC")
    suspend fun getAllRecords(): List<RecordEntity>

    @Query("UPDATE records SET isSuccess = :isSuccess, dataIndex = :dataIndex WHERE id = :id")
    suspend fun updateSuccess(isSuccess: String, dataIndex: String, id:Long)

    @Query("UPDATE records SET saveStatus = :saveStatus WHERE isSuccess = 'Y' AND saveStatus = 'Y'")
    suspend fun deleteSentData(saveStatus: String)

    @Query("SELECT * FROM records WHERE saveStatus='Y' AND isSuccess = 'N' ORDER BY id ASC")
    suspend fun getFailedDataList(): List<RecordEntity>

    @Query("UPDATE records SET memo = :memo, productCode = :productCode WHERE id = :id")
    suspend fun updateMemoAndProductCode(memo: String, productCode: String, id: Long)

    @Query("SELECT * FROM records WHERE fileName Like '%' || :search || '%' AND saveStatus = 'Y' ORDER BY id DESC")
    suspend fun getSearchMessages(search: String): List<RecordEntity>

}