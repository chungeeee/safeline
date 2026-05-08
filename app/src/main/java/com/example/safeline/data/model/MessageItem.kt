package com.example.safeline.data.model

data class MessageItem(
    var pk:Int,
    var ph:String,
    var message_date:String,
    var message_time:String,
    var message:String,
    var send_yn:Boolean,
    var messageType: MessageType
)
enum class MessageType {
    RECEIVED,
    SENT
}