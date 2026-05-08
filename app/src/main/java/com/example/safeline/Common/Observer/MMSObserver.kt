package com.example.safeline.Common.Observer

import android.content.Context
import android.content.Intent
import android.database.ContentObserver
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.provider.Telephony
import android.util.Log
import androidx.annotation.RequiresApi
import com.example.safeline.Common.Service.MMSReceiver
import com.example.safeline.data.db.entity.MessageEntity
import java.util.LinkedList
import java.util.Queue

var checkId: String? = null
var mmsId: String? = null
class MMSObserver(private val context: Context): ContentObserver(null) {

    private val regex = "^content://mms/\\d+/part$"

    override fun onChange(selfChange: Boolean, uri: Uri?) {
        if(uri != null && uri.toString().startsWith("content://mms/inbox")) {
            mmsId = uri.lastPathSegment
        }
        if(uri != null && uri.toString().matches(regex.toRegex())) {
            val id = uri.toString().split("/")[3]
            if(id != checkId) {
                checkId = id
                Log.d("MMS", "MMS 감지")
//                val addrUri = Telephony.Mms.Addr.getAddrUriForMessage(mmsId.toString())
                val addrUri = Uri.parse("content://mms/$mmsId/addr")

                val intent = Intent(context, MMSReceiver::class.java)
                intent.type = "application/vnd.wap.mms-message"
                intent.putExtra("addrUri", addrUri.toString())
                context.sendBroadcast(intent)
            }
        }
    }
}