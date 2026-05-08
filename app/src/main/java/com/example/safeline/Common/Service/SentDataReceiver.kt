package com.example.safeline.Common.Service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.safeline.data.utils.DatabaseProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.launch

class SentDataReceiver: BroadcastReceiver() {
    override fun onReceive(context: Context?, intent: Intent?) {
        Log.d("SentDataReceiver", "삭제 작업 시작")
        val callRecordDao = context?.let { DatabaseProvider.getInstance(it).callRecordDao() }
        val messageDao = context?.let { DatabaseProvider.getInstance(it).messageDao() }
        val recordDao = context?.let { DatabaseProvider.getInstance(it).recordDao() }
        CoroutineScope(Dispatchers.IO).launch {
            callRecordDao?.deleteSentData("N")
            messageDao?.deleteSentData("N")
            recordDao?.deleteSentData("N")

        }
    }
}