package com.example.safeline.Common.WebSocket.Event

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.service.controls.ControlsProviderService.TAG
import android.telephony.TelephonyManager
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.core.content.getSystemService
import com.google.gson.Gson


class DeliverMessageToAndroidApp(
    val com_ph: String,
    val client_ph: String
) {

    companion object {
        @SuppressLint("HardwareIds")
        fun parseFrom(value: Array<Any>, context: Context): DeliverMessageToAndroidApp? {
            Log.d(TAG, "parseFrom")
            Log.d(TAG, value.toString())
            var phoneNumber = ""
            val messageData = value[1] as org.json.JSONObject
            Log.d("messageData", messageData.toString())
            try {
                val ph = Gson().fromJson(messageData.toString(), DeliverMessageToAndroidApp::class.java)
                Log.d("client_ph", ph?.client_ph.toString())
                Log.d("com_ph", ph?.com_ph.toString())
                if(ContextCompat.checkSelfPermission(context, android.Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED) {
                    val telephonyManager = context.getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
                    phoneNumber = telephonyManager.line1Number
                    if(phoneNumber.contains("+82")) {
                        phoneNumber = phoneNumber.replace("+82", "0")
                    }
                    if(ph?.com_ph == phoneNumber) {
                        return Gson().fromJson(messageData.toString(), DeliverMessageToAndroidApp::class.java)
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
            return null
        }
    }

}