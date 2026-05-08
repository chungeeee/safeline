package com.example.safeline.Common.Helper

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.telephony.TelephonyManager
import android.util.Base64
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.safeline.BuildConfig
import java.security.Key
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec

object EncryptionHelper {
    private const val ALGORITHM = "AES"
    private const val TRANSFORMATION = "AES/ECB/PKCS5Padding"
    private val KEY: String = BuildConfig.ENCRYPTION_KEY

    fun encrypt(data: String, phoneNumber:String, deviceModel:String): String {
        // 암호화 키 셋팅
        val encKey = setKey(phoneNumber, deviceModel)

        // 암호화
        val key: Key = SecretKeySpec(encKey.toByteArray(), ALGORITHM)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key)

        val encrytedBytes = cipher.doFinal(data.toByteArray())

        return Base64.encodeToString(encrytedBytes, Base64.DEFAULT)
    }

    fun decrypt(encryptedData: String, phoneNumber:String, deviceModel:String): String {

        // 암호화 키 셋팅
        val encKey = setKey(phoneNumber, deviceModel)

        // 복호화
        val key: Key = SecretKeySpec(encKey.toByteArray(), ALGORITHM)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key)

        val decryptedBytes = cipher.doFinal(Base64.decode(encryptedData, Base64.DEFAULT))

        return String(decryptedBytes)
    }

    // 암호화 키 셋팅
    private fun setKey(phoneNumber:String, deviceModel:String): String {
        val end = KEY.length - deviceModel.length
        val substrKey = KEY.substring(0, end)
        val encryptionKey = substrKey+deviceModel+phoneNumber
        return encryptionKey
    }

}