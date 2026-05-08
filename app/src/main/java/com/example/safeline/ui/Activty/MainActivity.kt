package com.example.safeline.ui.Activty

import android.Manifest
import android.annotation.SuppressLint
import android.app.ActivityManager
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.ContentValues.TAG
import android.content.Context
import android.content.DialogInterface
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.telephony.TelephonyManager
import android.util.Log
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.View.OnTouchListener
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequest
import androidx.work.WorkManager
import androidx.work.Worker
import com.example.safeline.Common.API.Auth.Model.Login
import com.example.safeline.Common.API.Auth.Model.LoginResult
import com.example.safeline.Common.API.ResultDataFormat
import com.example.safeline.Common.API.RetrofitClient
import com.example.safeline.Common.Helper.EncryptionHelper
import com.example.safeline.Common.Helper.Utils
import com.example.safeline.Common.Service.SentDataReceiver
import com.example.safeline.Common.Service.BackgroundService
import com.example.safeline.Common.Service.ForegroundService
import com.example.safeline.Common.Service.SendFailedDataService
import com.example.safeline.R
import com.example.safeline.ui.Fragment.RecordingAddFragment
import com.google.android.material.textfield.TextInputEditText
import com.google.gson.internal.LinkedTreeMap
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.Random
import com.example.safeline.Common.Observer.MMSObserver
import com.example.safeline.Common.Worker.SendFailedDataWorker
import com.example.safeline.Common.Worker.SendMissedCallWorker
import java.util.concurrent.TimeUnit


class MainActivity : AppCompatActivity() {

    // 권한 요청 식별 상수
    private val PERMISSION_REQUEST_CODE = Random().nextInt(Int.MAX_VALUE)

    // 필요 권한 배열로 정의
    private val permissions = mutableListOf<String>()
    private val defaultPermissions = arrayOf(
        Manifest.permission.READ_CALL_LOG,              // 통화내역
        Manifest.permission.READ_SMS,                   // 문자메세지
        Manifest.permission.RECORD_AUDIO,               // 녹음
        Manifest.permission.READ_PHONE_STATE,           // 통화 이벤트
        Manifest.permission.CALL_PHONE,                 // 전화 걸기
        Manifest.permission.SEND_SMS,                   // 문자 발송
        Manifest.permission.RECEIVE_SMS,
        Manifest.permission.RECEIVE_MMS,
    )

    private lateinit var mmsObserver: MMSObserver

    override fun onCreate(savedInstanceState: Bundle?) {

        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        // 인터넷 연결 상태 확인
        checkInternetConnection(this)

        // 권한 확인 전 권한 셋팅
        setPermissions()

        // 권한 확인해서 없으면 권한 요청하기
        if(!hasPermissions()) {
            requestPermissions()
        }

        // 자동 로그인
        if(hasPermissions()) {
            autoLogin()
        }

        var id_edit = findViewById<TextInputEditText>(R.id.id)               // ID
        var pw_edit = findViewById<TextInputEditText>(R.id.password)         // PW
        var btn_login = findViewById<Button>(R.id.login)                // 로그인버튼
        var record_btn = findViewById<Button>(R.id.record_btn)          // 음성녹음 버튼

        btn_login.setOnClickListener {

            val id = id_edit.text.toString()
            val pw = pw_edit.text.toString()
            val result = login(id, pw)

            if(result)
            {
                loginSuccess()
            }

        }

        // 터치 이벤트가 발생하면 키보드를 숨김
        findViewById<View>(android.R.id.content).setOnTouchListener(OnTouchListener { v, event ->
            if (event.action == MotionEvent.ACTION_DOWN) {
                hideKeyboard()
                return@OnTouchListener true
            }
            false
        })

        record_btn.setOnClickListener {
            loadFragment(RecordingAddFragment())
        }

        val sendTimeSharedPreferences = getSharedPreferences("SendMissedCallTime", MODE_PRIVATE)
        if(sendTimeSharedPreferences.getString("send_time", null ) == null) {
            val sendTimeEditor = sendTimeSharedPreferences.edit()
            sendTimeEditor.putString("send_time", Date().time.toString())
            sendTimeEditor.apply()
            Log.d("send_time", sendTimeSharedPreferences.getString("send_time", null ).toString())
        }

        mmsObserver = MMSObserver(this)
        contentResolver.registerContentObserver(
            Uri.parse("content://mms/"),
            true,
            mmsObserver,
        )


        if(hasPermissions()) {
            val foregroundServiceIntent = Intent(this, ForegroundService::class.java)
            val backgroundServiceIntent = Intent(this, BackgroundService::class.java)
            val sendFailedDataServiceIntent = Intent(this, SendFailedDataService::class.java)

            if(!isRunningService(ForegroundService::class.java)) {
                startService(foregroundServiceIntent)
            }
//            if(!isRunningService(BackgroundService::class.java)) {
//                startService(backgroundServiceIntent)
//            }
//            if(!isRunningService(SendFailedDataService::class.java)) {
//                startService(sendFailedDataServiceIntent)
//            }
            val sendMissedCallWorkRequest = PeriodicWorkRequest.Builder(SendMissedCallWorker::class.java, 15, TimeUnit.MINUTES)
                .build()
            WorkManager.getInstance(this).enqueueUniquePeriodicWork(
                "SendMissedCall",
                ExistingPeriodicWorkPolicy.KEEP,
                sendMissedCallWorkRequest
            )
        }

        val sendFailedDataWorkRequest = PeriodicWorkRequest.Builder(SendFailedDataWorker::class.java, 15, TimeUnit.MINUTES)
            .build()
        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            "SendFailedData",
            ExistingPeriodicWorkPolicy.KEEP,
            sendFailedDataWorkRequest
        )

        deleteSentDataAlarm()
    }

    fun isRunningService(serviceClass: Class<*>): Boolean {
        val manager = getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        for(service in manager.getRunningServices(Int.MAX_VALUE)) {
            if(serviceClass.name == service.service.className) {
                return true
            }
        }
        return false
    }

    private fun deleteSentDataAlarm() {
        val alarmManager = getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val weekIntent = Intent(this, SentDataReceiver::class.java)
        val weekPendingIntent = PendingIntent.getBroadcast(this, 0, weekIntent, PendingIntent.FLAG_IMMUTABLE)

        val weekCalendar = Calendar.getInstance().apply {
            set(Calendar.DAY_OF_WEEK, Calendar.MONDAY)
            set(Calendar.HOUR_OF_DAY, 9)
            set(Calendar.MINUTE, 30)
            set(Calendar.SECOND, 0)
        }

        val alarmTime = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(weekCalendar.time)
        Log.d("alarmTime", "현재 시간이 알람 시간 이전인 경우 알람 시간 : $alarmTime")

        // 현재 시간이 알람 시간 이후인 경우 일주일 추가(다음주 월요일)
        if(Calendar.getInstance().after(weekCalendar)) {
            weekCalendar.add(Calendar.WEEK_OF_YEAR, 1)
        }

        val changedAlarmTime = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(weekCalendar.time)
        Log.d("changedAlarmTime", "현재 시간이 알람 시간 이후인 경우 다음 알람 시간 : $changedAlarmTime")

        Log.d("AlarmSetting", "전송 성공한 데이터 로컬에서 삭제 알람이 설정되었습니다")
        alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, weekCalendar.timeInMillis, weekPendingIntent)
    }

    // 키보드 숨기는 함수
    private fun hideKeyboard() {
        val view = this.currentFocus
        if (view != null) {
            val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
            imm.hideSoftInputFromWindow(view.windowToken, 0)
        }
    }

    // 앱 실행 시 인터넷 연결 확인 (와이파이 여부)
    fun checkInternetConnection(context: Context){

        val connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

        // 안드로이드 버전이 M 이상인 경우
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M){

            val network = connectivityManager.activeNetwork                                 // 현재 연결된 네트워크 가져오기
            val networkCapabilities = connectivityManager.getNetworkCapabilities(network)   // 현재 연결된 네트워크 종류(와이파이 OR 셀룰러)

            if (networkCapabilities != null) {
                if (networkCapabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI))
                {
                    Utils.printToast(context, "와이파이에 연결되었습니다.")
                }
                else
                {
                    Utils.printToast(context, "와이파이 연결이 필요합니다.")
                    logOut()

                }
            }
            else
            {
                // 인터넷 연결 안 됨
                Utils.printToast(context, "인터넷에 연결되지 않았습니다.")
                logOut()
            }
        }
//        else
//        {
//            // 안드로이드 버전 M (API 레벨 23) 이하
//
//            val activeNetworkInfo = connectivityManager.activeNetworkInfo
//
//            if (activeNetworkInfo != null && activeNetworkInfo.isConnected){
//                if (activeNetworkInfo.type == ConnectivityManager.TYPE_WIFI)
//                {
//                    Utils.printToast(context, "와이파이에 연결되었습니다.")
//                }
//                else
//                {
//                    Utils.printToast(context, "셀룰러 데이터에 연결되었습니다.")
//                }
//            }
//            else
//            {
//                // 인터넷 연결 안 됨
//                Utils.printToast(context, "인터넷에 연결되지 않았습니다.")
//            }
//
//            Utils.printToast(context, "안드로이드 버전을 업그레이드 해 주세요.")
//        }

    }


    fun login(id:String, pw:String): Boolean {

        Log.d(TAG, "login")
        var phoneNumber: String
        var encPhoneNumber: String
        var result: Boolean = false

        // Login 요청값 세팅
        val deviceModel = Build.MODEL
        val deviceVersion = Build.VERSION.RELEASE.toInt()
        val deviceVersionSdk = Build.VERSION.SDK_INT
        val devicePrimaryId = Settings.Secure.getString(contentResolver, Settings.Secure.ANDROID_ID)

        // 디바이스 전화번호
        if(ContextCompat.checkSelfPermission(this, Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED){
            val telephonyManager = getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
            phoneNumber = telephonyManager.line1Number
            if(phoneNumber.contains("+82")) {
                phoneNumber = phoneNumber.replace("+82", "0")
            }
            encPhoneNumber = EncryptionHelper.encrypt(phoneNumber, phoneNumber, deviceModel)

            val encPw = EncryptionHelper.encrypt(pw, phoneNumber, deviceModel)
            val encDevicePrimaryId = EncryptionHelper.encrypt(devicePrimaryId, phoneNumber, deviceModel)

            val apiService = RetrofitClient.authInstance
            val newLogin = Login(id, pw, deviceModel, deviceVersion, deviceVersionSdk, encDevicePrimaryId, phoneNumber)


            // apiService를 통해서 Login데이터 보내고 ResultData응답 받기
            apiService.getLogin(newLogin).enqueue(object : Callback<ResultDataFormat>{
                override fun onResponse(call: Call<ResultDataFormat>, response: Response<ResultDataFormat>) {
                    if(response.isSuccessful) {
                        Log.d(TAG,  "API 호출 성공, 서버 성공")
                        val responseData: ResultDataFormat? = response.body()

                        // LoginResult로 포맷지정
                        if (responseData != null) {
                            if (responseData.data != null) {

                                // Result Data 클래스 찾아와서 인스턴스 생성하기
                                val data = responseData?.data as LinkedTreeMap<String, Any>
                                val dataInstance = RetrofitClient.dataClassMatching("LoginResult", data)

                                //
                                if(dataInstance != null && dataInstance is LoginResult)
                                {
                                    Log.d(TAG, "Instance created : $dataInstance")

                                    // Local 캐시로 저장
                                    val sharedPreferences = getSharedPreferences("SafelineInfo", Context.MODE_PRIVATE)
                                    val editor = sharedPreferences.edit()
                                    editor.putString("serverIp", dataInstance.serverIp)
                                    editor.putString("serverPort", dataInstance.serverPort)
                                    editor.putString("phoneNumber", phoneNumber)    // 암호화용
                                    editor.putString("deviceModel", deviceModel)    // 암호화용
                                    editor.putString("clientName", dataInstance.clientName)
                                    editor.putString("clientId", dataInstance.clientId)
                                    editor.apply()

                                    // Local 캐시로 토큰 저장
                                    val tokenSharedPreferences = getSharedPreferences("SafelineToken", Context.MODE_PRIVATE)
                                    val tokenEditor = tokenSharedPreferences.edit()
                                    tokenEditor.putString("accessToken", dataInstance.accessToken)
                                    tokenEditor.putString("expiresTime", dataInstance.expiresTime)
                                    tokenEditor.apply()

                                    loginSuccess()

                                } else {
                                    Log.d(TAG,  "응답 데이터 포맷 에러 DF0001")
                                    result = false
                                }
                            } else {
                                Log.d(TAG, " [${responseData.resultCode}] ${responseData.resultMsg} ")
                                Utils.printToast(this@MainActivity, " [${responseData.resultCode}] ${responseData.resultMsg} ")
                                result = false
                            }
                        }
                        else {
                            Log.d(TAG,  "응답 데이터 포맷 에러 DF0002")
                            Utils.printToast(this@MainActivity, "[DF002]로그인 실패, 관리자에게 문의하세요.")
                            result = false
                        }

                    }
                    else{
                        Log.d(TAG,  "API 호출 성공, 서버 오류")
                        Utils.printToast(this@MainActivity, "[ERROR]로그인 실패, 관리자에게 문의하세요.")
                        result = false
                    }
                }

                override fun onFailure(call: Call<ResultDataFormat>, t: Throwable) {
                    Log.d(TAG,  "API 호출 실패")
                    Utils.printToast(this@MainActivity, "[ERROR]로그인 실패, 관리자에게 문의하세요.")
                    result = false
                }
            })

        } else {
            // 권한 없으면 다시 요청
            requestPermissions()
        }

        var id_edit = findViewById<TextInputEditText>(R.id.id)               // ID
        var pw_edit = findViewById<TextInputEditText>(R.id.password)         // PW
        id_edit.text?.clear()
        pw_edit.text?.clear()

        return result

    }

    fun loginSuccess() {
        var intent = Intent(this, ToolActivity::class.java)
        startActivity(intent)
    }


    fun autoLogin() {
        checkInternetConnection(this)
        // 캐시로 잡힌 데이터가 있으면 확인하고 자동로그인
        val sharedPreferencesToken = getSharedPreferences("SafelineToken", Context.MODE_PRIVATE)

        if( sharedPreferencesToken.getString("expiresTime", null) != null &&
            sharedPreferencesToken.getString("accessToken", null) != null ) {

            Log.d("CACHE", "SafelineToken 캐시 있음")
            val expiresTime = sharedPreferencesToken.getString("expiresTime", null)

            // 유효시간 비교
            val format = SimpleDateFormat("yyyyMMddHHmmss", Locale.getDefault())
            val expiresDate = format.parse(expiresTime)
            val currentDate = Date().time

            Log.d("CACHE", " expiresDate ${expiresDate.time.toString()}")
            Log.d("CACHE", " currentDate ${currentDate.toString()}")

            // True면 유효기간 지남
            if (expiresDate != null && expiresDate.time <= currentDate) {
                var id_edit = findViewById<TextInputEditText>(R.id.id)               // ID
                var pw_edit = findViewById<TextInputEditText>(R.id.password)         // PW
                id_edit.setText("")
                pw_edit.setText("")

            } else {
                val sharedPreferencesInfo = getSharedPreferences("SafelineInfo", Context.MODE_PRIVATE)

                if( sharedPreferencesInfo.getString("serverIp", null) != null &&
                    sharedPreferencesInfo.getString("serverPort", null) != null &&
                    sharedPreferencesInfo.getString("phoneNumber", null) != null &&
                    sharedPreferencesInfo.getString("deviceModel", null) != null )  {
                    Log.d("CACHE", "sharedPreferencesInfo 캐시 있음")

                    Utils.printToast(this@MainActivity, "자동로그인 되었습니다.")

                    // 캐시 있으면 로그인 PASS
                    loginSuccess()

                }
            }
        }
    }


    // 권한 셋팅
    private fun setPermissions() {

        permissions.addAll(defaultPermissions)

        if(Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            permissions.add(Manifest.permission.FOREGROUND_SERVICE)
        }

        if(Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissions.add(Manifest.permission.POST_NOTIFICATIONS)
            permissions.add(Manifest.permission.READ_MEDIA_AUDIO)
        } else {
            permissions.add(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
    }

    // 권한 확인
    private fun hasPermissions(): Boolean {
        for ( permission in permissions) {
            if(ContextCompat.checkSelfPermission(this, permission) != PackageManager.PERMISSION_GRANTED)
            {
                return false
            }
        }
        return true
    }

    // 권한 요청
    private fun requestPermissions() {
        ActivityCompat.requestPermissions(this, permissions.toTypedArray(), PERMISSION_REQUEST_CODE)
    }

    // 권한 결과 체크
    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)

        when (requestCode) {
            PERMISSION_REQUEST_CODE -> {
                if(grantResults.isNotEmpty() && grantResults.all { it == PackageManager.PERMISSION_GRANTED}) {
                    // 모든 권한 있음으로 통과
                    val foregroundServiceIntent = Intent(this, ForegroundService::class.java)
                    val backgroundServiceIntent = Intent(this, BackgroundService::class.java)
                    val sendFailedDataServiceIntent = Intent(this, SendFailedDataService::class.java)

                    if(!isRunningService(ForegroundService::class.java)) {
                        startService(foregroundServiceIntent)
                    }
//                    if(!isRunningService(BackgroundService::class.java)) {
//                        startService(backgroundServiceIntent)
//                    }
//                    if(!isRunningService(SendFailedDataService::class.java)) {
//                        startService(sendFailedDataServiceIntent)
//                    }

                    val sendMissedCallWorkRequest = PeriodicWorkRequest.Builder(SendMissedCallWorker::class.java, 15, TimeUnit.MINUTES)
                        .build()
                    WorkManager.getInstance(this).enqueueUniquePeriodicWork(
                        "SendMissedCall",
                        ExistingPeriodicWorkPolicy.KEEP,
                        sendMissedCallWorkRequest
                    )
                } else {
                    permissionDeniedDialog("Permission Denied", "앱을 사용하기 위해서는 권한이 필요합니다. 권한을 설정하시겠습니까?")
                }
            }
        }
    }


    // 권한 거절시 종료 및 설정화면
    private fun permissionDeniedDialog(title:String, message:String) {
        var inflater = getSystemService(Context.LAYOUT_INFLATER_SERVICE) as LayoutInflater
        var view = inflater.inflate(R.layout.toolbar_main, null)

        AlertDialog.Builder(view.context).apply {
            setTitle(title)
            setMessage(message)
            setPositiveButton("Setting", DialogInterface.OnClickListener { dialog, which ->
                Log.d(TAG, "Setting 버튼")
                navigateToAppSettings()
            })
            setNegativeButton("Cancel", DialogInterface.OnClickListener { dialog, which ->
                Log.d(TAG, "Cancel 버튼")
                finish()
            })
            show()
        }
    }

    // 설정화면 보내주기
    private fun navigateToAppSettings() {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
        val uri =Uri.fromParts("package", packageName, null)
        intent.data = uri
        startActivityForResult(intent, 0)
    }

    fun logOut() {
        val sharedPreferences = getSharedPreferences("SafelineLogin", Context.MODE_PRIVATE)
        val editor = sharedPreferences.edit()
        editor.clear()
        editor.apply()

        val sharedTokenPreferences = getSharedPreferences("SafelineToken", Context.MODE_PRIVATE)
        val tokenInfo = sharedTokenPreferences.edit()
        tokenInfo.clear()
        tokenInfo.apply()
    }

    private fun loadFragment(fragment: Fragment) {
        val transaction = supportFragmentManager.beginTransaction()
        transaction.replace(R.id.fragmentContainer, fragment)
        transaction.addToBackStack(null)
        transaction.commit()
    }
}