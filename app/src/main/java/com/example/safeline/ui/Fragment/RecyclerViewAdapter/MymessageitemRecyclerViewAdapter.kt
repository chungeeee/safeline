package com.example.safeline.ui.Fragment.RecyclerViewAdapter

import android.content.ContentValues
import android.content.Context
import android.util.Log
import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.example.safeline.Common.Linstener.OnItemClickListener
import com.example.safeline.Common.Repository.LocalItemRepository
import com.example.safeline.R
import com.example.safeline.data.db.dao.MessageDao
import com.example.safeline.data.db.entity.MessageEntity
import com.example.safeline.data.model.MessageItem
import com.example.safeline.data.model.MessageType
import com.example.safeline.databinding.MessageItemBinding
import com.example.safeline.placeholder.PlaceholderContent.PlaceholderItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.launch

class MymessageitemRecyclerViewAdapter(
    private val context: Context,
    private val values: List<PlaceholderItem>,
    private val itemClickListener: OnItemClickListener,
//    private val localItemRepository: LocalItemRepository,
    private val messageDao: MessageDao
) : RecyclerView.Adapter<MymessageitemRecyclerViewAdapter.ViewHolder>() {

    private var smsItemList: List<MessageEntity> = emptyList()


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
            MessageItemBinding.inflate(
                LayoutInflater.from(parent.context),
                parent,
                false
            )
        )

    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {

        Log.d("RecyclerViewItemCount", "Item count: ${getItemCount()}")

        if(smsItemList.isEmpty()){
            holder.message_ph.text = ""
            holder.message_time.text = ""
            holder.message.text = ""
            holder.message_log.setImageResource(0)
            holder.send_success.text = ""
            holder.message_type.text = ""
            holder.itemView.setOnClickListener(null)
        } else {
            val smsItem = smsItemList[position]
            var data = arrayOf<String>()

            holder.message_ph.text = smsItem.opponentPhoneNumber
            holder.message_time.text = "${smsItem.messageDatetime}"
            holder.message_log.setImageResource(R.drawable.msg_icon)

//            smsItem.message.replace("\n", "")
//            smsItem.message.replace("\r", "")

            if(smsItem.text?.length!! > 15)
            {
                holder.message.text = smsItem.text.substring(0, 15)+"..."
            }
            else if(smsItem.text == "null")
            {
                holder.message.text = ""
            }else{
                holder.message.text = smsItem.text
            }

            if (smsItem.isSuccess == "Y"){
                holder.send_success.text = "성공"
                holder.send_success.setTextColor(ContextCompat.getColor(context, R.color.message_received))
            }
            else{
                holder.send_success.text = "실패"
                holder.send_success.setTextColor(ContextCompat.getColor(context, R.color.message_sent))
            }

            if(smsItem.type == "SMS") {
                holder.message_type.text = "SMS"
            } else {
                holder.message_type.text = "MMS"
            }


            holder.itemView.setOnClickListener {

                data += smsItem.id.toString()
                data += smsItem.opponentPhoneNumber
                data += "${smsItem.messageDatetime}"
                if(smsItem.text == "null")
                {
                    data += " "
                }else{
                    data += smsItem.text
                }
                data += smsItem.isSuccess.toString()
                data += smsItem.memo
                data += smsItem.dataIndex
                data += smsItem.type
                data += smsItem.attachments.toString()
                itemClickListener.onItemDetailClicked(data, "message")
            }
        }
    }

    override fun getItemCount(): Int = smsItemList.size


    inner class ViewHolder(binding: MessageItemBinding) : RecyclerView.ViewHolder(binding.root) {
        val message_ph: TextView = binding.messagePh
        val message_time: TextView = binding.messageTime
        val message: TextView = binding.message
        val message_log: ImageView = binding.messageLogo
        val message_type: TextView = binding.messageType
        val send_success: TextView = binding.isSendSuccess

        override fun toString(): String {
            return super.toString() + " '" + message_ph.text + "'"
        }
    }

    // setData : 외부에서 데이터 설정
    fun setData(smsItemList: List<MessageEntity>){
        this.smsItemList = smsItemList
        notifyDataSetChanged()
    }

    // Repository에서 데이터 가져오기
    fun loadDataFromDatabase(search: String) {
        var smsList: List<MessageEntity> = emptyList()
        try {
            CoroutineScope(Dispatchers.Main).launch {
                if(search == "null") {
                    smsList = messageDao.getAllMessages()
                } else {
                    smsList = messageDao.getSearchMessages(search)
                }
                Log.d(ContentValues.TAG, "Loaded data : $smsList")
                setData(smsList)
            }
        } catch (e: Exception){
            Log.e(ContentValues.TAG, "Error loading message data: ${e.message}")
        }

    }


    private fun loadMoreItems(){
        // 현재 리스트의 크기
        val currentSize = smsItemList.size

        // 새로운 데이터를 불러옴
//        val newData = messageDao.getAllMessages()

        // 새로운 데이터가 있을 때만 추가
//        if (newData.isNotEmpty()){
//            smsItemList = smsItemList + newData
//            notifyDataSetChanged()
//        }
    }

}