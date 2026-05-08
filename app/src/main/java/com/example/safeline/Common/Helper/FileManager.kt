package com.example.safeline.Common.Helper

import android.provider.ContactsContract.Directory
import java.io.File
import java.util.*

class FileManager {

    // 문자열로 파일 찾기
    fun searchFilse(directoryPath: String, searchString: String): List<String> {
        
        val fileList = mutableListOf<String>()
        val directory = File(directoryPath)
        
        // 디렉토리 존재 여부와 디렉토리인지 확인
        if(directory.exists() && directory.isDirectory)
        {
            val files = directory.listFiles()
            
            files?.let { 
                for (file in it) {
                    // searchString 문자열이 포함된 경우 찾기
                    if(file.isFile && file.name.contains(searchString)) {
                        fileList.add(file.absolutePath)
                    }
                }
            }
        }
        return fileList
    }

}