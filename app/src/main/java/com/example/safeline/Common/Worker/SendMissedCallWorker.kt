package com.example.safeline.Common.Worker

import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CallLog
import android.service.controls.ControlsProviderService
import android.telephony.TelephonyManager
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import com.example.safeline.Common.API.Agent.Model.FileMissedCallData
import com.example.safeline.Common.API.ResultDataFormat
import com.example.safeline.Common.API.RetrofitClient
import com.example.safeline.Common.Helper.Utils
import com.example.safeline.data.db.entity.CallRecordEntity
import com.example.safeline.data.utils.DatabaseProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.launch
import retrofit2.Call
import retrofit2.Response
import java.util.Date

class SendMissedCallWorker(val context: Context, workerParams: WorkerParameters) : Worker(context, workerParams) {

    private var agentTargetPhoneNumber: String = ""
    private var agentCallDate: String = ""
    private var agentCallTime: String = ""
    private var agentCallingTime: Int = 0
    override fun doWork(): Result {
        val isRunningSyncSharedPreferences = context.getSharedPreferences("synchronizing", Context.MODE_PRIVATE)
        val isSyncRun = isRunningSyncSharedPreferences.getBoolean("sync_run", false)
        if(isSyncRun) {
            Log.d("change_send_time", "동기화 진행중")
            return Result.failure()
        } else {
            missedCallLog()
            return Result.success()
        }
//        if(synchronizeWorkInfo != null && (synchronizeWorkInfo.state == WorkInfo.State.ENQUEUED || synchronizeWorkInfo.state == WorkInfo.State.SUCCEEDED)) {
//            return Result.failure()
//        } else {
//            missedCallLog()
//            return Result.success()
//        }
    }

    private fun missedCallLog() {
        val sendTimeSharedPreferences = context.getSharedPreferences("SendMissedCallTime", Context.MODE_PRIVATE)
        val sendTime = sendTimeSharedPreferences.getString("send_time", null)
        agentTargetPhoneNumber = ""
        agentCallDate = ""
        agentCallTime = ""
        agentCallingTime = 0
        val receivedCallTime = Date().time

        val callLogSelection = "${CallLog.Calls.TYPE} = '${CallLog.Calls.MISSED_TYPE}' and ${CallLog.Calls.DATE} < $receivedCallTime and ${CallLog.Calls.DATE} >= $sendTime"
        val callLogSortOrder = "${CallLog.Calls.DATE} ASC"
        val callLogCursor = context.contentResolver.query(
            CallLog.Calls.CONTENT_URI,
            null,
            callLogSelection,
            null,
            callLogSortOrder
        )

        callLogCursor?.use { cursor ->
            while(cursor.moveToNext()) {
                // Index 체크
                val phoneNumberIndex = cursor.getColumnIndex(CallLog.Calls.NUMBER)
                val callDateIndex = cursor.getColumnIndex(CallLog.Calls.DATE)
                val callDurationIndex = cursor.getColumnIndex(CallLog.Calls.DURATION)

                // FileCallData 변수
                agentCallDate = Utils.formatDate(cursor.getLong(callDateIndex))
                agentCallTime = Utils.formatTime(cursor.getLong(callDateIndex))
                agentTargetPhoneNumber = cursor.getString(phoneNumberIndex)
                agentCallingTime = cursor.getInt(callDurationIndex)

                Log.d("MISSED CALL", "MISSED CALL")
                sendMissedCallLog()
            }
        }
        val sendTimeEditor = sendTimeSharedPreferences.edit()
        sendTimeEditor.putString("send_time", receivedCallTime.toString())
        sendTimeEditor.apply()
        Log.d("change_send_time", sendTimeSharedPreferences.getString("send_time", null).toString())
    }

    private fun sendMissedCallLog() : Boolean {
        // API를 실행하여 실제로 데이터를 중개서버로 보내는 함수
        var result : Boolean = false
        var corp_phone_number = ""

        Log.d(ControlsProviderService.TAG, "sendMissedCallLog")

        //local DB entity 초기화
        val callRecordEntity = CallRecordEntity(
            type = "M",
            isSuccess = "N",
            opponentPhoneNumber = agentTargetPhoneNumber.toString(),
            callDateTime = agentCallDate + " " + agentCallTime,
            duration = Utils.formatDuration(agentCallingTime.toInt()) ,
            recordFilePath = "",
            saveStatus = "N",
            memo = "",
            dataIndex = ""
        )

        agentCallDate = agentCallDate.replace("-", "").trim()
        agentCallTime = agentCallTime.replace(":", "").trim()

        // 데이터 클래스 정의
        // 변수 초기화
        Log.d(ControlsProviderService.TAG, " agentTargetPhoneNumber : $agentTargetPhoneNumber" )
        Log.d(ControlsProviderService.TAG, " agentCallDate : $agentCallDate" )
        Log.d(ControlsProviderService.TAG, " agentCallTime : $agentCallTime" )
        Log.d(ControlsProviderService.TAG, " agentCallingTime : $agentCallingTime" )



        val callRecordDao = DatabaseProvider.getInstance(context).callRecordDao()
        var local_result = -1L
        CoroutineScope(Dispatchers.IO).launch {
            local_result = callRecordDao.insertCallRecord(callRecordEntity)
            if(local_result != -1L){
                callRecordDao.insertSuccess("Y", local_result)
                Log.d("CallReceiver", "인서트 성공 : $local_result" )
            }else{
                Log.e("CallReceiver", "인서트실패")
            }
        }

        // ip 찾기
        val agentUrl    = Utils.getAgentUrl(context)
        val token       = Utils.getToken(context)

        Log.d(ControlsProviderService.TAG, "token 여기도 확인 $token")

        // 토큰이랑 URL 없으면 아예 실행안되도록
        if(token != null && agentUrl != null) {

            RetrofitClient.settingAgentUrl(agentUrl)
            RetrofitClient.settingAgentToken(token)

            if(ContextCompat.checkSelfPermission(context, android.Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED) {
                val telephonyManager = context.getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
                corp_phone_number = telephonyManager.line1Number.toString()
                if(corp_phone_number.contains("+82")) {
                    corp_phone_number = corp_phone_number.replace("+82", "0")
                }
            }

            val apiService = RetrofitClient.agentInstance
            val newCallData = FileMissedCallData(
                agentTargetPhoneNumber,
                agentCallDate,
                agentCallTime,
                corp_phone_number,
                ""
            )

            apiService.sendFileMissedCall(newCallData)
                .enqueue(object : retrofit2.Callback<ResultDataFormat> {
                    override fun onResponse(
                        call: Call<ResultDataFormat>,
                        response: Response<ResultDataFormat>
                    ) {
                        if (response.isSuccessful) {
                            Log.d(ContentValues.TAG, "API 호출 성공, 서버 성공")
                            val responseData = response.body()
                            Log.d("responseData", responseData.toString())
                            CoroutineScope(Dispatchers.IO).launch {
                                if (responseData != null) {
                                    callRecordDao.updateSuccess("Y", responseData.dataIndex, local_result)
                                }
                            }
                            Log.d("update", "업데이트성공")

                            result = true
                        } else {
                            Log.d(ContentValues.TAG, "API 호출 성공, 서버 오류")
                            result = false
                        }
                    }

                    override fun onFailure(call: Call<ResultDataFormat>, t: Throwable) {
                        Log.d(ContentValues.TAG, "API 호출 실패")
                        result = false
                    }
                })
        }
        return result
    }

}