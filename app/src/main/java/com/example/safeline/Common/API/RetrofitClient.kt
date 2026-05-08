package com.example.safeline.Common.API

import android.content.Context
import android.service.controls.ControlsProviderService.TAG
import android.util.Log
import com.example.safeline.BuildConfig
import com.example.safeline.Common.API.Agent.AgentApiService
import com.example.safeline.Common.API.Auth.AuthApiService
import com.example.safeline.Common.API.Auth.Model.LoginResult
import com.google.gson.Gson
import com.google.gson.internal.LinkedTreeMap
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.TreeMap
import kotlin.reflect.KClass
import kotlin.reflect.KParameter
import kotlin.reflect.full.memberProperties
import kotlin.reflect.full.createInstance
import kotlin.reflect.full.primaryConstructor


object RetrofitClient {
    private val AUTH_URL = BuildConfig.AUTH_BASE_URL

    val authInstance: AuthApiService by lazy {

        // 주석은 통신 로그 확인용
        val interceptor = HttpLoggingInterceptor()
        interceptor.level = HttpLoggingInterceptor.Level.BODY

        val client = OkHttpClient.Builder()
            .addInterceptor(interceptor)
            .build()

        val retrofit = Retrofit.Builder()
            .baseUrl(AUTH_URL)
            .client(client)
            .addConverterFactory(GsonConverterFactory.create())
            .build()

        retrofit.create(AuthApiService::class.java)
    }


    private var AGENT_URL = ""      // AGENT SERVER IP : PORT
    private var TOKEN = ""          // TOKEN

    val agentInstance: AgentApiService by lazy {

        // TOKEN
        val client = OkHttpClient.Builder()
            .addInterceptor{ chain ->
                val request = chain.request().newBuilder()
                    .addHeader("Authorization", "Bearer $TOKEN")
                    .build()
                chain.proceed(request)
            }
            .build()

        Log.d(TAG, " AGENT URL 체크 ::::: $AGENT_URL ")

        val retrofit = Retrofit.Builder()
            .baseUrl(AGENT_URL)
            .client(client)
            .addConverterFactory(GsonConverterFactory.create())
            .build()

        retrofit.create(AgentApiService::class.java)
    }

    fun settingAgentUrl(agentUrl: String?) {
        AGENT_URL = "http://$agentUrl/"

        Log.d(TAG, " URL 확인 :  $AGENT_URL")
    }

    fun settingAgentToken(token: String?) {
        TOKEN = token.toString()

        Log.d(TAG, " TOKEN 확인 : $TOKEN ")
    }


    
    fun dataClassMatching(className: String, data:LinkedTreeMap<String, Any>): Any? {

        Log.d(TAG, "dataClassMatching : $className")
        // 클래스 찾기
        val clazz = findClassByName(className)

        if(clazz != null) {

            // 클래스 생성자 가져오기
            val constructor = clazz.primaryConstructor ?: return null

            // 생성자의 매개변수를 키로 하고 매개변수에 대응하는 값을 값으로 하는 맵 생성
            val paramsMap = mutableMapOf<KParameter, Any?>()
            for (param in constructor.parameters) {
                val value = data[param.name]
                if(value != null) {
                    paramsMap[param] = value
                }
            }

            val instance = constructor.callBy(paramsMap)

            Log.d(TAG, "Instance created for class $className: $instance")
            Log.d(TAG, "Mapped data: $data")

            return instance

        } else {
            println("Class $className not found. ")
            return null
        }
    }
    
    private fun findClassByName(className:String): KClass<out Any>? {

        Log.d(TAG, "findClassByName")

        // ! data Class 목록
        val classes = listOf(
            LoginResult::class,
        )
        
        // 클래스 이름으로 찾기
        return classes.find { it.simpleName == className }
    }
}