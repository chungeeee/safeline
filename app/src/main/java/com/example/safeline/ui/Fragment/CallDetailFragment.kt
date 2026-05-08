package com.example.safeline.ui.Fragment

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaPlayer
import android.os.Bundle
import android.os.Handler
import android.service.controls.ControlsProviderService
import android.telephony.TelephonyManager
import android.util.Log
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.fragment.app.Fragment
import com.example.safeline.Common.API.Agent.Model.FileCallData
import com.example.safeline.Common.API.Agent.Model.FileCallMemoData
import com.example.safeline.Common.API.ResultDataFormat
import com.example.safeline.Common.API.RetrofitClient
import com.example.safeline.Common.Helper.Utils
import com.example.safeline.R
import com.example.safeline.data.utils.DatabaseProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.launch
import retrofit2.Call
import retrofit2.Response
import java.io.File

class CallDetailFragment : Fragment() {

    private var mediaPlayer: MediaPlayer? = null
    private var startButton: ImageButton? = null
    private var pauseButton: ImageButton? = null
    private var seekBar: ProgressBar? = null
    private lateinit var shareButton: ImageButton   // 공유하기 버튼
    private lateinit var playTime: TextView         // 재생시간
    private var playing = false                     // 녹음파일재생
    private var pausedTime: Int = 0                 // 일시정지된 시점
    private val handler = Handler()
    private var index = ""
    private var dataIndex = ""
    private var type = ""


    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        arguments?.let {
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {

        var view = inflater.inflate(R.layout.fragment_call_detail, container, false)

        // 녹음된 오디오 파일 경로 //저장명_전화번호_YYY                                                                                     YMMDDHHmmss
        val callInfo = arguments?.getStringArray(CallInfo)

        callInfo?.let {

            index = it.getOrElse(0) {""}
            dataIndex = it.getOrElse(6) {""}
            type = it.getOrElse(7) {""}
            val phoneNumber = it.getOrElse(1) {""}
            val formattedPhoneNumber = if (phoneNumber.length == 11) {
                // 11자리인 경우: XXX-XXXX-XXXX
                String.format("%s-%s-%s", phoneNumber.substring(0, 3), phoneNumber.substring(3, 7), phoneNumber.substring(7))
            } else if (phoneNumber.length == 8) {
                // 8자리인 경우: XXXX-XXXX
                String.format("%s-%s", phoneNumber.substring(0, 4), phoneNumber.substring(4, 8))
            } else {
                // 다른 경우에는 그대로 출력
                phoneNumber
            }
            val callingTime = it.getOrElse(3) {""}
            val formattedCallingTime = "통화시간 $callingTime"

            val linearLayout = view.findViewById<LinearLayout>(R.id.test)
            if(callingTime == "00:00:00") {
                linearLayout.visibility = View.GONE
            }

            view.findViewById<TextView>(R.id.call_detail_ph).text = formattedPhoneNumber
            view.findViewById<TextView>(R.id.call_detail_call_time).text = it.getOrElse(2) {""}
            view.findViewById<TextView>(R.id.call_detail_calling_time).text = formattedCallingTime
            view.findViewById<EditText>(R.id.call_detail_memo).setText(it.getOrElse(5) {""})

            val call_logo = view.findViewById<ImageView>(R.id.call_type_logo)

            if(type == "M") {
                call_logo.setColorFilter(ContextCompat.getColor(requireContext(), R.color.missed_call))
            } else {
                call_logo.setColorFilter(ContextCompat.getColor(requireContext(), R.color.call_color))
            }
        }

        // 녹음파일 재생,정지/일시정지
        startButton = view.findViewById<ImageButton>(R.id.call_detail_start_btn)
        pauseButton = view.findViewById<ImageButton>(R.id.call_detail_pause_btn)
        seekBar = view.findViewById(R.id.call_detail_recording_progress)
        startButton?.setOnClickListener { onStartButtonClick() }
        pauseButton?.setOnClickListener { onPauseButtonClick() }

        // 메모 저장
        val saveMemoButton: Button = view.findViewById(R.id.call_detail_save_btn)
        saveMemoButton.setOnClickListener {
            val callRecordDao = DatabaseProvider.getInstance(requireContext()).callRecordDao()
            val editText = view.findViewById<EditText>(R.id.call_detail_memo).text.toString()
            Log.d("editText", editText)
            CoroutineScope(Dispatchers.IO).launch {
                callRecordDao.updateMemo(editText, index.toLong())
            }
            updateFileCallMemo(editText)
            AlertDialog.Builder(requireContext())
                .setMessage("메모가 저장되었습니다.")
                .setPositiveButton("확인") { dialog, _ ->
                    dialog.dismiss()
                }
                .show()
        }

        // EditText 이외의 부분 클릭 시 키보드 내리기
        view.setOnTouchListener { _, event ->
            if (event.action == MotionEvent.ACTION_DOWN) {
                val imm: InputMethodManager = requireContext().getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
                imm.hideSoftInputFromWindow(view.windowToken, 0)
                return@setOnTouchListener true
            }
            return@setOnTouchListener false
        }

        return view
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?){
        super.onViewCreated(view, savedInstanceState)

        // 오디오 공유하기
        shareButton = view.findViewById(R.id.call_detail_share_btn)
        shareButton.setOnClickListener {
            val sharingIntent = Intent(Intent.ACTION_SEND)
            sharingIntent.type = "audio/m4a"
            val call = arguments?.getStringArray(CallInfo)?.get(4)

            val filePath = File(call)
            val fileuri = FileProvider.getUriForFile(
                    requireContext(),
                    "${requireContext().packageName}.fileprovider",
                    filePath
            )
            Log.d("test",fileuri.toString())
            sharingIntent.putExtra(Intent.EXTRA_STREAM, fileuri)
            sharingIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            val sharing = Intent.createChooser(sharingIntent, "음성파일 공유하기")
            startActivity(sharing)
        }

        pauseButton?.setOnClickListener {
            onPauseButtonClick()
        }
    }

    private fun updateFileCallMemo(memo: String) {
        val agentUrl    = Utils.getAgentUrl(requireContext())
        val token       = Utils.getToken(requireContext())

        Log.d(ControlsProviderService.TAG, "token 여기도 확인 $token")

        // 토큰이랑 URL 없으면 아예 실행안되도록
        if(token != null && agentUrl != null) {

            RetrofitClient.settingAgentUrl(agentUrl)
            RetrofitClient.settingAgentToken(token)

            val apiService = RetrofitClient.agentInstance
            val newCallMemoData = FileCallMemoData(
                memo,
                dataIndex,
                type
            )

            apiService.updateFileCallMemo(newCallMemoData)
                .enqueue(object : retrofit2.Callback<ResultDataFormat> {
                    override fun onResponse(
                        call: Call<ResultDataFormat>,
                        response: Response<ResultDataFormat>
                    ) {
                        if (response.isSuccessful) {
                            Log.d(ContentValues.TAG, "API 호출 성공, 서버 성공")
                            val responseData = response.body()
                            Log.d("responseData", responseData.toString())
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

//    override fun onTouchEvent(event: MotionEvent){
//        val imm: InputMethodManager = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
//        imm.hideSoftInputFromWindow(currentFocus?.windowToken, 0)
//        return true
//    }

    // 재생버튼 다시 클릭 시 정지(초기화)
    private fun onStartButtonClick(){

       startButton?.let {playButton ->
            if (playing) {
                mediaPlayer?.reset()
                playButton.setImageResource(R.drawable.start_icon)
                pausedTime = mediaPlayer?.currentPosition ?: 0
            } else {
                initMediaPlayer()
                mediaPlayer?.seekTo(pausedTime)
                mediaPlayer?.start()
                playButton.setImageResource(R.drawable.stop_icon)

            }

            playing = !playing

            mediaPlayer?.setOnCompletionListener {
                playing = false
                playButton.setImageResource(R.drawable.start_icon)
            }
        }
    }

    // 일시정지 버튼
    private fun onPauseButtonClick(){
        mediaPlayer?.stop()
        startButton?.setImageResource(R.drawable.start_icon)
        playing = false
        pausedTime = seekBar?.progress ?: 0

    }

    // 미디어 플레이어
    private fun initMediaPlayer(){
        val call = arguments?.getStringArray(CallInfo)?.get(4)

        val filePath = File(call)
        val fileuri = FileProvider.getUriForFile(
                requireContext(),
                "${requireContext().packageName}.fileprovider",
                filePath
        )
        mediaPlayer = MediaPlayer.create(requireContext(),fileuri)    // 녹음파일 넣는 곳
        seekBar?.max = mediaPlayer?.duration ?: 0

        handler.post(updateSeekBar)
    }

    // seekBar ProgressBar 업데이트
    private val updateSeekBar: Runnable = object : Runnable {
        override fun run() {
            mediaPlayer?.let {
                val currentPosition = it.currentPosition
                seekBar?.progress = it.currentPosition

                // 재생시간 표시
                val playTime = view?.findViewById<TextView>(R.id.call_detail_play_time)
                playTime?.text = "재생시간 ${ formatTime(currentPosition) }"

                if (currentPosition >= it.duration){
                    playing = false
                    startButton?.setImageResource(R.drawable.start_icon)
                    pausedTime = 0
                }
            }
            handler.postDelayed(this, 100)
        }
    }

    // 재생시간 변환 함수
    private fun formatTime(milliseconds: Int): String{
        val totalSeconds = milliseconds/1000
        val seconds = totalSeconds % 60
        val minutes = (totalSeconds / 60) % 60
        val hours = totalSeconds / 3600

        return if (hours > 0){
            String.format("%02d:%02d:%02d", hours, minutes, seconds)
        }
        else{
            String.format("%02d:%02d", minutes, seconds)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        mediaPlayer?.reset()
        handler.removeCallbacks(updateSeekBar)
        mediaPlayer?.release()
    }


    companion object {

        private const val CallInfo = "param1"

        @JvmStatic
        fun newInstance(param1:Array<String>): CallDetailFragment {
            val fragment = CallDetailFragment()
            val args = Bundle()
            args.putStringArray(CallInfo, param1)
            fragment.arguments = args
            return fragment
        }
    }
}