package com.example.safeline.Common.API.Agent.Model

data class FileRecordData(
    val file_name: String,
    val file_type: String,
    val file_data: String?,
    val create_date: String,
    val create_time: String,
    val corp_phone_number: String,
    val memo: String,
    val product_code: String,
)
