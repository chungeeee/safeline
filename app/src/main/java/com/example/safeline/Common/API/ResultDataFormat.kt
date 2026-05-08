package com.example.safeline.Common.API

data class ResultDataFormat(
    val resultCode: String,
    val resultMsg: String,
    val dataIndex: String,
    val data: Any, // 여기에는 RetrofitClient의 dataClassMatching 함수로 Data Class를 찾아 매칭 시킬 수 있다.
)