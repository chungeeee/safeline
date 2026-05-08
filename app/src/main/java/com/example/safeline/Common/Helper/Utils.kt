package com.example.safeline.Common.Helper

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ContentValues
import android.content.Context
import android.content.DialogInterface
import android.content.Intent
import android.os.Build
import android.service.controls.ControlsProviderService
import android.util.Log
import android.view.LayoutInflater
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.example.safeline.R
import com.example.safeline.ui.Activty.MainActivity
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale



// 자주 사용하거나, 어디서든 사용할 수 있는 함수들을 한 곳에 모아놓은 클래스이다.
class Utils {

    companion object {

        // OK버튼, Cancle버튼 알림창
        fun Context.dialog(title:String, message:String): String {
            var inflater = getSystemService(Context.LAYOUT_INFLATER_SERVICE) as LayoutInflater
            var view = inflater.inflate(R.layout.activity_main, null)
            var result = "N"

            AlertDialog.Builder(view.context).apply {
                setTitle(title)
                setMessage(message)
                setPositiveButton("OK", DialogInterface.OnClickListener { dialog, which ->
                    result = "Y"
                    Log.d(ContentValues.TAG, "OK 버튼")
                })
                setNegativeButton("CANCLE", DialogInterface.OnClickListener { dialog, which ->
                    result = "N"
                    Log.d(ContentValues.TAG, "CANCLE 버튼")
                })
                show()
            }

            return result
        }


        // Toast
        fun printToast(context:Context, message:String)
        {
            Toast.makeText(context, "$message", Toast.LENGTH_LONG).show()
        }

        fun formatDate(timestamp: Long): String {
            val dateFormat = SimpleDateFormat("yyyy-MM-dd")
            val date = dateFormat.format(timestamp).toString()
            return date
        }

        fun formatTime(timestamp: Long): String {
            val timeFormat = SimpleDateFormat("HH:mm:ss")
            val time = timeFormat.format(timestamp).toString()
            return time
        }

        fun formatDateForMMS(timestamp: Long): String {
            val instant = Instant.ofEpochSecond(timestamp)
            val koreaDate = LocalDateTime.ofInstant(instant, ZoneId.of("Asia/Seoul"))
            val formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd")
            val formatDate = koreaDate.format(formatter)
            return formatDate
        }

        fun formatTimeForMMS(timestamp: Long): String {
            val instant = Instant.ofEpochSecond(timestamp)
            val koreaDate = LocalDateTime.ofInstant(instant, ZoneId.of("Asia/Seoul"))
            val formatter = DateTimeFormatter.ofPattern("HH:mm:ss")
            val formatDate = koreaDate.format(formatter)
            return formatDate
        }

        fun formatDuration(seconds: Int): String {
            val second = seconds%60
            val minute = seconds/60
            val hour = minute/60
            val time = "%02d".format(hour)+":"+"%02d".format(minute)+":"+"%02d".format(second)
            return time
        }

        // 로그인 후, 캐시에 저장된 데이터에서 중개서버의 아이피와 포트를 가져온다.
        fun getAgentUrl(context:Context): String? {
            val sharedPreferences = context.getSharedPreferences("SafelineInfo", Context.MODE_PRIVATE)
            val agentIp = sharedPreferences.getString("serverIp", null)
            val agentPort = sharedPreferences.getString("serverPort", null)
            return "$agentIp:$agentPort"
        }



        // API 통신을 위해 필요한 토큰 정보를 가져온다.
        fun getToken(context:Context): String? {

            val token  = checkTokenValidity(context)
            return token
        }


        // getToken에 토큰을 가져오는 실질 함수이며 토큰이 유효한지 먼저 체크한다.
        private fun checkTokenValidity(context:Context) : String? {

            val sharedPreferences = context.getSharedPreferences("SafelineToken", Context.MODE_PRIVATE)
            val accessToken = sharedPreferences.getString("accessToken", null)
            val expiresTime = sharedPreferences.getString("expiresTime", null)

            Log.d(ControlsProviderService.TAG, "Access Token : $accessToken")
            Log.d(ControlsProviderService.TAG, "Expires Time : $expiresTime")

            if(expiresTime == null)  {
                return null
            }

            val format = SimpleDateFormat("yyyyMMddHHmmss", Locale.getDefault())
            val expiresDate = format.parse(expiresTime).time
            val currentDate = Date().time


            if(expiresDate == null  || expiresDate <= currentDate) {
                showTokenExpiredNotification(context)
                return null
            } else {
                return accessToken
            }
        }

        private fun showTokenExpiredNotification(context: Context) {

            val NOTIFICATION_ID = System.currentTimeMillis().toInt()

            Log.d(ControlsProviderService.TAG, "showTokenExpiredNotification")

            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

            // Android O 이상에서는 알림 채널을 생성하고 등록해야 함
            if(Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val channel = NotificationChannel(
                    "SafelineTokenExpired",
                    "SafeLine Token Expired",
                    NotificationManager.IMPORTANCE_DEFAULT
                )

                notificationManager.createNotificationChannel(channel)
            }

            val resultIntent = Intent(context, MainActivity::class.java)
            val resultPendingIntent = PendingIntent.getActivity(
                context,
                0,
                resultIntent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )

            val builder = NotificationCompat.Builder(context, "SafelineTokenExpired")
                .setContentTitle("SafeLine 로그인 필요")
                .setContentText("로그인 유효시간이 지났습니다. 다시 로그인해주세요.")
                .setSmallIcon(R.drawable.safeline_logo_img)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setContentIntent(resultPendingIntent)
                .setAutoCancel(true)


            try{
                with(NotificationManagerCompat.from(context)) {
                    notify(NOTIFICATION_ID, builder.build())
                }
            } catch (e: SecurityException) {
                Log.d(ControlsProviderService.TAG, "SecurityException: ${e.message}")
            }

        }

    }
}