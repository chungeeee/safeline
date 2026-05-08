package com.example.safeline.data.model

data class CallItem(
    var pk:Int,
    var ph:String,
    var call_date:String,
    var call_time:String,
    var calling_time:String,
    var send_yn:Boolean,
)
