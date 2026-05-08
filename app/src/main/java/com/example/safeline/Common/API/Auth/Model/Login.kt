package com.example.safeline.Common.API.Auth.Model

data class Login(
    val client_id : String,
    val client_secret : String,
    val device_model : String,
    val device_version : Int,
    val device_version_sdk : Int,
    val device_ssaid : String,
    val phone_number : String,
)
