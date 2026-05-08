package com.example.safeline.Common.API.Agent

import com.example.safeline.Common.API.Agent.Model.FileCallMemoData
import com.example.safeline.Common.API.Agent.Model.FileMessageMemoData
import com.example.safeline.Common.API.Agent.Model.FileMissedCallData
import com.example.safeline.Common.API.Agent.Model.FileRecordMemoData
import com.example.safeline.Common.API.ResultDataFormat
import okhttp3.MultipartBody
import okhttp3.RequestBody
import retrofit2.Call
import retrofit2.http.Body
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.Part

interface AgentApiService {
    @POST("/api/sendfilecall")
    @Multipart
    fun sendFileCall(
        @Part("fileCallFileData") fileRecordData: RequestBody,
        @Part file: MultipartBody.Part
    ): Call<ResultDataFormat>

    @POST("/api/updatefilecallmemo")
    fun updateFileCallMemo(@Body data: FileCallMemoData): Call<ResultDataFormat>

    @POST("/api/sendfilemsg")
    @Multipart
    fun sendFileMsg(
        @Part files:List<MultipartBody.Part>?,
        @Part("metadata") metadata: RequestBody): Call<ResultDataFormat>

    @POST("/api/updatefilemessagememo")
    fun updateFileMessageMemo(@Body data: FileMessageMemoData): Call<ResultDataFormat>

    @POST("/api/sendfilerecord")
    @Multipart
    fun sendFileRecord(
        @Part("fileRecordData") fileRecordData: RequestBody,
        @Part file: MultipartBody.Part
    ): Call<ResultDataFormat>

    @POST("/api/updatefilerecordmemo")
    fun updateFileRecordMemo(@Body data: FileRecordMemoData): Call<ResultDataFormat>

    @POST("/api/sendfilemissedcall")
    fun sendFileMissedCall(@Body data: FileMissedCallData): Call<ResultDataFormat>

}