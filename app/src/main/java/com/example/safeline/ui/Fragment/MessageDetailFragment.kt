package com.example.safeline.ui.Fragment

import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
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
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentTransaction
import com.example.safeline.Common.API.Agent.Model.FileCallMemoData
import com.example.safeline.Common.API.Agent.Model.FileMessageMemoData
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
import java.io.FileOutputStream

class MessageDetailFragment : Fragment() {

    private lateinit var shareButton: ImageButton
    private var index = ""
    private var dataIndex = ""
    private var imageUri = ""
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        arguments?.let {
        }


    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {

        var view = inflater.inflate(R.layout.fragment_message_detail, container, false)

        val smsList = arguments?.getStringArray(SmsList)


        smsList?.let{

            Log.d(ContentValues.TAG, "Loaded data - Detail : ${it.joinToString(", ")}")

            index = it.getOrElse(0) {""}
            dataIndex = it.getOrElse(6) {""}
            val phoneNumber = it.getOrElse(1) {""}
            val type = it.getOrElse(7) {""}
            imageUri = it.getOrElse(8) {""}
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

            val linearLayout = view.findViewById<Button>(R.id.image_btn)

            if(type == "SMS" || imageUri == "[]") {
                linearLayout.visibility = View.GONE
            }

            view.findViewById<TextView>(R.id.message_detail_ph).text = formattedPhoneNumber
            view.findViewById<TextView>(R.id.message_detail_message_time).text = it.getOrElse(2) {""}
            view.findViewById<TextView>(R.id.message_detail_message).text = it.getOrElse(3) {""}
            view.findViewById<EditText>(R.id.message_detail_memo).setText(it.getOrElse(5) {""})

            val messageType = view.findViewById<TextView>(R.id.message_detail_message_type)
            if(type == "SMS") {
                messageType.text = "SMS"
            } else {
                messageType.text = "MMS"
            }

            val isSendSuccess = it.getOrElse(4) { "" }
            val isSendSuccessTextView = view.findViewById<TextView>(R.id.message_send_is_success)

            val isSendSuccessText = when (isSendSuccess) {
                "Y" -> {
                    isSendSuccessTextView.setTextColor(ContextCompat.getColor(requireContext(), R.color.message_received))
                    "성공"
                }
                "N" -> {
                    isSendSuccessTextView.setTextColor(ContextCompat.getColor(requireContext(), R.color.message_sent))
                    "실패"
                }
                else -> isSendSuccess
            }
            isSendSuccessTextView.text = isSendSuccessText
        }

        // EditText 수정

        // 메모 저장
        val saveMemoButton: Button = view.findViewById(R.id.message_detail_save_btn)
        saveMemoButton.setOnClickListener {
            val messageDao = DatabaseProvider.getInstance(requireContext()).messageDao()
            val editText = view.findViewById<EditText>(R.id.message_detail_memo).text.toString()
            Log.d("editText", editText)
            CoroutineScope(Dispatchers.IO).launch {
                messageDao.updateMemo(editText, index.toLong())
            }
            updateFileMessageMemo(editText)
            AlertDialog.Builder(requireContext())
                .setMessage("메모가 저장되었습니다.")
                .setPositiveButton("확인") { dialog, _ ->
                    dialog.dismiss()
                }
                .show()
        }

        val viewImageButton = view.findViewById<Button>(R.id.image_btn)
        viewImageButton.setOnClickListener {
            val imageUris = imageUri.trim('[', ']').replace(" ", "").split(",")
            val imageFragment = ImageFragment.newInstance(imageUris)
            val transaction: FragmentTransaction = parentFragmentManager.beginTransaction()
            transaction.replace(R.id.fragment_container, imageFragment)
            transaction.addToBackStack(null)
            transaction.commit()
        }

        // EditText 이외의 부분 클릭 시 키보드 내리기
        val scrollView = view.findViewById<ScrollView>(R.id.scrollView)
        scrollView.setOnTouchListener { _, event ->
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
        val imageUris: MutableList<Uri> = mutableListOf()
        var sharingIntent: Intent
        // 메시지 공유하기
        shareButton = view.findViewById(R.id.message_detail_share_btn)
        shareButton.setOnClickListener {
            val message = arguments?.getStringArray(SmsList)?.get(3)

            val uris = imageUri.trim('[', ']').replace(" ", "").split(",")
            if(uris.toString() != "[]") {
                uris.forEach{uri ->
                    imageUris.add(Uri.parse(uri))
                }
                sharingIntent = Intent(Intent.ACTION_SEND_MULTIPLE)
                sharingIntent.type = "image/*"
                sharingIntent.putExtra(Intent.EXTRA_STREAM, ArrayList(imageUris))
                sharingIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } else {
                sharingIntent = Intent(Intent.ACTION_SEND)
                sharingIntent.type = "text/plain"
            }
            if(!message.isNullOrBlank()) {
                sharingIntent.putExtra(Intent.EXTRA_TEXT, message)
            }
            val sharing = Intent.createChooser(sharingIntent, "메시지 공유하기")
            startActivity(sharing)
        }
    }

    private fun updateFileMessageMemo(memo: String) {
        val agentUrl    = Utils.getAgentUrl(requireContext())
        val token       = Utils.getToken(requireContext())

        Log.d(ControlsProviderService.TAG, "token 여기도 확인 $token")

        // 토큰이랑 URL 없으면 아예 실행안되도록
        if(token != null && agentUrl != null) {

            RetrofitClient.settingAgentUrl(agentUrl)
            RetrofitClient.settingAgentToken(token)

            val apiService = RetrofitClient.agentInstance
            val newNessageMemoData = FileMessageMemoData(
                memo,
                dataIndex,
            )

            apiService.updateFileMessageMemo(newNessageMemoData)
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

    companion object {

        private const val SmsList = "param1"

        @JvmStatic
        fun newInstance(param1: Array<String>) : MessageDetailFragment {
            val fragment = MessageDetailFragment()
            val args = Bundle()
            args.putStringArray(SmsList, param1)
            fragment.arguments = args
            return fragment
        }
    }
}