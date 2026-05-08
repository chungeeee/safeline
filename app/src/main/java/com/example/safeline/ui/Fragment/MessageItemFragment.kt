package com.example.safeline.ui.Fragment

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.safeline.Common.Helper.LocalDatabaseHelper
import com.example.safeline.Common.Repository.LocalItemListRepository
import com.example.safeline.Common.Repository.LocalItemRepository
import com.example.safeline.R
import com.example.safeline.placeholder.PlaceholderContent
import com.example.safeline.ui.Activty.ToolActivity
import com.example.safeline.ui.Fragment.RecyclerViewAdapter.MymessageitemRecyclerViewAdapter
import android.content.ContentResolver
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.util.Log
import com.example.safeline.data.db.entity.CallRecordEntity
import com.example.safeline.data.db.entity.MessageEntity
import com.example.safeline.data.utils.DatabaseProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.launch

/**
 * A fragment representing a list of Items.
 */
class MessageItemFragment : Fragment() {

    private var columnCount = 1

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        arguments?.let {
            columnCount = it.getInt(ARG_COLUMN_COUNT)
        }


    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        var messages: List<MessageEntity> = emptyList()
        var search = arguments?.getString(SEARCH_STRING)
        val view = inflater.inflate(R.layout.message_item_list, container, false)

        val toolActivity = requireActivity() as ToolActivity

        // LocalCallLogRepository 생성, Repository랑 Adapter 정의
        val localDatabaseHelper = LocalDatabaseHelper(requireContext())
        val localItemRepository: LocalItemRepository = LocalItemListRepository(localDatabaseHelper)

        val messageDao = DatabaseProvider.getInstance(requireContext()).messageDao()
        CoroutineScope(Dispatchers.IO).launch{
            if(search == "" || search == null) {
                messages = messageDao.getAllMessages()
            } else {
                messages = messageDao.getSearchMessages(search.toString())
            }
            messages.forEach{message ->
                Log.d("localDB_test","${message.id} ${message.type} ${message.text} ${message.attachments} ${message.messageDatetime} ${message.opponentPhoneNumber} ${message.isSuccess} ${message.uri}")

            }
        }
        // Set the adapter
        if (view is RecyclerView) {
            with(view) {
                layoutManager = when {
                    columnCount <= 1 -> LinearLayoutManager(context)
                    else -> GridLayoutManager(context, columnCount)
                }
                val adapter = MymessageitemRecyclerViewAdapter(context, PlaceholderContent.ITEMS, toolActivity, messageDao)
                adapter.loadDataFromDatabase(search.toString())
                adapter.setRecyclerView(this)

                view.adapter = adapter
            }
        }
//        fetchMmsMessages(requireContext())
        return view
    }


    fun fetchMmsMessages(context: Context) {
        val contentResolver: ContentResolver = context.contentResolver

        // MMS URI
        val mmsUri: Uri = Uri.parse("content://mms")

        // Columns to retrieve
        val projection = arrayOf("_id", "date", "sub", "msg_box", "read")

        // Query parameters
        val selection: String? = null
        val selectionArgs: Array<String>? = null
        val sortOrder: String? = "date DESC"

        // Perform the query
        val cursor: Cursor? = contentResolver.query(mmsUri, projection, selection, selectionArgs, sortOrder)

        cursor?.use { c ->
            if (c.moveToFirst()) {
                do {
                    val idIndex = c.getColumnIndex("_id")
                    val dateIndex = c.getColumnIndex("date")
                    val subjectIndex = c.getColumnIndex("sub")
                    val msgBoxIndex = c.getColumnIndex("msg_box")
                    val readIndex = c.getColumnIndex("read")

                    val messageId = if (idIndex != -1) c.getString(idIndex) else "Unknown"
                    val date = if (dateIndex != -1) c.getString(dateIndex) else "Unknown"
                    val subject = if (subjectIndex != -1) c.getString(subjectIndex) else "No Subject"
                    val messageBox = if (msgBoxIndex != -1) c.getInt(msgBoxIndex) else -1
                    val readStatus = if (readIndex != -1) c.getInt(readIndex) else -1

//                    Log.d("MmsList", "Message ID: $messageId, Date: $date, Subject: $subject, Box: $messageBox, Read: $readStatus")
                } while (c.moveToNext())
            }
        }
    }

    companion object {

        // TODO: Customize parameter argument names
        const val ARG_COLUMN_COUNT = "column-count"
        private const val SEARCH_STRING = "search_string"

        // TODO: Customize parameter initialization
        @JvmStatic
        fun newInstance(columnCount: Int) =
            MessageItemFragment().apply {
                arguments = Bundle().apply {
                    putInt(ARG_COLUMN_COUNT, columnCount)
                }
            }

        @JvmStatic
        fun newInstance(search: String): MessageItemFragment {
            val fragment = MessageItemFragment()
            val args = Bundle()
            args.putString(SEARCH_STRING, search)
            fragment.arguments = args
            return fragment
        }
    }

}