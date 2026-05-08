package com.example.safeline.Common.API.Auth.Model

data class LoginResult(
    val serverIp: String,
    val serverPort: String,
    val accessToken: String,
    val expiresTime: String,
    val clientName: String,
    val clientId: String,
)
