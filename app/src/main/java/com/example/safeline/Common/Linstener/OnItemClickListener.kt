package com.example.safeline.Common.Linstener

import androidx.fragment.app.Fragment
import com.example.safeline.ui.Fragment.ListFragment

interface OnItemClickListener {
    fun onItemDetailClicked(data: Array<String>, div: String)

    fun onChangeRecordingAdd()
}