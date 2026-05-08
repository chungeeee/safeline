package com.example.safeline.Common.Worker

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.CallLog
import android.provider.MediaStore
import android.provider.Telephony
import android.service.controls.ControlsProviderService
import android.telephony.TelephonyManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.ForegroundInfo
import androidx.work.Worker
import androidx.work.WorkerParameters
import com.example.safeline.Common.API.Agent.Model.FileCallData
import com.example.safeline.Common.API.Agent.Model.FileMessageData
import com.example.safeline.Common.API.Agent.Model.FileMissedCallData
import com.example.safeline.Common.API.ResultDataFormat
import com.example.safeline.Common.API.RetrofitClient
import com.example.safeline.Common.Helper.Utils
import com.example.safeline.R
import com.example.safeline.data.db.entity.CallRecordEntity
import com.example.safeline.data.db.entity.MessageEntity
import com.example.safeline.data.utils.DatabaseProvider
import com.google.gson.Gson
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.asRequestBody
import retrofit2.Call
import retrofit2.Response
import java.io.BufferedReader
import java.io.File
import java.io.FileOutputStream
import java.io.InputStreamReader
import java.text.SimpleDateFormat
import java.util.LinkedList
import java.util.Locale
import java.util.Queue
import java.util.TimeZone
import java.util.UUID

class SynchronizeWorker(val context: Context, workerParams: WorkerParameters) : Worker(context, workerParams) {

    private var agentFileName: String = ""
    private var agentFileType: String = ""
    private var agentTargetPhoneNumber: String = ""
    private var agentCallDate: String = ""
    private var agentCallTime: String = ""
    private var agentCallingTime: Int = 0
    private var agentCallType: String = ""

    private val CHANNEL_ID = "sync_id"
    private val NOTIFICATION_ID = System.currentTimeMillis().toInt()
    @SuppressLint("HardwareIds")
    override fun doWork(): Result {
        setForegroundAsync(createForegroundInfo())
        fetchCallRecordingMetaData()
        Thread.sleep(1000)
        getSmsData()
        Thread.sleep(1000)
        findMmsId()
        val notificationManager = NotificationManagerCompat.from(context)
        notificationManager.cancel(NOTIFICATION_ID)
        return Result.success()
    }

    private fun createForegroundInfo(): ForegroundInfo {
        // 채널 ID, 아이콘, 제목, 내용 등을 설정하여 알림 정보를 생성합니다.
        val notification= NotificationCompat.Builder(context, CHANNEL_ID)
            .setContentTitle("SafeLine")
            .setContentText("최초 동기화 실행중 입니다.")
            .setSmallIcon(R.drawable.safeline_logo_img)
            .setOngoing(true)
            .build()

        createNotificationChannel()

        return ForegroundInfo(NOTIFICATION_ID, notification)
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "SafeLine Synchro Channel",
            NotificationManager.IMPORTANCE_DEFAULT
        )
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(channel)
    }

    private fun formatTCall(timestamp: Long, seconds: Int): String {
        val timestamp = timestamp
        val dateFormat = SimpleDateFormat("yyyyMMddHHmm")
        val date = dateFormat.format(timestamp)
        return date
    }

    private fun formatDefaultCall(timestamp: Long, seconds: Int): String {
        val timestamp = timestamp
        val timeFormat = SimpleDateFormat("yyMMdd_HHmm")
        val time = timeFormat.format(timestamp).toString()
        return time
    }

    private fun createBaseDate(date: String): Long? {
        val format = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
        format.timeZone = TimeZone.getTimeZone("UTC")
        return format.parse(date)?.time
    }

    private val callRecordQueue: Queue<List<Any>> = LinkedList()
    private var isCallRecordUploading = false
    private fun fetchCallRecordingMetaData() {

        // 변수 초기화
        agentFileName = ""
        agentFileType = ""
        agentTargetPhoneNumber = ""
        agentCallDate = ""
        agentCallTime = ""
        agentCallingTime = 0

        Log.d(ControlsProviderService.TAG, "통화 녹취 및 부재중 내역 최초 동기화 시작")

        // 통화 기록을 가져오기 위한 쿼리
        val date = "2023-01-01 00:00:00"
        val baseDate = createBaseDate(date)

        val callLogSelection = "${CallLog.Calls.DATE} > $baseDate"
        val callLogSortOrder = "${CallLog.Calls.DATE} ASC"
        val callLogCursor = context.contentResolver.query(
            CallLog.Calls.CONTENT_URI,
            null,
            callLogSelection,
            null,
            callLogSortOrder
        )

        callLogCursor?.use { cursor ->
            while (cursor.moveToNext()) {
                // Index 체크
                val phoneNumberIndex = cursor.getColumnIndex(CallLog.Calls.NUMBER)
                val callDateIndex = cursor.getColumnIndex(CallLog.Calls.DATE)
                val callDurationIndex = cursor.getColumnIndex(CallLog.Calls.DURATION)
                val type = cursor.getInt(cursor.getColumnIndexOrThrow(CallLog.Calls.TYPE))

                val receiveTime = cursor.getLong(callDateIndex)
                // FileCallData 변수
                agentCallDate = Utils.formatDate(cursor.getLong(callDateIndex))
                agentCallTime = Utils.formatTime(cursor.getLong(callDateIndex))
                agentCallingTime = cursor.getInt(callDurationIndex)
                agentTargetPhoneNumber = cursor.getString(phoneNumberIndex)

                if(type == CallLog.Calls.INCOMING_TYPE) {
                    agentCallType = "R"
                } else if(type == CallLog.Calls.OUTGOING_TYPE) {
                    agentCallType = "S"
                }

                if(type != CallLog.Calls.MISSED_TYPE) {
                    if(phoneNumberIndex >= 0 && callDateIndex >= 0 && callDurationIndex >= 0) {

                        // 전화번호, 날짜, 통화시간 등 가져와서 파일명 포맷 만들어주기
                        val callDate = cursor.getLong(callDateIndex)
                        val callDuration = cursor.getInt(callDurationIndex)

                        val callDateTCallApp = formatTCall(callDate, callDuration)
                        val callDateCallApp = formatDefaultCall(callDate, callDuration)

                        Log.d(ControlsProviderService.TAG, " T전화 $callDateTCallApp")
                        Log.d(ControlsProviderService.TAG, " 전화 $callDateCallApp")

                        Log.d(ControlsProviderService.TAG, "예상 파일 명 : $agentTargetPhoneNumber _ $callDateTCallApp")

                        // 경로 찾기
                        val callRecordingUri = getCallRecordingUri(receiveTime, callDuration)
                        if(callRecordingUri != null) {
                            insertCallRecordData(callRecordingUri)
                            Thread.sleep(1000)
                        } else {
                            Log.d(ControlsProviderService.TAG, " 경로 없음 ")
                        }
                    }
                } else {
                    if(phoneNumberIndex >= 0 && callDateIndex >= 0 && callDurationIndex >= 0) {
                        // 경로 찾기
                        insertMissedCallLog()
                        Thread.sleep(1000)
                    }
                }
            }
            Thread.sleep(1000)
        }
        sendCallRecordDataNext()
    }

    private fun sendCallRecordDataNext() {
        while(callRecordQueue.isNotEmpty()) {
            if(!isCallRecordUploading) {
                val data: List<Any> = callRecordQueue.poll()!!
                if(data[2] == "S") {
                    isCallRecordUploading = true
                    sendCallRecordData(data[0] as RequestBody, data[1] as Long, data[3] as MultipartBody.Part)
                } else {
                    isCallRecordUploading = true
                    sendMissedCallLog(data[0] as FileMissedCallData, data[1] as Long)
                }
                isCallRecordUploading = false
                Thread.sleep(1000)
            }
        }
        Log.d(ControlsProviderService.TAG, "통화 녹취 및 부재중 내역 동기화 종료")
    }

    private fun getCallRecordingUri(receiveTime: Long, callDuration: Int): String? {
        // 녹취파일 경로 찾기
        Log.d(ControlsProviderService.TAG, " getCallRecordingUri 함수 ")
        val receiveTimeInSeconds = receiveTime / 1000
        val endTimeInSeconds = receiveTimeInSeconds + ((callDuration + 5)*1000)

        val audioProjection = arrayOf(MediaStore.Audio.Media.DATA, MediaStore.Audio.Media.DATE_ADDED)
        val audioSelection = "${MediaStore.Audio.Media.DATE_ADDED} >= $receiveTimeInSeconds AND ${MediaStore.Audio.Media.DATE_ADDED} < $endTimeInSeconds"
        val audioSortOrder = "${MediaStore.Audio.Media.DATE_ADDED} ASC"
        Log.d(ControlsProviderService.TAG, audioSelection)
        Log.d(ControlsProviderService.TAG, audioSortOrder)
        val audioCursor = context.contentResolver.query(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            audioProjection,
            audioSelection,
            null,
            audioSortOrder
        )

        audioCursor?.use { cursor ->
            if (cursor.moveToFirst()) {
                val filePathIndex = cursor.getColumnIndex(MediaStore.Audio.Media.DATA)

                // FileCallData
                val splitFileName = cursor.getString(filePathIndex).split("/")
                agentFileName = splitFileName[(splitFileName.size - 1)]
                agentFileType = agentFileName.split(".")[1]

                Log.d(ControlsProviderService.TAG, " 녹음파일 filePathIndex 확인 : $filePathIndex ")


                if (filePathIndex >= 0) {
                    val filePath = cursor.getString(filePathIndex)

                    Log.d(ControlsProviderService.TAG, " 녹음파일 절대경로 확인 : $filePath ")

                    return filePath
                }
            }
        }
        return null
    }

    private fun getCallRecordingData(callRecordingPath: String): MultipartBody.Part {
        // 녹취파일을 ByteArray로 보내고 Base64로 한번더 바꾼다. (ByteArray로만 쓰게 되면 파일 손상이 있어 정상적인 파일로 중개서버에 저장할 수 없음)
        Log.d(ControlsProviderService.TAG, " getCallRecordingMetaData 함수 ")

        // 그냥 ByteArray로 보내면 파일 손상으로 Base64로 한번 더 묶어줌
        val file = File(callRecordingPath)
        val requestFile = RequestBody.create("audio/m4a".toMediaTypeOrNull(), file)
        val part = MultipartBody.Part.createFormData("file", file.name, requestFile)

        return part
    }



    private fun insertCallRecordData(callRecordingUri: String) {
        // API를 실행하여 실제로 데이터를 중개서버로 보내는 함수
        var corp_phone_number = ""

        Log.d(ControlsProviderService.TAG, "processCallRecordingMetaData")
        val callRecordingdata = getCallRecordingData(callRecordingUri)
        if(callRecordingdata != null) {

            Log.d(ControlsProviderService.TAG, " 녹취 데이터 있음 ")

            //local DB entity 초기화
            val callRecordEntity = CallRecordEntity(
                type = agentCallType,
                isSuccess = "N",
                opponentPhoneNumber = agentTargetPhoneNumber.toString(),
                callDateTime = agentCallDate + " " + agentCallTime,
                duration = Utils.formatDuration(agentCallingTime.toInt()) ,
                recordFilePath = callRecordingUri,
                saveStatus = "N",
                memo = "",
                dataIndex = "",
            )


            val callRecordDao = DatabaseProvider.getInstance(context).callRecordDao()
            var local_result = -1L
            CoroutineScope(Dispatchers.IO).launch {
                local_result = callRecordDao.insertCallRecord(callRecordEntity)
                if(local_result != -1L){
                    callRecordDao.insertSuccess("Y", local_result)
                    Log.d("CallReceiver", "인서트 성공 : $local_result" )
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
                            corp_phone_number = telephonyManager.line1Number
                            if(corp_phone_number.contains("+82")) {
                                corp_phone_number = corp_phone_number.replace("+82", "0")
                            }
                        }

                        val callDate = agentCallDate.replace("-", "").trim()
                        val callTime = agentCallTime.replace(":", "").trim()

                        val newCallData = FileCallData(
                            agentFileName,
                            agentFileType,
                            "",
                            agentTargetPhoneNumber,
                            callDate,
                            callTime,
                            agentCallingTime,
                            corp_phone_number,
                            ""
                        )

                        val gson = Gson()
                        val fileCallFileDataJson = gson.toJson(newCallData)
                        val fileCallFileDataRequestBody = RequestBody.create("application/json".toMediaTypeOrNull(), fileCallFileDataJson)

                        val data = arrayOf(fileCallFileDataRequestBody, local_result, "S", callRecordingdata)
                        callRecordQueue.add(data.toList())
                    }
                }else{
                    Log.e("CallReceiver", "인서트실패")
                }
            }
        }
    }

    private fun sendCallRecordData(newCallData: RequestBody, localIndex: Long, file: MultipartBody.Part) {
        val callRecordDao = DatabaseProvider.getInstance(context).callRecordDao()
        val apiService = RetrofitClient.agentInstance
        apiService.sendFileCall(newCallData, file)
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
                                callRecordDao.updateSuccess("Y", responseData.dataIndex, localIndex)
                            }
                        }
                        Log.d("update", "업데이트성공")
                    } else {
                        Log.d(ContentValues.TAG, "API 호출 성공, 서버 오류")
                    }
                }

                override fun onFailure(call: Call<ResultDataFormat>, t: Throwable) {
                    Log.d(ContentValues.TAG, "API 호출 실패")
                }
            })
    }

    private fun insertMissedCallLog() {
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

                    val callDate = agentCallDate.replace("-", "").trim()
                    val callTime = agentCallTime.replace(":", "").trim()

                    val newCallData = FileMissedCallData(
                        agentTargetPhoneNumber,
                        callDate,
                        callTime,
                        corp_phone_number,
                        ""
                    )

                    val data = arrayOf(newCallData, local_result, "M")
                    callRecordQueue.add(data.toList())
                }
            }else{
                Log.e("CallReceiver", "인서트실패")
            }
        }
    }

    private fun sendMissedCallLog(newCallData: FileMissedCallData, localIndex: Long) {
        val callRecordDao = DatabaseProvider.getInstance(context).callRecordDao()
        val apiService = RetrofitClient.agentInstance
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
                                callRecordDao.updateSuccess("Y", responseData.dataIndex, localIndex)
                            }
                        }
                        Log.d("update", "업데이트성공")
                    } else {
                        Log.d(ContentValues.TAG, "API 호출 성공, 서버 오류")
                    }
                }

                override fun onFailure(call: Call<ResultDataFormat>, t: Throwable) {
                    Log.d(ContentValues.TAG, "API 호출 실패")
                }
            })
    }

    private fun getSmsData() {
        Log.d(ControlsProviderService.TAG, "SMS 수신 내역 최초 동기화 시작")
        var corp_phone_number = ""

        val date = "2023-01-01 00:00:00"
        val baseDate = createBaseDate(date)
        Log.d("baseDate", baseDate.toString())

        val smsLogSelection = "${Telephony.Sms.DATE} >= $baseDate"
        val smsLogSortOrder = "${Telephony.Sms.DATE} ASC"
        val smsLogCursor = context.contentResolver.query(
            Telephony.Sms.CONTENT_URI,
            null,
            smsLogSelection,
            null,
            smsLogSortOrder
        )

        smsLogCursor?.use { cursor ->
            while (cursor.moveToNext()) {
                val index = cursor.getColumnIndexOrThrow(Telephony.Sms._ID)
                val addressIndex = cursor.getColumnIndex(Telephony.Sms.ADDRESS)
                val receiveDateIndex = cursor.getColumnIndex(Telephony.Sms.DATE)
                val body = cursor.getString(cursor.getColumnIndexOrThrow(Telephony.Sms.BODY))
                val type = cursor.getInt(cursor.getColumnIndexOrThrow(Telephony.Sms.TYPE))
                if(type != 1) {
                    continue
                }

                val smsId = cursor.getString(index)
                val target_phone_number = cursor.getString(addressIndex)
                val msgDatetime = cursor.getLong(receiveDateIndex)
                val msgTime = Utils.formatTime(msgDatetime).replace(":", "")
                val msgDate = Utils.formatDate(msgDatetime).replace("-", "")

                val messageEntity = MessageEntity(
                    type = "SMS",
                    text = body,
                    attachments = mutableListOf(), // SMS에는 첨부 파일이 없음
                    messageDatetime = Utils.formatDate(msgDatetime) + " " + Utils.formatTime(msgDatetime),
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
                        body,
                        msgDate,
                        msgTime,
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
                Thread.sleep(1000)
            }
        }
        Log.d(ControlsProviderService.TAG, "SMS 수신 내역 동기화 작업 종료")
    }

    private fun findMmsId() {
        Log.d(ControlsProviderService.TAG, "MMS 수신 내역 최초 동기화 시작")

        val date = "2023-01-01 00:00:00"
        val baseDate = createBaseDate(date)?.div(1000)

        val mmsUri: Uri = Uri.parse("content://mms/inbox")
        val selection = "date >= $baseDate"
        val cursor = context?.contentResolver?.query(mmsUri, null, selection, null, "date asc")

        cursor?.use { cursor ->
            while (cursor.moveToNext()) {
                val id = cursor.getString(cursor.getColumnIndexOrThrow("_id"))
                getMmsData(id)
            }
        }
        Log.d(ControlsProviderService.TAG, "MMS 수신 내역 동기화 작업 종료")
    }

    private fun getMmsData(id: String) {
        val date = "2023-01-01 00:00:00"
        val baseDate = createBaseDate(date)

        val addrProjection = arrayOf("address", "msg_id", "type")
        val addrSelection = "msg_id = $id"
        val addrCursor = context?.contentResolver?.query(Uri.parse("content://mms/addr"), addrProjection, addrSelection, null, "msg_id ASC")

        addrCursor?.use { cursor ->
            while(cursor.moveToNext()) {
                val address = cursor.getString(cursor.getColumnIndexOrThrow("address"))
                val messageId = cursor.getString(cursor.getColumnIndexOrThrow("msg_id"))
                val type = cursor.getInt(cursor.getColumnIndexOrThrow("type"))

                when (type) {
                    137 -> Log.d("MMSReceiver", "수신")
                    151 -> Log.d("MMSReceiver", "발신")
                    130 -> Log.d("MMSReceiver", "CC")
                    else -> Log.d("MMSReceiver", "모르는거")
                }
                if (type == 137) {
                    Log.d("MMSReceiver", "Message ID: $messageId, Address: $address")
                    queryMmsContent(context, messageId)
                }
            }
        }
    }

    private fun queryMmsContent(context: Context?, messageId: String) {
        // MMS 메시지의 내용 및 첨부 파일 추출
        val partProjection = arrayOf("_id", "ct", "_data", "text")
        val partUri = Uri.parse("content://mms/part")
        val selection = "mid=$messageId"
        val partCursor = context?.contentResolver?.query(partUri, partProjection, selection, null, null)
        var body: String? = null
        var partUriList: MutableList<String> = mutableListOf()

        partCursor?.use { partCursor ->
            while (partCursor.moveToNext()) {
                val partId = partCursor.getString(partCursor.getColumnIndexOrThrow("_id"))
                val type = partCursor.getString(partCursor.getColumnIndexOrThrow("ct"))

                if ("text/plain" == type) {
                    val data = partCursor.getString(partCursor.getColumnIndexOrThrow("_data"))
                    body = if (data != null) {
                        // MMS with a text part
                        getMmsText(context, partId)
                    } else {
                        partCursor.getString(partCursor.getColumnIndexOrThrow("text"))
                    }
                    // 텍스트 내용 처리
                    Log.d("MMSReceiver", "MMS Text: $body")
                } else if (type.startsWith("image/")) {
                    // 이미지 첨부 파일 처리
                    val partUri = Uri.parse("content://mms/part/$partId")
                    Log.d("MMSReceiver", "MMS Image URI: $partUri")

                    partUriList.add(partUri.toString())
                }
            }
            if (body != null || partUriList.isNotEmpty()) {
                sendMmsMessage(context, body, partUriList, messageId)
            }
            Thread.sleep(1000)
        }
    }

    private fun getMmsText(context: Context?, id: String): String {
        val uri = Uri.parse("content://mms/part/$id")
        val sb = StringBuilder()
        val inputStream = context?.contentResolver?.openInputStream(uri)
        val reader = InputStreamReader(inputStream, "UTF-8")
        val buffer = BufferedReader(reader)
        var line: String? = buffer.readLine()
        while (line != null) {
            sb.append(line)
            line = buffer.readLine()
        }
        inputStream?.close()
        return sb.toString()
    }

    private fun sendMmsMessage(context: Context?, body: String?, partUri: MutableList<String>, messageId: String) {
        // 송신자 연락처
        var address = ""
        var corp_phone_number = ""
        val addrProjection = arrayOf("address")
        val selection = "msg_id=$messageId"
        val addrCursor = context?.contentResolver?.query(Uri.parse("content://mms/addr"), addrProjection, selection, null, null)

        addrCursor?.use { cursor ->
            if (cursor.moveToFirst()) {
                address = cursor.getString(cursor.getColumnIndexOrThrow("address"))
            }
        }

        // 수신 날짜, 시간
        var receive_time: Long = 0
        val mmsProjection = arrayOf("date")
        val mmsSelection = "_id=$messageId"
        val mmsCursor = context?.contentResolver?.query(Uri.parse("content://mms"), mmsProjection, mmsSelection, null, null)

        mmsCursor?.use { cursor ->
            if (cursor.moveToFirst()) {
                receive_time = cursor.getLong(cursor.getColumnIndexOrThrow("date"))
            }
        }

        val received_date = Utils.formatDateForMMS(receive_time).replace("-", "")
        val received_time = Utils.formatTimeForMMS(receive_time).replace(":", "")

        val messageEntity = MessageEntity(
            type = "MMS",
            text = body.toString(),
            attachments = partUri,
            messageDatetime = Utils.formatDateForMMS(receive_time) + " " + Utils.formatTimeForMMS(receive_time),
            opponentPhoneNumber = address,
            isSuccess = "N",
            uri = "content://mms/$messageId",
            saveStatus = "N",
            memo = "",
            dataIndex = ""
        )

        val messageDao = DatabaseProvider.getInstance(context!!).messageDao()
        var result = -1L
        CoroutineScope(Dispatchers.IO).launch {
            result = messageDao.insertMessage(messageEntity)
            if (result != -1L) {
                messageDao.insertSuccess("Y", result)
                Log.d("MMSReceiver", "인서트 성공 : $result")

            } else {
                Log.e("MMSReceiver", "인서트실패")
            }
        }

        // ip 찾기
        val agentUrl = Utils.getAgentUrl(context)
        val token = Utils.getToken(context)

        // 토큰이랑 URL 없으면 아예 실행안되도록
        if (token != null && agentUrl != null) {

            RetrofitClient.settingAgentUrl(agentUrl)
            RetrofitClient.settingAgentToken(token)

            if (ContextCompat.checkSelfPermission(context, android.Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED) {
                val telephonyManager = context.getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
                corp_phone_number = telephonyManager.line1Number.toString()
                if(corp_phone_number.contains("+82")) {
                    corp_phone_number = corp_phone_number.replace("+82", "0")
                }
            }

            val apiService = RetrofitClient.agentInstance
            val newMessageData = FileMessageData(
                body.toString(),
                received_date,
                received_time,
                address,
                "",
                "MMS",
                corp_phone_number

            )
            val gson = Gson()
            val metaDataJson = gson.toJson(newMessageData.copy())
            val metadataBody = RequestBody.create("application/json".toMediaTypeOrNull(), metaDataJson)
            val filedata: List<MultipartBody.Part>? = filesToMultipartBodyParts(context, partUri, "file_data[]")
            Log.d("멀티파트", filedata.toString())
            apiService.sendFileMsg(filedata, metadataBody)
                .enqueue(object : retrofit2.Callback<ResultDataFormat> {
                    override fun onResponse(
                        call: Call<ResultDataFormat>,
                        response: Response<ResultDataFormat>
                    ) {
                        if (response.isSuccessful) {
                            Log.d(ContentValues.TAG, "API 호출 성공, 서버 성공")
                            val responseData: ResultDataFormat? = response.body()
                            if (responseData != null) {
                                if (responseData.resultCode != "S0000") {
                                    Utils.printToast(context, " [${responseData.resultCode}] ${responseData.resultMsg} ")
                                } else {
                                    Utils.printToast(context, " [${responseData.resultCode}] ${responseData.resultMsg} ")
                                    CoroutineScope(Dispatchers.IO).launch {
                                        messageDao.updateSuccess("Y", responseData.dataIndex, result)
                                        Log.d("UPDATE", "업데이트함")
                                    }
                                }

                            } else {
                                Log.d(ContentValues.TAG, "응답 데이터 포맷 에러 DF0001")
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

    private fun uriToBitmap(context: Context, uri: Uri): File {
        var uuId = UUID.randomUUID()
        val inputStream = context.contentResolver.openInputStream(uri)
        val bitmap = BitmapFactory.decodeStream(inputStream)
        val outputFile = File(context.cacheDir, "temp_file_$uuId")
        val outputStream = FileOutputStream(outputFile)
        bitmap.compress(Bitmap.CompressFormat.JPEG, 80, outputStream)
        outputStream.close()

        return outputFile
    }

    // 파일을 RequestBody로 변환
    private fun fileToRequestBody(file: File): RequestBody {
        return file.asRequestBody("image/*".toMediaTypeOrNull())
    }

    // 파일을 MultipartBody.Part로 변환
    private fun fileToMultipartBodyPart(file: File, paramName: String): MultipartBody.Part {
        val requestBody = fileToRequestBody(file)
        return MultipartBody.Part.createFormData(paramName, file.name, requestBody)
    }

    private val convertQueue: Queue<String> = LinkedList()
    private var isConverting = false

    // 여러 개의 파일 URI를 받아서 MultipartBody.Part 리스트로 변환
    private fun filesToMultipartBodyParts(context: Context, fileUris: List<String>, paramName: String): List<MultipartBody.Part> {
        var parts = mutableListOf<MultipartBody.Part>()
        for (uri in fileUris) {
            convertQueue.add(uri)
        }
        parts = convertNext(context, paramName).toMutableList()
        return parts
    }

    private fun convertNext(context: Context, paramName: String): List<MultipartBody.Part> {
        val parts = mutableListOf<MultipartBody.Part>()
        while(convertQueue.isNotEmpty()) {
            if(!isConverting) {
                val uri = convertQueue.poll()
                if(uri != null) {
//                    val file = uriToFile(context, Uri.parse(uri))
                    val file = uriToBitmap(context, Uri.parse(uri))
                    val filePart = fileToMultipartBodyPart(file, paramName)
                    parts.add(filePart)
                    isConverting = true
                }
                isConverting = false
                Thread.sleep(1000)
            }
        }
        return parts
    }
}