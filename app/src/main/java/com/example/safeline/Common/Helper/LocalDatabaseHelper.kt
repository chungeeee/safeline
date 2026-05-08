package com.example.safeline.Common.Helper

import android.content.ContentResolver
import android.content.Context
import android.database.Cursor
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.CallLog
import android.provider.Telephony
import android.service.controls.ControlsProviderService.TAG
import android.util.Log
import com.example.safeline.data.model.CallItem
import com.example.safeline.data.model.MessageItem
import com.example.safeline.data.model.MessageType
import com.example.safeline.data.model.RecordingItem
import java.io.File
import java.text.SimpleDateFormat



// 로컬 데이터베이스 접근 - 여기서 로컬은 핸드폰 디바이스 내부에서 자체적으로 제공하는 Local Database를 의미한다.
class LocalDatabaseHelper (private val context: Context) {

    // 통화내역 조회
    fun getCallLog(): List<CallItem>{
        // ContentResolver를 사용하여 통화내역 조회
        val cursor: Cursor? = context.contentResolver.query(
            CallLog.Calls.CONTENT_URI,                  // 통화 내역 데이터 URI (TABLE?)
            null,                              // SELECT
            null,                               // WHERE
            null,                            // WHERE절 매개변수
            CallLog.Calls.DATE + " DESC"        // ORDER BY
        )

        // 조회 결과 저장
        val callList = mutableListOf<CallItem>()

        cursor?.use {
            // 열 인덱스
            val pkIndex = it.getColumnIndex(CallLog.Calls._ID)              // 로컬 DB PK
            val phIndex = it.getColumnIndex(CallLog.Calls.NUMBER)       // 번호
            val dateIndex = it.getColumnIndex(CallLog.Calls.DATE)           // 수신시간
            val durationIndex = it.getColumnIndex(CallLog.Calls.DURATION)   // 통화시간

            // Row 마다 데이터 뽑기
            while (it.moveToNext()) {
                val pk = it.getInt(pkIndex)
                val ph = it.getString(phIndex)
                val callDate = it.getLong(dateIndex)
                val callingTime = it.getInt(durationIndex)

                callList.add(
                    CallItem(
                        pk = pk,
                        ph = ph,
                        call_date = formatDate(callDate),
                        call_time = formatTime(callDate),
                        calling_time = formatDuration(callingTime),
                        send_yn = false //TEST
                    )
                )
            }
        }

        return callList
    }

    // 문자내역 조회
    fun getSMSList(): List<MessageItem> {

        // 가변 리스트로 SMS목록 저장
        val smsList = mutableListOf<MessageItem>()

        Log.d(TAG, "getSMSLIST")

        // ContentResolver를 통해 SMS 데이터에 접근
        val contentResolver: ContentResolver = context.contentResolver
        val uri: Uri = Uri.parse("content://sms/")
        val selection = "SUBSTR(${Telephony.Sms.ADDRESS}, 1, 1) NOT LIKE '#'"
        val sortOrder = "${Telephony.Sms.DATE} DESC"

        // SMS 데이터 조회 Cursor
        val cursor: Cursor? = contentResolver.query(
            uri,
            null,
            selection,
            null,
            sortOrder
        )

        cursor?.use{
            // Cursor를 순회하면서 SMS 데이터를 읽어와서 MessageItem 객체로 변환하여 리스트 추가
            while (it.moveToNext()) {

                // SMS
                val messageId: Int = it.getInt(it.getColumnIndexOrThrow("_id"))
                val ph: String = it.getString(it.getColumnIndexOrThrow("address"))
                val message: String = it.getString(it.getColumnIndexOrThrow("body"))
                val date: Long = it.getLong(it.getColumnIndexOrThrow("date"))
                val messageType: String = it.getString(it.getColumnIndexOrThrow("type"))

                // 메시지 타입을 기반으로 메시지가 수신된 것인지 발신된 것인지 구분
                val messageTypeEnum = if (messageType == Telephony.Sms.MESSAGE_TYPE_INBOX.toString()) {
                    MessageType.RECEIVED
                } else {
                    MessageType.SENT
                }

                val smsItem = MessageItem(
                    pk = messageId,
                    ph = ph,
                    message_date = formatDate(date),
                    message_time = formatTime(date),
                    message = message,
                    send_yn = false, //TEST
                    messageType = messageTypeEnum
                )

                smsList.add(smsItem)

            }

        }

        return smsList
    }

    // 로컬 DB는 아니지만 지정된 경로에 녹음 파일 정보를 가져오기
    fun getRecordingList(): List<RecordingItem> {

        // 가변 리스트로 녹음 정보 담기
        val recordingList = mutableListOf<RecordingItem>()
        val directoryPath = "/storage/emulated/0/Android/data/com.example.safeline/files/SafelineRecords/" // 지정 경로 고정 - 하드코딩
        val directory = File(directoryPath)

        // 디렉토리 존재 여부
        if(directory.exists() && directory.isDirectory){
            val files = directory.listFiles()?.sortedByDescending { it.lastModified() }
            files?.let {
                for (file in it) {
                    if(file.isFile) {
                        val recordingData = getRecordedFileData(file)
                        recordingList.add(recordingData)
                    }
                }
            }
        }
        return recordingList
    }

    // 녹음 파일 가공 후 보내주기
    private fun getRecordedFileData(file: File): RecordingItem {

        Log.d("Recoridng check", "getRecordedFileData")

        // 메타데이터 객체로 파일 절대경로
        val metadataRetriever = MediaMetadataRetriever()
        metadataRetriever.setDataSource(file.absolutePath)

        val duration = metadataRetriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
        val creationData = file.lastModified()


        val item = RecordingItem(
            file_name = file.name,
            record_date = formatDate(creationData),
            record_time = formatTime(creationData),
            recording_time = formatDuration(duration?.toInt() ?: 0),
            send_yn = false
        )
        return item
    }






    // 포맷 정의
    private fun formatDate(timestamp: Long): String {
        val dateFormat = SimpleDateFormat("yyyy-MM-dd")
        val date = dateFormat.format(timestamp).toString()
        return date
    }

    private fun formatTime(timestamp: Long): String {
        val timeFormat = SimpleDateFormat("HH:mm:ss")
        val time = timeFormat.format(timestamp).toString()
        return time
    }

    private fun formatDuration(milliSeconds: Int): String {
        val seconds = milliSeconds /1000
        val second = seconds%60
        val minute = seconds/60
        val hour = minute/60
        val time = "%02d".format(hour)+":"+"%02d".format(minute)+":"+"%02d".format(second)
        return time
    }



}