package com.example.safeline.Common.WebSocket

import android.Manifest
import android.app.ActivityManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.PendingIntent.FLAG_IMMUTABLE
import android.app.PendingIntent.FLAG_MUTABLE
import android.content.Context
import android.service.controls.ControlsProviderService.TAG
import android.util.Log
import androidx.lifecycle.MutableLiveData
import com.example.safeline.BuildConfig
import com.example.safeline.Common.WebSocket.Event.DeliverMessageToAndroidApp
import net.mrbin99.laravelechoandroid.Echo
import net.mrbin99.laravelechoandroid.EchoCallback
import net.mrbin99.laravelechoandroid.EchoOptions
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat.getSystemService
import com.example.safeline.R
import com.example.safeline.ui.Activty.ToolActivity
import java.net.Inet4Address
import java.net.NetworkInterface

class LaravelEchoSocketManager(context: Context) {

    private val SERVER_URL = BuildConfig.WEBSOCKET_URL
    private val PRIVATE_CHANNEL = BuildConfig.WEBSOCKET_PRIVATE_CHANNEL
    private val EVENT_NAME = BuildConfig.WEBSOCKET_EVENT_NAME
    private val context = context
    private val notificationChannel = "SafeLine Click to Call Alert"

    private var echo: Echo? = null
    private var _receivedEvent = MutableLiveData<Any?>()
    var receivedEvent = _receivedEvent

    fun connectToSocket(){
        // 소켓 연결
        log("connectToSocket")
        val options = EchoOptions()
        options.host = SERVER_URL
        options.headers.put("X-CSRF-TOKEN", "token")

        echo = Echo(options)
        echo?.connect(object : EchoCallback {
            override fun call(vararg args: Any?) {
                log("successful connect")
                listenForEvents()
            }
        }, object : EchoCallback {
            override fun call(vararg args: Any?) {
                log("error while connecting: " + args.joinToString())
                connectToSocket()
            }
        }, )
    }

    private fun listenForEvents() {
        // 이벤트를 불러온다 - 현재 DeliverMessageToAndroidApp과 같은 경우에는 그냥 이벤트 발생으로 온 값을 json으로 다시 변환하여 반환해주고만 있다.
        log("listenForEvents")
        log(PRIVATE_CHANNEL.toString())

        echo?.let {
            it.channel(PRIVATE_CHANNEL)
                .listen(EVENT_NAME) {
                    val newEvent = DeliverMessageToAndroidApp.parseFrom(it, context)
                    if (newEvent != null) {
                        displayNewEvent(newEvent)
                    }
                }
        }
    }

    fun disconnectFromSocket() {
        log("disconnectFromSocket")
        echo?.disconnect()
    }

    private fun log(message: String) {
        Log.i(TAG, message)
    }

    private fun displayNewEvent(event: DeliverMessageToAndroidApp?) {
        log("displayNewEvent")
        log("new event " + event?.client_ph)
        clickToCall(event?.client_ph.toString())
        _receivedEvent.postValue(event)
    }

    private fun clickToCall(ph: String) {
        // 전화걸기
        log("clickToCall")
        createNotification(context, ph)
    }

    // 앱화면 열려있는지 확인
    private fun checkPhoneScreen(): Boolean {
        val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        return powerManager.isInteractive
    }

    // 알림 - 앱화면이 열려있지 않다면 아래의 알림창을 띄워서 앱을 켤 수 있도록 하려고 했다.

    // ** foreground Service 알림창
    private fun createNotification(context: Context, ph: String){
        log("createNoti")
        createNotificationChannel(context)
        val powermager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        val wakeLock = powermager.newWakeLock(
                PowerManager.FULL_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP or PowerManager.ON_AFTER_RELEASE,"MyApp::MyWakelockTag"
        )
        wakeLock.acquire(3000)
        val intent = Intent(Intent.ACTION_CALL)
        intent.data = Uri.parse("tel:$ph")
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val pendingIntent:PendingIntent = PendingIntent.getActivity(context, 0, intent, FLAG_IMMUTABLE)
        val builder = NotificationCompat.Builder(context, "click_to_call")
                .setContentTitle("SafeLine")
                .setContentText("클릭투콜($ph)")
                .setSmallIcon(R.drawable.safeline_logo_img)
                .setContentIntent(pendingIntent)
                .setAutoCancel(true)

        with(context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager){
            notify(1, builder.build())
        }
    }


    private fun createNotificationChannel(context: Context) {
        if(Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                    "click_to_call",
                    "SafeLine Service Channel",
                    NotificationManager.IMPORTANCE_HIGH
            )
            val manager = context.getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }
    }
}