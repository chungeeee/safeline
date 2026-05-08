package com.example.safeline.ui.Fragment

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.media.MediaPlayer
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.service.controls.ControlsProviderService
import android.util.Log
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.ImageButton
import android.widget.ProgressBar
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.core.content.FileProvider
import androidx.fragment.app.Fragment
import com.example.safeline.Common.API.Agent.Model.FileCallMemoData
import com.example.safeline.Common.API.Agent.Model.FileRecordMemoData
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

class RecordingDetailFragment : Fragment() {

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
    private var productCode = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        arguments?.let {
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {

        var view = inflater.inflate(R.layout.fragment_recording_detail, container, false)

        // 녹음된 오디오 파일 경로
        val recordingInfo = arguments?.getStringArray(RecordingDetailFragment.RecordingInfo)
        recordingInfo?.let{
            Log.d(ContentValues.TAG, "Loaded data - Detail : ${it.joinToString(", ")}")

            index = it.getOrElse(0) {""}
            dataIndex = it.getOrElse(6) {""}
            val recordingTime = it.getOrElse(3) {""}
            val formattedRecordingTime = "녹음시간 $recordingTime"

            view.findViewById<TextView>(R.id.recording_detail_file_name).text = it.getOrElse(1) {""}
            view.findViewById<TextView>(R.id.recording_detail_record_time).text = it.getOrElse(2) {""}
            view.findViewById<TextView>(R.id.recording_detail_recording_time).text = formattedRecordingTime
            view.findViewById<EditText>(R.id.recording_detail_memo).setText(it.getOrElse(5) {""})
            view.findViewById<EditText>(R.id.product_code).setText(it.getOrElse(7) {""})
        }

        // 녹음파일 재생,정지/일시정지
        startButton = view.findViewById<ImageButton>(R.id.recording_detail_start_btn)
        pauseButton = view.findViewById<ImageButton>(R.id.recording_detail_pause_btn)
        seekBar = view.findViewById(R.id.call_detail_recording_progress)

        startButton?.setOnClickListener { onStartButtonClick() }
        pauseButton?.setOnClickListener { onPauseButtonClick() }

        // 메모 저장
        val saveMemoButton: Button = view.findViewById(R.id.recording_detail_save_btn)
        saveMemoButton.setOnClickListener {
            val recordDao = DatabaseProvider.getInstance(requireContext()).recordDao()
            val editMemoText = view.findViewById<EditText>(R.id.recording_detail_memo).text.toString()
            val editProductCodeText = view.findViewById<EditText>(R.id.product_code).text.toString()
            Log.d("editText", "memo : $editMemoText, productCode : $editProductCodeText")
            CoroutineScope(Dispatchers.IO).launch {
                recordDao.updateMemoAndProductCode(editMemoText, editProductCodeText, index.toLong())
            }
            updateFileRecordMemo(editMemoText, editProductCodeText)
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
        shareButton = view.findViewById(R.id.recording_detail_share_btn)
        shareButton.setOnClickListener {
            val sharingIntent = Intent(Intent.ACTION_SEND)
            sharingIntent.type = "audio/m4a"
            val filename = arguments?.getStringArray(RecordingDetailFragment.RecordingInfo)!![1]
            val directory = requireContext().getExternalFilesDir("/SafelineRecords/")
            val filePath = File(directory, filename)
            val fileuri = FileProvider.getUriForFile(
                    requireContext(),
                    "${requireContext().packageName}.fileprovider",
                    filePath
            )
            val recording = "공유할 녹음파일 여기에 바인딩"
            sharingIntent.putExtra(Intent.EXTRA_STREAM, fileuri)
            sharingIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            val sharing = Intent.createChooser(sharingIntent, "녹음파일 공유하기")
            startActivity(sharing)
        }

        pauseButton?.setOnClickListener {
            onPauseButtonClick()
        }
    }

    private fun updateFileRecordMemo(memo: String, productCode: String) {
        val agentUrl    = Utils.getAgentUrl(requireContext())
        val token       = Utils.getToken(requireContext())

        Log.d(ControlsProviderService.TAG, "token 여기도 확인 $token")

        // 토큰이랑 URL 없으면 아예 실행안되도록
        if(token != null && agentUrl != null) {

            RetrofitClient.settingAgentUrl(agentUrl)
            RetrofitClient.settingAgentToken(token)

            val apiService = RetrofitClient.agentInstance
            val newRecordMemoData = FileRecordMemoData(
                memo,
                dataIndex,
                productCode,
            )

            apiService.updateFileRecordMemo(newRecordMemoData)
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
        val filename = arguments?.getStringArray(RecordingDetailFragment.RecordingInfo)!![1]
        val directory = requireContext().getExternalFilesDir("/SafelineRecords/")
        val filePath = File(directory, filename)
        val fileuri = Uri.fromFile(filePath)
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
                val playTime = view?.findViewById<TextView>(R.id.recording_detail_play_time)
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

        private const val RecordingInfo = "param1"

        @JvmStatic
        fun newInstance(param1:Array<String>): RecordingDetailFragment {
            val fragment = RecordingDetailFragment()
            val args = Bundle()
            args.putStringArray(RecordingInfo, param1)
            fragment.arguments = args
            return fragment
        }
    }
}