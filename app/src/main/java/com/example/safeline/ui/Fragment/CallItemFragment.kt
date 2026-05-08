package com.example.safeline.ui.Fragment

import android.os.Bundle
import android.util.Log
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
import com.example.safeline.data.db.entity.CallRecordEntity
import com.example.safeline.data.utils.DatabaseProvider
import com.example.safeline.placeholder.PlaceholderContent
import com.example.safeline.ui.Activty.ToolActivity
import com.example.safeline.ui.Fragment.RecyclerViewAdapter.MyCallItemRecyclerViewAdapter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.launch

/**
 * A fragment representing a list of Items.
 */
class CallItemFragment : Fragment() {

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
        var callRecords: List<CallRecordEntity> = emptyList()
        var search = arguments?.getString(SEARCH_STRING)
        val view = inflater.inflate(R.layout.call_item_list, container, false)

        val toolActivity = requireActivity() as ToolActivity

        // LocalCallLogRepository 생성, Repository랑 Adapter 정의
        val localDatabaseHelper = LocalDatabaseHelper(requireContext())
        val localItemRepository: LocalItemRepository = LocalItemListRepository(localDatabaseHelper)
        val callRecordDao = DatabaseProvider.getInstance(requireContext()).callRecordDao()
        CoroutineScope(Dispatchers.IO).launch {
            if(search == "" || search == null) {
                callRecords = callRecordDao.getAllMessages()
            } else {
                callRecords = callRecordDao.getSearchMessages(search.toString())
            }
            callRecords.forEach{callrecord ->
                Log.d("localDB_test","${callrecord.id} ${callrecord.type} ${callrecord.opponentPhoneNumber} ${callrecord.callDateTime} ${callrecord.duration} ${callrecord.recordFilePath}  ${callrecord.isSuccess}")
            }
        }
        // Set the adapter
        if (view is RecyclerView) {
            with(view) {
                layoutManager = when {
                    columnCount <= 1 -> LinearLayoutManager(context)
                    else -> GridLayoutManager(context, columnCount)
                }

                val adapter = MyCallItemRecyclerViewAdapter(context, PlaceholderContent.ITEMS, toolActivity, callRecordDao)
                adapter.loadDataFromDatabase(search.toString())
                adapter.setRecyclerView(this)

                view.adapter = adapter
            }
        }
        return view
    }

    companion object {

        // TODO: Customize parameter argument names
        const val ARG_COLUMN_COUNT = "column-count"
        private const val SEARCH_STRING = "search_string"

        // TODO: Customize parameter initialization
        @JvmStatic
        fun newInstance(columnCount: Int) =
            CallItemFragment().apply {
                arguments = Bundle().apply {
                    putInt(ARG_COLUMN_COUNT, columnCount)
                }
            }

        @JvmStatic
        fun newInstance(search: String): CallItemFragment {
            val fragment = CallItemFragment()
            val args = Bundle()
            args.putString(SEARCH_STRING, search)
            fragment.arguments = args
            return fragment
        }
    }
}