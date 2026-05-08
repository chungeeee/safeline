package com.example.safeline.Common.API.Agent.Model

data class FileMessageData(
        val message: String,
        var message_date:String,
        var message_time:String,
        val target_phone_number: String,
        val memo: String?,
        val message_type: String,
        val corp_phone_number: String,
)
