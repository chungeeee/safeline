package com.example.safeline.Common.API.Agent.Model

data class FileMissedCallData(
    val target_phone_number: String,
    var call_date:String,
    var call_time:String,
    val corp_phone_number: String,
    var memo: String
)
