package com.example.safeline.Common.API.Auth

import com.example.safeline.Common.API.Auth.Model.Login
import com.example.safeline.Common.API.ResultDataFormat
import retrofit2.Call
import retrofit2.http.Body
import retrofit2.http.Field
import retrofit2.http.FormUrlEncoded
import retrofit2.http.POST

interface AuthApiService {
    @POST("/api/oauth/token")
    fun getLogin(@Body login: Login): Call<ResultDataFormat>
    @FormUrlEncoded
    @POST("/api/app/update/password")
    fun updatePassword(@Field("newPassword") newPassword: String, @Field("clientId") clientId: String, @Field("nowPassword") nowPassword: String): Call<ResultDataFormat>

//    @POST("/api/token")
//    fun getAccessToken(@Body ): Call<>
}