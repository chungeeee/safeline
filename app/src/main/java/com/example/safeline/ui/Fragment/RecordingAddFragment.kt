package com.example.safeline.ui.Fragment

import android.Manifest
import android.content.ContentValues
import android.content.ContentValues.TAG
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaMetadataRetriever
import android.media.MediaRecorder
import android.os.Bundle
import android.service.controls.ControlsProviderService
import android.telephony.TelephonyManager
import android.util.Base64
import android.util.Log
import androidx.fragment.app.Fragment
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import com.example.safeline.Common.API.Agent.Model.FileRecordData
import com.example.safeline.Common.API.ResultDataFormat
import com.example.safeline.Common.API.RetrofitClient
import com.example.safeline.Common.Helper.Utils
import com.example.safeline.R
import com.example.safeline.data.db.entity.RecordEntity
import com.example.safeline.data.utils.DatabaseProvider
import com.google.gson.Gson
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.launch
import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody
import retrofit2.Call
import retrofit2.Response
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.lang.IllegalStateException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class RecordingAddFragment : Fragment() {
    private var buttonClicked = false
    private var mediaRecorder: MediaRecorder?= null
    private var fileName: String? = null
    private var filePath: String? = null
    private var createDate: String? = null
    private var createTime: String? = null
    private var state: Boolean = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        arguments?.let {
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        // Inflate the layout for this fragment
        var view =  inflater.inflate(R.layout.fragment_recording_add, container, false)
        val recordingAddBtn: ImageButton = view.findViewById(R.id.recording_add_btn)
        val recordingText: TextView = view.findViewById(R.id.recording_text)
        val originalBackground = recordingAddBtn.background
        val originalText = recordingText.text

        recordingAddBtn.setOnClickListener {
            if (!buttonClicked){
                // 녹음 시작
                startRecording()

                recordingAddBtn.background = ContextCompat.getDrawable(
                    requireContext(), R.drawable.circle_button_add_recording)
                recordingText.text = "버튼을 한 번 더 누르시면 녹음이 종료됩니다."
            }
            else{
                // 녹음 종료
                stopRecording()

                recordingAddBtn.background = originalBackground
                recordingText.text = originalText
                showRecordingAddDialog()

            }
            buttonClicked = !buttonClicked
        }
        return view
    }

    private fun startRecording(){
        Log.d(TAG, "녹음 시작")
        // 권한 확인
        if (checkPermission()){
            // 녹음 시작
            Log.d(TAG, "권한 통과")

            mediaRecorder = MediaRecorder()

            mediaRecorder?.setAudioSource(MediaRecorder.AudioSource.MIC)
            mediaRecorder?.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            mediaRecorder?.setAudioEncoder(MediaRecorder.AudioEncoder.AMR_NB)

            // 파일 경로 및 이름 설정
            val directory = requireContext().getExternalFilesDir("/SafelineRecords/")               // 녹음파일 디렉토리
            createDate = SimpleDateFormat("yyyyMMdd", Locale.getDefault()).format(Date())
            createTime = SimpleDateFormat("HHmmss", Locale.getDefault()).format(Date())
            val timestamp = createDate + "_"+ createTime
            fileName = "SafeLine_$timestamp.m4a"                                                            // 파일명
            filePath = File(directory, fileName).absolutePath                                           // 파일 절대경로

            Log.d(TAG, "디렉토리 : ${directory}")
            Log.d(TAG, "파일 이름 : ${fileName}")
            Log.d(TAG, "파일 경로 : ${filePath}")

            mediaRecorder?.setOutputFile(filePath)

            try {
                mediaRecorder?.prepare()
                mediaRecorder?.start()
                state = true
            }catch (e: IOException){
                e.printStackTrace()
                Log.e(TAG, "레코딩 오류 : ${e.message}")
            }


        }
        else{
            Log.d(TAG, "권한 없음")
            // 권한 없을 시 요청
            requestPermission()
        }

    }

    private fun stopRecording(){
        Log.d(TAG, "녹음 종료")
        mediaRecorder?.let {
            try {
                it.reset()
                sendFileRecordData()
                it.stop()
                state = false
            }
            catch (e: IllegalStateException){
                Log.e(TAG, "stopRecording : IllegalStateException - ${e.message}")
            }
            it.release()
        }
        mediaRecorder = null
    }

    // 권한 체크
    private fun checkPermission(): Boolean {
        val recordingPermission = ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.RECORD_AUDIO)
        return recordingPermission == PackageManager.PERMISSION_GRANTED
    }

    // 권한 요청
    private fun requestPermission() {

        Log.d(TAG, "권한 요청")
        val REQUSET_RECORD_AUDIO_PERMISSION = 200

        // ActivityCompat.requestPermissions 사용해서 권한 요청
        requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), REQUSET_RECORD_AUDIO_PERMISSION)

    }

    // 권한 요청 결과
    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        if (requestCode == REQUSET_RECORD_AUDIO_PERMISSION && grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED)
        {
            Log.d(TAG, "RECORD_AUDIO 권한 허용됨.")
            startRecording()
        }
        else
        {
            Log.d(TAG, "RECORD_AUDIO 권한 거부됨.")
            stopRecording()
        }
    }


    private fun showRecordingAddDialog() {

        val dialogView = layoutInflater.inflate(R.layout.dialog_recording_success, null)
        val filename: TextView = dialogView.findViewById(R.id.file_name)
        val message: TextView = dialogView.findViewById(R.id.message)

        val alertDialog = AlertDialog.Builder(requireContext())
            .setView(dialogView)
            .setPositiveButton("확인") { dialog, _ ->
                dialog.dismiss()
            }
            .create()


        filename.text = fileName
        message.text = "녹음이 저장되었습니다."

        alertDialog.show()
    }

    private fun sendFileRecordData(){
        Log.d(ControlsProviderService.TAG, "sendRecordLog")
        var corp_phone_number = ""

        val date: Date = SimpleDateFormat("yyyyMMdd", Locale.getDefault()).parse(createDate.toString())!!
        val newCreateDate = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(date)

        val time: Date = SimpleDateFormat("HHmmss", Locale.getDefault()).parse(createTime.toString())!!
        val newCreateTime = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(time)

        val metadataRetriever = MediaMetadataRetriever()
        metadataRetriever.setDataSource(filePath)

        val duration = metadataRetriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)

        Log.d("recordingTime", formatDuration(duration?.toInt() ?: 0))
        Log.d("recordDate", "$newCreateDate $newCreateTime")
        Log.d("fileName", fileName.toString())
        Log.d("recordFilePath", filePath.toString())

        val recordEntity = RecordEntity (
            recordingTime = formatDuration(duration?.toInt() ?: 0),
            recordDate = "$newCreateDate $newCreateTime",
            fileName = fileName.toString() ,
            recordFilePath = filePath.toString(),
            isSuccess = "N",
            saveStatus = "N",
            memo = "",
            dataIndex = "",
            productCode = "",
        )

        val recordDao = DatabaseProvider.getInstance(requireContext()).recordDao()
        var local_result = -1L
        CoroutineScope(Dispatchers.IO).launch {
            local_result = recordDao.insertRecord(recordEntity)
            if(local_result != -1L){
                recordDao.insertSuccess("Y", local_result)
                Log.d("CallReceiver", "인서트 성공 : $local_result" )
            }else{
                Log.e("CallReceiver", "인서트실패")
            }
        }


        val agentUrl    = Utils.getAgentUrl(requireContext())
        val token       = Utils.getToken(requireContext())

        // 토큰이랑 URL 없으면 아예 실행안되도록
        if(token != null && agentUrl != null) {

            RetrofitClient.settingAgentUrl(agentUrl)
            RetrofitClient.settingAgentToken(token)

            if(ContextCompat.checkSelfPermission(requireContext(), android.Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED) {
                val telephonyManager = requireContext().getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
                corp_phone_number = telephonyManager.line1Number.toString()
                if(corp_phone_number.contains("+82")) {
                    corp_phone_number = corp_phone_number.replace("+82", "0")
                }
            }

            val apiService = RetrofitClient.agentInstance
            val fileRecordData = FileRecordData(
                fileName.toString(),
                "m4a",
                "",
                createDate.toString(),
                createTime.toString(),
                corp_phone_number,
                "",
                ""
            )
            val gson = Gson()
            val fileRecordDataJson = gson.toJson(fileRecordData)
            val fileRecordDataRequestBody = RequestBody.create("application/json".toMediaTypeOrNull(), fileRecordDataJson)

            val file = File(filePath)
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
                                        recordDao.updateSuccess("Y", responseData.dataIndex, local_result)
                                    }
                                }
                                if (responseData != null) {
//                                    if(responseData.resultCode != "S0000")
//                                    {
                                        Utils.printToast(requireContext(), " [${responseData.resultCode}] ${responseData.resultMsg} ")
//                                    }
                                } else {
                                    Log.d(ContentValues.TAG,  "응답 데이터 포맷 에러 DF0001")
                                    Utils.printToast(requireContext(), " 응답 데이터 포맷 에러 DF0001 ")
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

    private fun formatDuration(milliSeconds: Int): String {
        val seconds = milliSeconds /1000
        val second = seconds%60
        val minute = seconds/60
        val hour = minute/60
        val time = "%02d".format(hour)+":"+"%02d".format(minute)+":"+"%02d".format(second)
        return time
    }

    companion object {
        private const val REQUSET_RECORD_AUDIO_PERMISSION = 200
        @JvmStatic
        fun newInstance(param1: String, param2: String) =
            RecordingAddFragment().apply {
                arguments = Bundle().apply {
                }
            }
    }
}