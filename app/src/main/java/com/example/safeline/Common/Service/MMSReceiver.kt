package com.example.safeline.Common.Service

import android.content.BroadcastReceiver
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import android.os.Handler
import android.os.Looper
import android.telephony.TelephonyManager
import android.util.Base64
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
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import retrofit2.Call
import retrofit2.Response
import java.io.BufferedReader
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.InputStreamReader
import java.security.MessageDigest
import java.util.LinkedList
import java.util.Queue
import java.util.UUID

private var checkId: String? = null

class MMSReceiver : BroadcastReceiver() {
    private val lock = Any()
    override fun onReceive(context: Context?, intent: Intent?) {
        if (intent?.type == "application/vnd.wap.mms-message") {
            val uri = intent.getStringExtra("addrUri")
            Thread.sleep(1000)
            handleMMS(context, uri.toString())
        }
    }

    private fun handleMMS(context: Context?, uri: String) {
        // MMS의 송신자 및 수신자 정보를 쿼리
        val addrProjection = arrayOf("address", "msg_id", "type")
        val addrCursor = context?.contentResolver?.query(Uri.parse(uri), addrProjection, null, null, null)

        addrCursor?.use { cursor ->
            if (cursor.moveToFirst()) {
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
                    if (checkId != messageId) {
                        // 수신자 또는 발신자 정보에 대한 처리
                        checkId = messageId
                        Log.d("MMSReceiver", "Message ID: $messageId, Address: $address")
                        queryMmsContent(context, messageId)
                    }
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
        }
        if (body != null || partUriList.isNotEmpty()) {
            sendMmsMessage(context, body, partUriList, messageId)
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
                            val statusCode = response.code()
                            val errorBody = response.errorBody()?.string()
                            Log.d(ContentValues.TAG, statusCode.toString())
                            Log.d(ContentValues.TAG, errorBody.toString())
                            Log.d(ContentValues.TAG, "API 호출 성공, 서버 오류")
                        }
                    }

                    override fun onFailure(call: Call<ResultDataFormat>, t: Throwable) {
                        Log.d(ContentValues.TAG, "API 호출 실패 ${t.stackTraceToString()}")
                    }
                })
        }

    }

    //    private suspend fun getMmsData(context: Context, mmsPartUris: MutableList<String>): MutableList<String> {
//        // 녹취파일을 ByteArray로 보내고 Base64로 한번더 바꾼다. (ByteArray로만 쓰게 되면 파일 손상이 있어 정상적인 파일로 중개서버에 저장할 수 없음)
//        Log.d("Uri to ByteArray", " mmsPartUri 함수 ")
//        var ByteArrayList: MutableList<String> = mutableListOf()
//        mmsPartUris.forEach{uri->
//            val partUri = Uri.parse(uri)
//            val byteArray = uriToByteArray(context, partUri)
//            val fileBytesEncode = Base64.encodeToString(byteArray, Base64.DEFAULT)
//            ByteArrayList.add(fileBytesEncode)
//        }
//        return ByteArrayList
//    }
//
//    private suspend fun uriToByteArray(context: Context, uri:Uri):ByteArray = withContext(Dispatchers.IO) {
//        var inputStream: InputStream? = context.contentResolver.openInputStream(uri)
//        val outputStream = ByteArrayOutputStream()
//        val buffer = ByteArray(1024)
//        var length: Int
//        try {
//            if(inputStream != null){
//                while (inputStream?.read(buffer).also { length = it!! } != -1) {
//                    outputStream.write(buffer,0,length)
//                }
//            }
//        } catch (e: IOException) {
//            e.printStackTrace()
//        } finally {
//            inputStream?.close()
//            outputStream.close()
//        }
//        return@withContext outputStream.toByteArray()
//    }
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
//            val file = uriToFile(context, Uri.parse(uri))
//            val filePart = fileToMultipartBodyPart(file, paramName)
//            parts.add(filePart)
//            Thread.sleep(1000)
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
            } else {
                convertNext(context, paramName)
            }
        }
        return parts
    }

}