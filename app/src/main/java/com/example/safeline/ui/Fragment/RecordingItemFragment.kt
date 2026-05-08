package com.example.safeline.ui.Fragment

import android.content.Context
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.safeline.Common.Helper.LocalDatabaseHelper
import com.example.safeline.Common.Linstener.OnItemClickListener
import com.example.safeline.Common.Repository.LocalItemListRepository
import com.example.safeline.Common.Repository.LocalItemRepository
import com.example.safeline.ui.Fragment.RecyclerViewAdapter.MyrecordingItemRecyclerViewAdapter
import com.example.safeline.R
import com.example.safeline.data.db.entity.RecordEntity
import com.example.safeline.data.utils.DatabaseProvider
import com.example.safeline.placeholder.PlaceholderContent
import com.google.android.material.floatingactionbutton.FloatingActionButton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.launch

/**
 * A fragment representing a list of Items.
 */
class RecordingItemFragment() : Fragment() {

    private var columnCount = 1
    private lateinit var onItemClickListener: OnItemClickListener

    override fun onAttach(context: Context) {
        super.onAttach(context)
        if(context is OnItemClickListener) {
            onItemClickListener = context
        }
    }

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
        var records: List<RecordEntity> = emptyList()
        var search = arguments?.getString(SEARCH_STRING)
        val view = inflater.inflate(R.layout.recording_item_list, container, false)

        // LocalCallLogRepository 생성, Repository랑 Adapter 정의
        val localDatabaseHelper = LocalDatabaseHelper(requireContext())
        val localItemRepository: LocalItemRepository = LocalItemListRepository(localDatabaseHelper)

        val recordingAddBtn = view.findViewById<FloatingActionButton>(R.id.recording_add_btn)

        recordingAddBtn.setOnClickListener {
            onItemClickListener.onChangeRecordingAdd()
        }
        val recordDao = DatabaseProvider.getInstance(requireContext()).recordDao()
        CoroutineScope(Dispatchers.IO).launch {
            if(search == "") {
                recordDao.getAllRecords()
            } else {
                recordDao.getSearchMessages(search.toString())
            }
            records.forEach{record ->
                Log.d("localDB_test","${record.id} ${record.recordingTime} ${record.recordDate} ${record.recordFilePath} ${record.isSuccess} ${record.fileName}")

            }
        }
        val recyclerView: RecyclerView = view.findViewById(R.id.recording_list_frag)
        recyclerView.layoutManager = LinearLayoutManager(context)

        val adapter = MyrecordingItemRecyclerViewAdapter(requireContext(), PlaceholderContent.ITEMS, onItemClickListener, recordDao)
        adapter.loadDataFromDatabase(search.toString())
        recyclerView.adapter = adapter

        return view
    }

    companion object {

        // TODO: Customize parameter argument names
        const val ARG_COLUMN_COUNT = "column-count"
        private const val SEARCH_STRING = "search_string"

        // TODO: Customize parameter initialization
        @JvmStatic
        fun newInstance(columnCount: Int) =
            RecordingItemFragment().apply {
                arguments = Bundle().apply {
                    putInt(ARG_COLUMN_COUNT, columnCount)
                }
            }

        @JvmStatic
        fun newInstance(search: String): RecordingItemFragment {
            val fragment = RecordingItemFragment()
            val args = Bundle()
            args.putString(SEARCH_STRING, search)
            fragment.arguments = args
            return fragment
        }
    }

    private fun changeView(tab:Fragment){

        var selectedFragment : Fragment? = null
        selectedFragment = tab
        selectedFragment?.let {
            childFragmentManager.beginTransaction().replace(R.id.tab_frame_layout, it).commit()
        }

    }
}