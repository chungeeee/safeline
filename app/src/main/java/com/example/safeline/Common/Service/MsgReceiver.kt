package com.example.safeline.Common.Service

import android.content.BroadcastReceiver
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.provider.Telephony
import android.telephony.SmsMessage
import android.telephony.TelephonyManager
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.safeline.Common.API.Agent.Model.FileMessageData
import com.example.safeline.Common.API.ResultDataFormat
import com.example.safeline.Common.API.RetrofitClient
import com.example.safeline.Common.Helper.Utils
import com.example.safeline.data.db.entity.MessageEntity
import com.example.safeline.data.utils.DatabaseProvider
import com.google.gson.Gson
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody
import retrofit2.Call
import retrofit2.Response
import java.lang.StringBuilder

class MsgReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context?, intent: Intent?) {
        log("문자 이벤트 발생")
        // SMS 수신 액션 확인
        if(intent?.action.equals(Telephony.Sms.Intents.SMS_RECEIVED_ACTION)) {
            log("SMS 수신 이벤트")

            // SMS 수신
            val pdus = intent?.extras?.get("pdus") as Array<Any>
            sendMessage(pdus, intent, context!!)

        }
        // 발송하는 이벤트는 따로 정책상 조회 불가
    }

    fun register(context: Context?) {
        //  Receiver를 통해서 사용할 Action을 등록한다.
        val intentFilter = IntentFilter()
        intentFilter.addAction(Telephony.Sms.Intents.SMS_RECEIVED_ACTION)
        context?.registerReceiver(this, intentFilter)
    }

    fun unregister(context: Context?) {
        context?.unregisterReceiver(this)
    }




    private fun sendMessage(pdus: Array<Any>, intent: Intent, context: Context) {
        // 실제 문자를 수신 받았을때, API로 호출하는 함수
        var target_phone_number = ""
        var message = StringBuilder()
        var corp_phone_number = ""

        var message_datetime: Long = -1L

        var message_date: String = ""
        var message_time: String = ""
        val smsId = getRecentSmsId(context)
        for (pdu in pdus) {
            val smsMessage = SmsMessage.createFromPdu(pdu as ByteArray, intent.getStringExtra("format"))
            message.append(smsMessage.messageBody.toString())
            message_datetime = smsMessage.timestampMillis.toLong()
            message_time = Utils.formatTime(message_datetime).replace(":", "")
            message_date = Utils.formatDate(message_datetime).replace("-", "")
            target_phone_number = smsMessage.originatingAddress.toString()
            Log.d("sms", "문자:" + smsMessage.messageBody.toString())
            Log.d("sms", "스트링빌더:" + message.toString())
        }

        val messageEntity = MessageEntity(
                type = "SMS",
                text = message.toString(),
                attachments = mutableListOf(), // SMS에는 첨부 파일이 없음
                messageDatetime = Utils.formatDate(message_datetime) + " " + Utils.formatTime(message_datetime),
                opponentPhoneNumber = target_phone_number,
                isSuccess = "N",
                uri = "content://sms/$smsId",
                saveStatus = "N",
                memo = "",
                dataIndex = ""
        )

        val messageDao = DatabaseProvider.getInstance(context!!).messageDao()
        var result = -1L
        CoroutineScope(Dispatchers.IO).launch {
            result = messageDao.insertMessage(messageEntity)
            if(result != -1L){
                messageDao.insertSuccess("Y", result)
                Log.d("SMSReceiver", "인서트 성공 : $result" )
            }else{
                Log.e("SMSReceiver", "인서트실패")
            }
        }


        // ip 찾기
        val agentUrl    = Utils.getAgentUrl(context)
        val token       = Utils.getToken(context)

        if(ContextCompat.checkSelfPermission(context, android.Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED) {
            val telephonyManager = context.getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
            corp_phone_number = telephonyManager.line1Number.toString()
            if(corp_phone_number.contains("+82")) {
                corp_phone_number = corp_phone_number.replace("+82", "0")
            }
        }

        // 토큰이랑 URL 없으면 아예 실행안되도록
        if(token != null && agentUrl != null) {

            RetrofitClient.settingAgentUrl(agentUrl)
            RetrofitClient.settingAgentToken(token)

            val apiService = RetrofitClient.agentInstance
            val newMessageData = FileMessageData(
                message.toString(),
                message_date,
                message_time,
                target_phone_number,
                "",
                "SMS",
                corp_phone_number

            )

            val gson = Gson()
            val metaDataJson = gson.toJson(newMessageData.copy())
            val metadataBody = RequestBody.create("application/json".toMediaTypeOrNull(), metaDataJson)
            val filedata:List<MultipartBody.Part>? = null
            apiService.sendFileMsg(filedata,metadataBody)
                .enqueue(object : retrofit2.Callback<ResultDataFormat> {
                    override fun onResponse(
                        call: Call<ResultDataFormat>,
                        response: Response<ResultDataFormat>
                    ) {
                        if (response.isSuccessful) {
                            Log.d(ContentValues.TAG, "API 호출 성공, 서버 성공")
                            val responseData: ResultDataFormat? = response.body()
                            if (responseData != null) {
                                if(responseData.resultCode != "S0000")
                                {
                                    Utils.printToast(context, " [${responseData.resultCode}] ${responseData.resultMsg} ")
                                }else{
                                    Utils.printToast(context, " [${responseData.resultCode}] ${responseData.resultMsg} ")
                                    CoroutineScope(Dispatchers.IO).launch {
                                        messageDao.updateSuccess("Y", responseData.dataIndex, result)
                                        Log.d("UPDATE", "업데이트함")
                                    }
                                }

                            } else {
                                Log.d(ContentValues.TAG,  "응답 데이터 포맷 에러 DF0001")
                                Utils.printToast(context, " 응답 데이터 포맷 에러 DF0001 ")
                            }

                        } else {
                            Log.d(ContentValues.TAG, "API 호출 성공, 서버 오류")
                        }
                    }

                    override fun onFailure(call: Call<ResultDataFormat>, t: Throwable) {
                        Log.d(ContentValues.TAG, "API 호출 실패 ${t.stackTraceToString()}")
                    }
                })
        }

    }

    fun getRecentSmsId(context: Context): Long? {
        var recentSmsId: Long? = null

        val projection = arrayOf("_id")
        val sortOrder = "date DESC" // 날짜를 기준으로 내림차순 정렬

        // SMS 데이터베이스에서 가장 최근의 SMS 메시지를 쿼리
        context.contentResolver.query(
                Telephony.Sms.CONTENT_URI,
                projection,
                null,
                null,
                sortOrder
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                Log.d("test", Telephony.Sms.CONTENT_URI.toString())
                recentSmsId = cursor.getLong(cursor.getColumnIndexOrThrow("_id"))
                Log.d("RecentSMS", "Recent SMS ID: $recentSmsId")
            } else {
                Log.d("RecentSMS", "No SMS messages found")
            }
        }

        return recentSmsId
    }


    private fun log(msg: String) {
        Log.d("SMS_RECEIVER", msg)
    }


}