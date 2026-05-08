package com.example.safeline.ui.Fragment.RecyclerViewAdapter

import android.content.ContentValues
import android.content.ContentValues.TAG
import android.content.Context
import android.util.Log
import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.example.safeline.Common.Helper.Utils
import com.example.safeline.Common.Linstener.OnItemClickListener
import com.example.safeline.Common.Repository.LocalItemRepository
import com.example.safeline.R
import com.example.safeline.data.db.dao.CallRecordDao
import com.example.safeline.data.db.entity.CallRecordEntity
import com.example.safeline.data.model.CallItem
import com.example.safeline.databinding.CallItemBinding
import com.example.safeline.placeholder.PlaceholderContent.PlaceholderItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.launch

/**
 * [RecyclerView.Adapter] that can display a [PlaceholderItem].
 * TODO: Replace the implementation with code for your data type.
 */
class MyCallItemRecyclerViewAdapter(
    private val context: Context,
    private val values: List<PlaceholderItem>,
    private val itemClickListener: OnItemClickListener,
//    private val localItemRepository: LocalItemRepository
    private val callRecordDao: CallRecordDao
//    private val toolActivity: ToolActivity
) : RecyclerView.Adapter<MyCallItemRecyclerViewAdapter.ViewHolder>() {

    private var callItemList: List<CallRecordEntity> = emptyList()
    private var searchQuery: String = ""

    // 스크롤 리스트를 추가할 RecyclerView 변수
    private lateinit var recyclerView: RecyclerView
    // RecyclerView에 스크롤 리스터를 설정하는 함수
    fun setRecyclerView(recyclerView: RecyclerView){
        this.recyclerView = recyclerView
        this.recyclerView.addOnScrollListener(object : RecyclerView.OnScrollListener(){
            override fun onScrollStateChanged(recyclerView: RecyclerView, newState: Int) {
                super.onScrollStateChanged(recyclerView, newState)
                if (newState == RecyclerView.SCROLL_STATE_IDLE){
                    if (!recyclerView.canScrollVertically(1)){
                        loadMoreItems()
                    }
                }
            }
        })
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        return ViewHolder(
            CallItemBinding.inflate(
                LayoutInflater.from(parent.context),
                parent,
                false
            )
        )
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        if(callItemList.isEmpty()){
            holder.call_ph.text = ""
            holder.call_time.text = ""
            holder.calling_time.text = ""
            holder.call_type.text = ""
            holder.call_logo.setImageResource(0)
            holder.itemView.setOnClickListener(null)
        } else {

            val callItem = callItemList[position]
            var data = arrayOf<String>()

            holder.call_ph.text = callItem.opponentPhoneNumber
            holder.call_time.text = callItem.callDateTime
            holder.calling_time.text = "통화시간 ${callItem.duration}"
            holder.call_logo.setImageResource(R.drawable.call_icon)
            holder.call_logo.setColorFilter(ContextCompat.getColor(context, R.color.call_color))

            if(callItem.type == "M") {
                holder.call_logo.setColorFilter(ContextCompat.getColor(context, R.color.missed_call))
                holder.call_type.text = "부재중"
            } else if(callItem.type == "R"){
                holder.call_type.text = "수신"
            } else if(callItem.type == "S"){
                holder.call_type.text = "발신"
            }

            if (callItem.isSuccess == "Y"){
                holder.message_type.text = "성공"
                holder.message_type.setTextColor(ContextCompat.getColor(context, R.color.message_received))
            }
            else{
                holder.message_type.text = "실패"
                holder.message_type.setTextColor(ContextCompat.getColor(context, R.color.message_sent))
            }


            holder.itemView.setOnClickListener {

                data += callItem.id.toString()
                data += callItem.opponentPhoneNumber
                data += callItem.callDateTime
                data += callItem.duration
                data += callItem.recordFilePath
                data += callItem.memo
                data += callItem.dataIndex
                data += callItem.type

                itemClickListener.onItemDetailClicked(data, "call")
            }

        }

    }

    override fun getItemCount(): Int = callItemList.size

    inner class ViewHolder(binding: CallItemBinding) : RecyclerView.ViewHolder(binding.root) {
        val message_type: TextView = binding.messageType
        val call_ph: TextView = binding.callPh
        val call_time: TextView = binding.callTime
        val calling_time: TextView = binding.callingTime
        val call_logo: ImageView = binding.callLogo
        val call_type: TextView = binding.callType

        override fun toString(): String {
            return super.toString() + " '$call_ph.text'"
        }
    }

    // setData : 외부에서 데이터 설정
    fun setData(callItemList: List<CallRecordEntity>){
        this.callItemList = callItemList
        notifyDataSetChanged()

    }

    // Repository에서 데이터 가져오기
    fun loadDataFromDatabase(search: String) {
        Log.d("search", search)
        var callList: List<CallRecordEntity> = emptyList()
        try{
            CoroutineScope(Dispatchers.Main).launch {
                if(search == "null") {
                    callList = callRecordDao.getAllMessages()    // 최대 10개 보여주기
                } else {
                    callList = callRecordDao.getSearchMessages(search)    // 최대 10개 보여주기
                }
                Log.d(TAG, "Loaded data : $callList")
                setData(callList)
            }
        } catch (e: Exception) {
            Log.e(ContentValues.TAG, "Error loading CallLog data: ${e.message}")
        }

    }

    private fun loadMoreItems(){
        // 현재 리스트의 크기
        val currentSize = callItemList.size

        // 새로운 데이터를 불러옴
//        val newData = localItemRepository.getCallLog().drop(currentSize).take(10)
//
//        // 새로운 데이터가 있을 때만 추가
//        if (newData.isNotEmpty()){
//            callItemList = callItemList + newData
//            notifyDataSetChanged()
//        }
    }

}