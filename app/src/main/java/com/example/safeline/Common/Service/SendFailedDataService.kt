package com.example.safeline.Common.Service

import android.app.Service
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.IBinder
import android.service.controls.ControlsProviderService
import android.telephony.TelephonyManager
import android.util.Base64
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.safeline.Common.API.Agent.Model.FileCallData
import com.example.safeline.Common.API.Agent.Model.FileMessageData
import com.example.safeline.Common.API.Agent.Model.FileMissedCallData
import com.example.safeline.Common.API.Agent.Model.FileRecordData
import com.example.safeline.Common.API.ResultDataFormat
import com.example.safeline.Common.API.RetrofitClient
import com.example.safeline.Common.Helper.Utils
import com.example.safeline.data.db.entity.CallRecordEntity
import com.example.safeline.data.db.entity.MessageEntity
import com.example.safeline.data.db.entity.RecordEntity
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
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.LinkedList
import java.util.Locale
import java.util.Queue
import java.util.Timer
import java.util.TimerTask
import java.util.UUID

class SendFailedDataService: Service() {

    private val context = this
    private var timer: Timer? = null

    override fun onCreate() {
        super.onCreate()
        timer = Timer()
        timer?.scheduleAtFixedRate(object : TimerTask() {
            override fun run() {
                val currentTime = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date(System.currentTimeMillis()))
                Log.d("current_time", currentTime)
                Log.d("send_job", "작업 시작")
                findFailedDataFromCallRecord()
                findFailedDataFromMessage()
                findFailedDataFromRecord()
            }
        },0, 10 * 60 * 1000L)
    }
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // 서비스 종료한 후에도 자동 재시작
        return START_STICKY
    }

    override fun onDestroy() {
        super.onDestroy()
    }

    private fun findFailedDataFromCallRecord() {
        var failedDataList: List<CallRecordEntity> = emptyList()
        val callRecordDao = DatabaseProvider.getInstance(context).callRecordDao()
        CoroutineScope(Dispatchers.IO).launch {
            failedDataList = callRecordDao.getFailedDataList()
            for(data in failedDataList) {
                Log.d("callRecordData", data.toString())
                if(data.recordFilePath != "") {
                    sendFailedDataFromCallRecord(data)
                } else {
                    sendFailedDataFromMissedCall(data)
                }
            }
        }
    }

    private fun sendFailedDataFromCallRecord(data: CallRecordEntity) {
        Log.d("sendFailedDataFromCallRecord", "전송 실패한 통화녹취파일 재전송")
        val file_data = getCallRecordingData(data.recordFilePath)
        if (file_data != null) {
            var corp_phone_number = ""
            val index = data.id
            val dateAndTime = data.callDateTime.split(" ")
            val call_date = dateAndTime[0].replace("-", "")
            val call_time = dateAndTime[1].replace(":", "")
            val target_phone_number = data.opponentPhoneNumber
            val splitFileName = data.recordFilePath.split("/")
            val file_name = splitFileName[(splitFileName.size - 1)]
            val file_type = file_name.split(".")[1]
            val calling_time = data.duration.replace(":", "").replace("0", "").toInt()
            val memo = data.memo


            val agentUrl = Utils.getAgentUrl(context)
            val token = Utils.getToken(context)

            Log.d(ControlsProviderService.TAG, "token 확인 $token")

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
                val newCallData = FileCallData(
                    file_name,
                    file_type,
                    "",
                    target_phone_number,
                    call_date,
                    call_time,
                    calling_time,
                    corp_phone_number,
                    memo
                )

                val gson = Gson()
                val fileCallFileDataJson = gson.toJson(newCallData)
                val fileCallFileDataRequestBody = RequestBody.create("application/json".toMediaTypeOrNull(), fileCallFileDataJson)

                val callRecordDao = DatabaseProvider.getInstance(context).callRecordDao()
                apiService.sendFileCall(fileCallFileDataRequestBody, file_data)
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
                                        callRecordDao.updateSuccess("Y", responseData.dataIndex, index)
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
        }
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

    private fun sendFailedDataFromMissedCall(data: CallRecordEntity) {
        Log.d("sendFailedDataFromMissedCall", "전송 실패한 부재중 파일 재전송")
        var corp_phone_number = ""
        val index = data.id
        val dateAndTime = data.callDateTime.split(" ")
        val call_date = dateAndTime[0].replace("-", "")
        val call_time = dateAndTime[1].replace(":", "")
        val target_phone_number = data.opponentPhoneNumber
        val memo = data.memo


        val agentUrl = Utils.getAgentUrl(context)
        val token = Utils.getToken(context)

        Log.d(ControlsProviderService.TAG, "token 확인 $token")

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
            val newCallData = FileMissedCallData(
                target_phone_number,
                call_date,
                call_time,
                corp_phone_number,
                memo
            )

            val callRecordDao = DatabaseProvider.getInstance(context).callRecordDao()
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
                                    callRecordDao.updateSuccess("Y", responseData.dataIndex, index)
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
    }

    private val requestQueue: Queue<MessageEntity> = LinkedList()
    private var isUploading = false

    private fun findFailedDataFromMessage() {
        var failedDataList: List<MessageEntity> = emptyList()
        val messageDao = DatabaseProvider.getInstance(context).messageDao()
        CoroutineScope(Dispatchers.IO).launch {
            failedDataList = messageDao.getFailedDataList()
            for(data in failedDataList) {
                Log.d("messageData", data.toString())
//                sendFailedDataFromMessage(data)
//                Thread.sleep(1000)
                requestQueue.add(data)
            }
            processNext()
        }
    }

    private fun processNext() {
        while(requestQueue.isNotEmpty()) {
            if(!isUploading) {
                val data = requestQueue.poll()
                if(data != null) {
                    isUploading = true
                    sendFailedDataFromMessage(data)
                }
                isUploading = false
                Thread.sleep(1000)
            } else {
                processNext()
            }
        }
    }

    private fun sendFailedDataFromMessage(data: MessageEntity) {
        Log.d("sendFailedDataFromMessage", "전송 실패한 메시지 재전송")
        var corp_phone_number = ""

        val index = data.id
        val message = data.text
        val partUri = data.attachments.toList()
        val dateAndTime = data.messageDatetime.split(" ")
        val message_date = dateAndTime[0].replace("-", "")
        val message_time = dateAndTime[1].replace(":", "")
        val target_phone_number = data.opponentPhoneNumber
        val type = data.type
        val memo = data.memo

        val agentUrl = Utils.getAgentUrl(context)
        val token = Utils.getToken(context)

        Log.d(ControlsProviderService.TAG, "token 확인 $token")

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
            val newMessageData = FileMessageData(
                message.toString(),
                message_date,
                message_time,
                target_phone_number,
                memo,
                type,
                corp_phone_number
            )

            var filedata:List<MultipartBody.Part>?
            val messageDao = DatabaseProvider.getInstance(context).messageDao()
            val gson = Gson()
            val metaDataJson = gson.toJson(newMessageData.copy())
            val metadataBody = RequestBody.create("application/json".toMediaTypeOrNull(), metaDataJson)
            if(type == "MMS") {
                filedata = filesToMultipartBodyParts(context, partUri,"file_data[]")
                Log.d("멀티파트", filedata.toString())
            }
            else {
                filedata = null
            }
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
                                        messageDao.updateSuccess("Y", responseData.dataIndex, index)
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

    fun uriToFile(context: Context, uri: Uri): File {
        var uuId = UUID.randomUUID()
        val inputStream = context.contentResolver.openInputStream(uri)
        val outputFile = File(context.cacheDir, "temp_file_$uuId")
        val outputStream = FileOutputStream(outputFile)

        inputStream.use { input ->
            FileOutputStream(outputFile).use { output ->
                input?.copyTo(output)
//                val buffer = ByteArray(1024)
//                var length: Int
//                while (input?.read(buffer).also { length = it!! } != -1) {
//                    output.write(buffer, 0, length)
//                }
            }
        }
        return outputFile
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
    fun fileToRequestBody(file: File): RequestBody {
//        return RequestBody.create("image/jpeg".toMediaTypeOrNull(), file)
//        return file.asRequestBody("multipart/form-data".toMediaTypeOrNull())
        return file.asRequestBody("image/jpeg".toMediaTypeOrNull())
    }

    // 파일을 MultipartBody.Part로 변환
    fun fileToMultipartBodyPart(file: File, paramName: String): MultipartBody.Part {
        val requestBody = fileToRequestBody(file)
        return MultipartBody.Part.createFormData(paramName, file.name, requestBody)
    }

    private val convertQueue: Queue<String> = LinkedList()
    private var isConverting = false

    // 여러 개의 파일 URI를 받아서 MultipartBody.Part 리스트로 변환
    fun filesToMultipartBodyParts(context: Context, fileUris: List<String>, paramName: String): List<MultipartBody.Part> {
        var parts = mutableListOf<MultipartBody.Part>()
        for (uri in fileUris) {
//            val file = uriToFile(context, Uri.parse(uri))
//            val filePart = fileToMultipartBodyPart(file, paramName)
//            parts.add(filePart)
//            Thread.sleep(1000)
            convertQueue.add(uri)
        }
        parts = convertNext(paramName).toMutableList()
        return parts
    }

    private fun convertNext(paramName: String): List<MultipartBody.Part> {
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
            } else {
                convertNext(paramName)
            }
        }
        return parts
    }

    private fun findFailedDataFromRecord() {
        var failedDataList: List<RecordEntity> = emptyList()
        val recordDao = DatabaseProvider.getInstance(context).recordDao()
        CoroutineScope(Dispatchers.IO).launch {
            failedDataList = recordDao.getFailedDataList()
            for(data in failedDataList) {
                Log.d("recordData", data.toString())
                sendFailedDataFromRecord(data)

            }
        }
    }

    private fun sendFailedDataFromRecord(data: RecordEntity) {
        Log.d("sendFailedDataFromRecord", "전송 실패한 녹음 파일 재전송")
        var corp_phone_number = ""

        val index = data.id
        val dateAndTime = data.recordDate.split(" ")
        val record_date = dateAndTime[0].replace("-", "")
        val record_time = dateAndTime[1].replace(":", "")
        val splitFileName = data.recordFilePath.split("/")
        val file_name = splitFileName[(splitFileName.size - 1)]
        val file_path = data.recordFilePath
        val memo = data.memo
        val product_code = data.productCode

        val agentUrl    = Utils.getAgentUrl(context)
        val token       = Utils.getToken(context)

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

            val recordDao = DatabaseProvider.getInstance(context).recordDao()
            val apiService = RetrofitClient.agentInstance
            val fileBytes = FileInputStream(file_path).readBytes()
            val fileBytesEncode = Base64.encodeToString(fileBytes, Base64.DEFAULT)
            val fileRecordData = FileRecordData(
                file_name,
                "m4a",
                "",
                record_date,
                record_time,
                corp_phone_number,
                memo,
                product_code
            )

            val gson = Gson()
            val fileRecordDataJson = gson.toJson(fileRecordData)
            val fileRecordDataRequestBody = RequestBody.create("application/json".toMediaTypeOrNull(), fileRecordDataJson)

            val file = File(file_path)
            val requestFile = RequestBody.create("audio/m4a".toMediaTypeOrNull(), file)
            val part = MultipartBody.Part.createFormData("file", file.name, requestFile)

            Log.d("API요청","요청됐나요?")
            apiService.sendFileRecord(fileRecordDataRequestBody, part)
                .enqueue(object : retrofit2.Callback<ResultDataFormat> {
                    override fun onResponse(
                        call: Call<ResultDataFormat>,
                        response: Response<ResultDataFormat>
                    ) {
                        if (response.isSuccessful) {
                            Log.d(ContentValues.TAG, "API 호출 성공, 서버 성공")
                            val responseData: ResultDataFormat? = response.body()
                            Log.d("responseData", responseData.toString())
                            CoroutineScope(Dispatchers.IO).launch {
                                if (responseData != null) {
                                    recordDao.updateSuccess("Y", responseData.dataIndex, index)
                                }
                            }
                            if (responseData != null) {
                                Utils.printToast(context, " [${responseData.resultCode}] ${responseData.resultMsg} ")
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

    override fun onBind(intent: Intent?): IBinder? {
        TODO("Not yet implemented")
    }

}