package com.example.safeline.Common.Service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.IBinder
import android.provider.CallLog
import android.provider.MediaStore
import android.service.controls.ControlsProviderService.TAG
import android.telephony.PhoneStateListener
import android.telephony.TelephonyManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.safeline.Common.API.Agent.Model.FileCallData
import com.example.safeline.Common.API.ResultDataFormat
import com.example.safeline.Common.API.RetrofitClient
import com.example.safeline.Common.Helper.Utils
import com.example.safeline.Common.WebSocket.LaravelEchoSocketManager
import com.example.safeline.R
import com.example.safeline.data.db.entity.CallRecordEntity
import com.example.safeline.data.utils.DatabaseProvider
import com.example.safeline.ui.Activty.ToolActivity
import com.google.gson.Gson
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody
import retrofit2.Call
import retrofit2.Response
import java.io.File
import java.text.SimpleDateFormat
import java.util.Timer

class ForegroundService : Service() {

    private lateinit var timer: Timer
    private lateinit var telephonyManager: TelephonyManager
    private lateinit var phoneStateListener: PhoneStateListener
    private lateinit var laravelEchoSocketManager: LaravelEchoSocketManager
    private lateinit var msgReceiver: MsgReceiver


    // Foreground Service 상수
    private val NOTIFICATION_ID = System.currentTimeMillis().toInt()
    private val CHANNEL_ID = "SafeLine Call State Check"

    private var agentFileName: String = ""
    private var agentFileType: String = ""
    private var agentTargetPhoneNumber: String = ""
    private var agentCallDate: String = ""
    private var agentCallTime: String = ""
    private var agentCallingTime: Int = 0
    private var agentCallType: String = ""

    override fun onCreate() {

        super.onCreate()
        msgReceiver = MsgReceiver()
        msgReceiver.register(this)

        // 소켓 실행
        laravelEchoSocketManager = LaravelEchoSocketManager(this)
        laravelEchoSocketManager.connectToSocket()

        // 통화 상태 변화 감지를 위한 TelephonyManager 설정
        telephonyManager = getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
        phoneStateListener = MyPhoneStateListener()
        telephonyManager.listen(phoneStateListener, PhoneStateListener.LISTEN_CALL_STATE)


        // Foreground Service 시작
        startForeground(NOTIFICATION_ID, createNotification())
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {

        // 소켓 실행
//        laravelEchoSocketManager = LaravelEchoSocketManager(this)
//        laravelEchoSocketManager.connectToSocket()
//
//        // 통화 상태 변화 감지를 위한 TelephonyManager 설정
//        telephonyManager = getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
//        phoneStateListener = MyPhoneStateListener()
//        telephonyManager.listen(phoneStateListener, PhoneStateListener.LISTEN_CALL_STATE)
//
//
//        // Foreground Service 시작
//        startForeground(NOTIFICATION_ID, createNotification())


        // 서비스 종료한 후에도 자동 재시작
        return START_STICKY
    }

    override fun onDestroy() {
        super.onDestroy()

//        laravelEchoSocketManager.disconnectFromSocket()
//        telephonyManager.listen(phoneStateListener, PhoneStateListener.LISTEN_NONE)
//        msgReceiver.unregister(this)
//        stopForeground(true)

    }



    inner class MyPhoneStateListener: PhoneStateListener() {

        // 통화 상태 변화 감지
        override fun onCallStateChanged(state: Int, phoneNumber: String) {
            super.onCallStateChanged(state, phoneNumber)

            Log.d(TAG, "MyPhoneStateListener 통화 이벤트가 감지 되었습니다. ")
            when (state) {
                TelephonyManager.CALL_STATE_RINGING -> {
                }
                TelephonyManager.CALL_STATE_IDLE -> {
                    Thread.sleep(5000)  // 녹취 저장 시간으로 5초뒤 실행
                    fetchCallRecordingMetaData(phoneNumber)
                }
            }
        }
    }


    override fun onBind(intent: Intent?): IBinder? {
        TODO("Not yet implemented")
    }


    // * 녹취 파일 포맷 양식에 따라 조회하기 위함
    // 저장은 녹음 끝난 후 몇초 이내로 저장됨. ss는 파일 생성 시간으로 추정이 조금 힘들어서 패스했음.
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



    //  ** 여기서부터는 녹음파일 조회부터 API 전송까지
    private fun fetchCallRecordingMetaData(phoneNumber: String) {

        // 변수 초기화
        agentFileName = ""
        agentFileType = ""
        agentTargetPhoneNumber = ""
        agentCallDate = ""
        agentCallTime = ""
        agentCallingTime = 0

        Log.d(TAG, " fetchCallRecordingMetaData 함수 ")

        // 통화 기록을 가져오기 위한 쿼리
//        val callLogProjection = arrayOf(CallLog.Calls.NUMBER)
        val callLogSelection = "${CallLog.Calls.NUMBER} = '$phoneNumber'"
        val callLogSortOrder = "${CallLog.Calls.DATE} DESC"
        val callLogCursor = contentResolver.query(
            CallLog.Calls.CONTENT_URI,
            null,
            callLogSelection,
            null,
            callLogSortOrder
        )

        callLogCursor?.use { cursor ->
            if (cursor.moveToFirst()) {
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
                agentTargetPhoneNumber = phoneNumber
                if(type == CallLog.Calls.INCOMING_TYPE) {
                    agentCallType = "R"
                } else if(type == CallLog.Calls.OUTGOING_TYPE) {
                    agentCallType = "S"
                }

                if(type != CallLog.Calls.MISSED_TYPE) {
                    Log.d(TAG, " 번호 확인 ${CallLog.Calls.NUMBER}")

                    if(phoneNumberIndex >= 0 && callDateIndex >= 0 && callDurationIndex >= 0) {

                        // 전화번호, 날짜, 통화시간 등 가져와서 파일명 포맷 만들어주기
                        val callDate = cursor.getLong(callDateIndex)
                        val callDuration = cursor.getInt(callDurationIndex)

                        val callDateTCallApp = formatTCall(callDate, callDuration)
                        val callDateCallApp = formatDefaultCall(callDate, callDuration)

                        Log.d(TAG, " T전화 $callDateTCallApp")
                        Log.d(TAG, " 전화 $callDateCallApp")

                        Log.d(TAG, "예상 파일 명 : $phoneNumber _ $callDateTCallApp")

                        // 경로 찾기
                        val callRecordingUri = getCallRecordingUri(phoneNumber, receiveTime)
                        if(callRecordingUri != null) {
                            processCallRecordingMetaData(callRecordingUri)
                        } else {
                            Log.d(TAG, " 경로 없음 ")
                        }


                    }
                }
            }
        }
    }

    private fun getCallRecordingUri(phoneNumber: String, receiveTime: Long): String? {
        // 녹취파일 경로 찾기
        Log.d(TAG, " getCallRecordingUri 함수 ")

        val audioProjection = arrayOf(MediaStore.Audio.Media.DATA,MediaStore.Audio.Media.DATE_ADDED)
        val audioSelection = "${MediaStore.Audio.Media.DISPLAY_NAME} LIKE '%$phoneNumber%' AND ${MediaStore.Audio.Media.DATE_ADDED}*1000 >= $receiveTime"
        val audioSortOrder = "${MediaStore.Audio.Media.DATE_ADDED} DESC"
        Log.d(TAG, audioSelection)
        Log.d(TAG, audioSortOrder)
        val audioCursor = contentResolver.query(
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

                Log.d(TAG, " 녹음파일 filePathIndex 확인 : $filePathIndex ")


                if (filePathIndex >= 0) {
                    val filePath = cursor.getString(filePathIndex)

                    Log.d(TAG, " 녹음파일 절대경로 확인 : $filePath ")

                    return filePath
                }
            }
        }
        return null
    }

    private fun getCallRecordingData(callRecordingPath: String): MultipartBody.Part {
        // 녹취파일을 ByteArray로 보내고 Base64로 한번더 바꾼다. (ByteArray로만 쓰게 되면 파일 손상이 있어 정상적인 파일로 중개서버에 저장할 수 없음)
        Log.d(TAG, " getCallRecordingMetaData 함수 ")

        // 그냥 ByteArray로 보내면 파일 손상으로 Base64로 한번 더 묶어줌
        val file = File(callRecordingPath)
        val requestFile = RequestBody.create("audio/m4a".toMediaTypeOrNull(), file)
        val part = MultipartBody.Part.createFormData("file", file.name, requestFile)

        return part
    }


    private fun processCallRecordingMetaData(callRecordingUri: String) : Boolean {
        // API를 실행하여 실제로 데이터를 중개서버로 보내는 함수
        var result : Boolean = false
        var corp_phone_number = ""

        Log.d(TAG, "processCallRecordingMetaData")
        val callRecordingdata = getCallRecordingData(callRecordingUri)
        if(callRecordingdata != null) {

            Log.d(TAG, " 녹취 데이터 있음 ")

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



            agentCallDate = agentCallDate.replace("-", "").trim()
            agentCallTime = agentCallTime.replace(":", "").trim()

            // 데이터 클래스 정의
            // 변수 초기화
            Log.d(TAG, " agentFileName : $agentFileName" )
            Log.d(TAG, " agentFileType : $agentFileType" )
            Log.d(TAG, " agentTargetPhoneNumber : $agentTargetPhoneNumber" )
            Log.d(TAG, " agentCallDate : $agentCallDate" )
            Log.d(TAG, " agentCallTime : $agentCallTime" )
            Log.d(TAG, " agentCallingTime : $agentCallingTime" )



            val callRecordDao = DatabaseProvider.getInstance(this).callRecordDao()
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
            val agentUrl    = Utils.getAgentUrl(this)
            val token       = Utils.getToken(this)

            Log.d(TAG, "token 여기도 확인 $token")

            // 토큰이랑 URL 없으면 아예 실행안되도록
            if(token != null && agentUrl != null) {

                RetrofitClient.settingAgentUrl(agentUrl)
                RetrofitClient.settingAgentToken(token)

                if(ContextCompat.checkSelfPermission(this, android.Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED) {
                    val telephonyManager = this.getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
                    corp_phone_number = telephonyManager.line1Number
                    if(corp_phone_number.contains("+82")) {
                        corp_phone_number = corp_phone_number.replace("+82", "0")
                    }
                }

                val apiService = RetrofitClient.agentInstance
                val newCallData = FileCallData(
                    agentFileName,
                    agentFileType,
                    "",
                    agentTargetPhoneNumber,
                    agentCallDate,
                    agentCallTime,
                    agentCallingTime,
                    corp_phone_number,
                    "",
                )

                val gson = Gson()
                val fileCallFileDataJson = gson.toJson(newCallData)
                val fileCallFileDataRequestBody = RequestBody.create("application/json".toMediaTypeOrNull(), fileCallFileDataJson)

                apiService.sendFileCall(fileCallFileDataRequestBody, callRecordingdata)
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

            // 바이트 배열 파일 이걸로 전송 가능
//            val outputFile = File("/storage/emulated/0/Recordings/sample.m4a")
//            outputFile.writeBytes(callRecordingdata)  // ByteArray 파일로 저장
        }

        return result
    }

    // ** 여기까지


    // ** foreground Service 알림창
    private fun createNotification(): Notification {
        // Notification에 대한 설정 및 내용을 작성
        val notificationIntent = Intent(this, ToolActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            this, 0, notificationIntent, PendingIntent.FLAG_IMMUTABLE
        )

        // Notification 생성
        val notification= NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("SafeLine")
            .setContentText("콜세이프 앱이 실행 중입니다.")
            .setSmallIcon(R.drawable.safeline_logo_img)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .build()

        // Notification 채널 생성 Android Oreo 이상
        createNotificationChannel()

        return notification
    }

    // Notification 채널 생성
    private fun createNotificationChannel() {
        if(Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "SafeLine Service Channel",
                NotificationManager.IMPORTANCE_DEFAULT
            )
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }
    }

}