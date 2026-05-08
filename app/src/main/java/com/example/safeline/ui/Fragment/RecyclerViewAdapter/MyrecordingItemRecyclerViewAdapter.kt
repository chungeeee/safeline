package com.example.safeline.ui.Fragment.RecyclerViewAdapter

import android.content.ContentValues
import android.content.Context
import android.service.controls.ControlsProviderService.TAG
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
import com.example.safeline.data.db.dao.CallRecordDao
import com.example.safeline.data.db.dao.RecordDao
import com.example.safeline.data.db.entity.RecordEntity
import com.example.safeline.data.model.RecordingItem
import com.example.safeline.databinding.RecordingItemBinding
import com.example.safeline.placeholder.PlaceholderContent.PlaceholderItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.launch

/**
 * [RecyclerView.Adapter] that can display a [PlaceholderItem].
 * TODO: Replace the implementation with code for your data type.
 */
class MyrecordingItemRecyclerViewAdapter(
    private val context: Context,
    private val values: List<PlaceholderItem>,
    private val itemClickListener: OnItemClickListener,
//    private val localItemRepository: LocalItemRepository,
    private val recordDao: RecordDao
) : RecyclerView.Adapter<MyrecordingItemRecyclerViewAdapter.ViewHolder>() {

    private var recordingItemList: List<RecordEntity> = emptyList()

    // 스크롤 리스트를 추가할 RecyclerView 변수
    private lateinit var recyclerView: RecyclerView

    // RecyclerView에 스크롤 리스터를 설정하는 함수
    fun setRecyclerView(recyclerView: RecyclerView) {
        this.recyclerView = recyclerView
        this.recyclerView.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrollStateChanged(recyclerView: RecyclerView, newState: Int) {
                super.onScrollStateChanged(recyclerView, newState)
                if (newState == RecyclerView.SCROLL_STATE_IDLE) {
                    if (!recyclerView.canScrollVertically(1)) {
                        loadMoreItems()
                    }
                }
            }
        })
    }


    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {

        Log.d(TAG, "Recording onCreateVeiwHolder")

        return ViewHolder(
            RecordingItemBinding.inflate(
                LayoutInflater.from(parent.context),
                parent,
                false
            )
        )

    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        if (recordingItemList.isEmpty()) {
            holder.recording_file_name.text = ""
            holder.record_time.text = ""
            holder.recording_time.text = ""
            holder.recording_log.setImageResource(0)
            holder.itemView.setOnClickListener(null)
        } else {

            val recordingItem = recordingItemList[position]
            var data = arrayOf<String>()

            holder.recording_file_name.text = recordingItem.fileName
            holder.record_time.text = recordingItem.recordDate
            holder.recording_time.text = "녹음시간 ${recordingItem.recordingTime}"
            holder.recording_log.setImageResource(R.drawable.recording_icon)

            if (recordingItem.isSuccess == "Y"){
                holder.send_yn.text = "성공"
                holder.send_yn.setTextColor(ContextCompat.getColor(context, R.color.message_received))
            }
            else{
                holder.send_yn.text = "실패"
                holder.send_yn.setTextColor(ContextCompat.getColor(context, R.color.message_sent))
            }

            holder.itemView.setOnClickListener {

                data += recordingItem.id.toString()
                data += recordingItem.fileName
                data += recordingItem.recordDate
                data += recordingItem.recordingTime
                data += recordingItem.recordFilePath
                data += recordingItem.memo
                data += recordingItem.dataIndex
                data += recordingItem.productCode
                itemClickListener.onItemDetailClicked(data, "recording")
            }
        }
    }

    override fun getItemCount(): Int = recordingItemList.size

    inner class ViewHolder(binding: RecordingItemBinding) : RecyclerView.ViewHolder(binding.root) {
        val recording_file_name: TextView = binding.recordingFileName
        val record_time: TextView = binding.recordTime
        val recording_time: TextView = binding.recordingTime
        val recording_log: ImageView = binding.recordingLogo
        val send_yn: TextView = binding.sendYn

        override fun toString(): String {
            return super.toString() + " '" + recording_file_name.text + "'"
        }
    }

    // setData : 외부에서 데이터 설정
    fun setData(recordingItemList: List<RecordEntity>) {
        this.recordingItemList = recordingItemList
        notifyDataSetChanged()
    }

    // Repository에서 데이터 가져오기
    fun loadDataFromDatabase(search: String) {
        var recordList: List<RecordEntity> = emptyList()
        try{
            CoroutineScope(Dispatchers.Main).launch {
                if(search == "null") {
                    recordList = recordDao.getAllRecords()    // 최대 10개 보여주기
                } else {
                    recordList = recordDao.getSearchMessages(search)
                }
                Log.d(ContentValues.TAG, "Loaded data : $recordList")
                setData(recordList)
            }
        } catch (e: Exception) {
            Log.e(ContentValues.TAG, "Error loading CallLog data: ${e.message}")
        }

    }

    private fun loadMoreItems() {
        // 현재 리스트의 크기
        val currentSize = recordingItemList.size

//        // 새로운 데이터를 불러옴
//        val newData = localItemRepository.getRecordingLog().drop(currentSize).take(10)
//
//        // 새로운 데이터가 있을 때만 추가
//        if (newData.isNotEmpty()) {
//            recordingItemList = recordingItemList + newData
//            notifyDataSetChanged()
//        }
    }
}