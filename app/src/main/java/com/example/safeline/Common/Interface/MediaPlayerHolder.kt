package com.example.safeline.Common.Interface

interface MediaPlayerHolder {
    fun startPlaying()
    fun pausePlaying()
    fun release()
    fun isPlaying(): Boolean
}