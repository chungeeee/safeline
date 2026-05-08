package com.example.safeline.Common.API.Agent.Model

data class FileCallData(
    val file_name: String,
    val file_type: String,
    val file_data: String?,
    val target_phone_number: String,
    var call_date:String,
    var call_time:String,
    var calling_time:Int,
    var corp_phone_number: String,
    var memo: String,
)
