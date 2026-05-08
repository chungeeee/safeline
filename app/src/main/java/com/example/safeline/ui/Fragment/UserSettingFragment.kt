package com.example.safeline.ui.Fragment

import android.Manifest
import android.app.Activity
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.PorterDuff
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import com.example.safeline.Common.API.ResultDataFormat
import com.example.safeline.Common.API.RetrofitClient
import com.example.safeline.Common.Helper.Utils
import com.example.safeline.Common.Service.ForegroundService
import com.example.safeline.R
import com.example.safeline.ui.Activty.MainActivity
import com.example.safeline.ui.Activty.ToolActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.launch
import retrofit2.Call
import retrofit2.Response

class UserSettingFragment : Fragment() {

    private var selectedImageUri: Uri? = null
    override fun onCreate(savedInstanceState: Bundle?) {

        super.onCreate(savedInstanceState)

        arguments?.let {

        }

    }
    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {

        var view = inflater.inflate(R.layout.fragment_user_setting, container, false)

        val sharedPreferences = context?.getSharedPreferences("SafelineInfo", Context.MODE_PRIVATE)
        val client_name = sharedPreferences?.getString("clientName", null)
        val client_ph = sharedPreferences?.getString("phoneNumber", null)
        val client_id = sharedPreferences?.getString("clientId", null)

        val clientTextView: TextView = view.findViewById(R.id.username)
        clientTextView.text = client_name

        val clientPhoneView: TextView = view.findViewById(R.id.user_ph)
        clientPhoneView.text = client_ph

        val pwdChangeBtn: Button = view.findViewById(R.id.pwd_change_btn)
        pwdChangeBtn.setOnClickListener {
            showPasswordChangeDialog(client_id.toString())
        }

        val profileImageView: ImageView = view.findViewById(R.id.user_profile)
        // 이미지 변경 클릭 효과(터치 시 어둡게)
        profileImageView.setOnTouchListener { _, event ->
            when (event.action){
                MotionEvent.ACTION_DOWN -> {
                    profileImageView.setColorFilter(
                        ContextCompat.getColor(requireContext(), R.color.touch_overlay),
                        PorterDuff.Mode.SRC_OVER
                    )
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    profileImageView.clearColorFilter()
                }
            }
            false

        }
        profileImageView.setOnClickListener {

            when {
                ContextCompat.checkSelfPermission(
                    requireContext(),
                    Manifest.permission.READ_EXTERNAL_STORAGE
                ) == PackageManager.PERMISSION_GRANTED -> {
                    navigateGallery()
                }
                shouldShowRequestPermissionRationale(Manifest.permission.READ_EXTERNAL_STORAGE) -> {
                    showPermissionContextPopup()
                }
                else -> requestPermissions(
                    arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE),

                    1000
                )
            }
        }
        return view
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != Activity.RESULT_OK)
            return

        when (requestCode) {
            2000 -> {
                data?.data?.let { selectedImageUri ->
                    val profileImageView: ImageView = requireView().findViewById(R.id.user_profile)
                    profileImageView.setImageURI(selectedImageUri)
                    (activity as? ToolActivity)?.updateProfileImage(selectedImageUri)
                    this.selectedImageUri = selectedImageUri
                } ?: run {
                    Toast.makeText(
                        requireContext(),
                        "사진을 가져오지 못했습니다.",
                        Toast.LENGTH_SHORT
                    ).show()
                }

            }

            else -> {
                Toast.makeText(
                    requireContext(),
                    "사진을 가져오지 못했습니다.",
                    Toast.LENGTH_SHORT
                ).show()

            }
        }
    }

    override fun onPause() {

        super.onPause()
        (activity as? ToolActivity)?.setUserSettingFragmentImage(selectedImageUri ?:Uri.EMPTY)

    }

    private fun navigateGallery() {

        val intent = Intent(Intent.ACTION_PICK)
        intent.type = "image/*"
        startActivityForResult(intent, 2000)
    }

    private fun showPermissionContextPopup() {

        AlertDialog.Builder(requireContext())
            .setTitle("권한이 필요합니다.")
            .setMessage("프로필 이미지를 바꾸기 위해서는 갤러리 접근 권한이 필요합니다.")
            .setPositiveButton("동의하기") { _, _ ->
                requestPermissions(
                    arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE),
                    1000
                )
            }
            .setNegativeButton("취소하기") { _, _ -> }
            .create()
            .show()
    }
    override fun onRequestPermissionsResult(

            requestCode: Int,
            permissions: Array<out String>,
            grantResults: IntArray
        ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        when (requestCode) {
            1000 -> {
                if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED)
                    navigateGallery()
                else
                    Toast.makeText(
                        requireContext(),
                        "권한을 거부하셨습니다.",
                        Toast.LENGTH_SHORT
                    ).show()
            }
        }
    }

    private fun showPasswordChangeDialog(clientId: String) {

        val dialogView = layoutInflater.inflate(R.layout.dialog_change_password, null)
        val editTextPassword: EditText = dialogView.findViewById(R.id.editText_password)
        val editTextPassword2: EditText = dialogView.findViewById(R.id.editText_password2)
        val nowPassword: EditText = dialogView.findViewById(R.id.now_password)

        var builder = AlertDialog.Builder(requireContext())
        builder.setTitle("비밀번호 변경")
        builder.setView(dialogView)
        builder.setPositiveButton("변경") { _, _ ->

            val newPassword = editTextPassword.text.toString()
            val confirmPassword = editTextPassword2.text.toString()
            val currentPassword = nowPassword.text.toString()

            // 비밀번호 변경로직 여기에
            val passwordReg = "^(?=.*[~!@#\$%^?=&*()_,.+-])[A-Za-z\\d~!@#\$%^?=&*()_,.+-]{8,20}$"
            if(currentPassword != "" && newPassword != "" && confirmPassword != "") {
                if (newPassword.matches(passwordReg.toRegex()) && newPassword == confirmPassword) {
                    val apiService = RetrofitClient.authInstance
                    apiService.updatePassword(newPassword, clientId, currentPassword)
                        .enqueue(object : retrofit2.Callback<ResultDataFormat> {
                            override fun onResponse(
                                call: Call<ResultDataFormat>,
                                response: Response<ResultDataFormat>
                            ) {
                                if (response.isSuccessful) {
                                    Log.d(ContentValues.TAG, "API 호출 성공, 서버 성공")
                                    val responseData: ResultDataFormat? = response.body()
                                    if (responseData != null) {
                                        if(responseData.resultCode == "T0002") {
                                            showResultAlert("비밀번호가 변경되었습니다.")
                                        } else {
                                            Log.d(ContentValues.TAG, " [${responseData.resultCode}] ${responseData.resultMsg} ")
                                            Utils.printToast(requireContext(), " [${responseData.resultCode}] ${responseData.resultMsg} ")
                                        }
                                    }
                                } else {
                                    Log.d(ContentValues.TAG, "API 호출 성공, 서버 오류")
                                }
                            }

                            override fun onFailure(call: Call<ResultDataFormat>, t: Throwable) {
                                Log.d(ContentValues.TAG, "API 호출 실패 ${t.stackTraceToString()}")
                            }
                        })
                } else {
                    Utils.printToast(requireContext(), "비밀번호 형식 오류")
                    Log.d(ContentValues.TAG, "비밀번호 형식 오류")
                } 
            } else {
                Utils.printToast(requireContext(), "값이 비워져 있음")
                Log.d(ContentValues.TAG, "값이 비워져 있음")
            }
        }
        builder.setNegativeButton("취소") { dialog, _ -> dialog.dismiss() }

        if (!requireActivity().isFinishing) {
            builder.show()
        }
    }
    private fun showResultAlert(msg: String) {

        AlertDialog.Builder(requireContext())
            .setMessage(msg)
            .setPositiveButton("확인") { dialog, _ ->
                dialog.dismiss()
                (activity as ToolActivity?)?.logOut()
                Utils.printToast(requireContext(), "변경된 비밀번호로 재로그인 해주세요")
            }
            .show()
    }

    companion object {

        @JvmStatic
        fun newInstance(param1: String, param2: String) =
            UserSettingFragment().apply {
                arguments = Bundle().apply {
                }
            }
    }

}



