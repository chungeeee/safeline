package com.example.safeline.ui.Fragment

import android.content.ContentValues.TAG
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import com.example.safeline.Common.Linstener.OnItemClickListener
import com.example.safeline.R
import com.google.android.material.tabs.TabLayout

class ListFragment()  : Fragment() {

    lateinit var call: CallItemFragment
    lateinit var message: MessageItemFragment
    lateinit var recording: RecordingItemFragment
    private var currentTab = 0

    private lateinit var onItemClickListener: OnItemClickListener

    fun setOnItemClickListener(callback: OnItemClickListener) {
        onItemClickListener = callback
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {

        call = CallItemFragment()
        message = MessageItemFragment()
        recording = RecordingItemFragment()

        val view:View = inflater.inflate(R.layout.tab_list, container, false)

        val tabLayout : TabLayout = view.findViewById(R.id.tab_layout)
        changeView(call)

        tabLayout.getTabAt(0)?.setIcon(R.drawable.call_icon)
        tabLayout.getTabAt(1)?.setIcon(R.drawable.msg_icon)
        tabLayout.getTabAt(2)?.setIcon(R.drawable.recording_icon)

        tabLayout.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener{
            override fun onTabSelected(tab: TabLayout.Tab?) {
                when(tab!!.position) {
                    0 -> {
                        Log.d(TAG, "테스트 call")
                        changeView(call)
                        currentTab = 0
                    }
                    1 -> {
                        Log.d(TAG, "테스트 message")
                        changeView(message)
                        currentTab = 1
                    }
                    2 -> {
                        Log.d(TAG, "테스트 recording")
                        changeView(recording)
                        currentTab = 2
                    }
                }
            }

            override fun onTabUnselected(tab: TabLayout.Tab?) {
            }

            override fun onTabReselected(tab: TabLayout.Tab?) {
            }
        })

        return view
    }

//    override fun onSearchQuery(query: String) {
//        // 여기에 검색어를 처리하는 로직을 작성합니다.
//        Log.d(TAG, "검색어 수신2: $query")
//    }
//

    fun updateSearchQuery(query: String) {
        // SearchQueryListener를 호출하여 검색어를 전달합니다.
        Log.d(TAG, "검색어 수신1: $query")
        changeViewWithSearch(currentTab, query)
    }

    companion object {
        /**
         * Use this factory method to create a new instance of
         * this fragment using the provided parameters.
         *
         * @param param1 Parameter 1.
         * @param param2 Parameter 2.
         * @return A new instance of fragment tabListFragment.
         */
        // TODO: Rename and change types and number of parameters
        @JvmStatic
        fun newInstance(param1: String, param2: String) =
            ListFragment().apply {
                arguments = Bundle().apply {

                }
            }
    }

    private fun changeView(tab:Fragment){

        var selectedFragment : Fragment? = null
        selectedFragment = tab
        selectedFragment?.let {
            childFragmentManager.beginTransaction().replace(R.id.tab_frame_layout, it).commit()
        }
    }
    private fun changeViewWithSearch(tab:Int, search: String){
        if(tab == 0) {
            val fragment = CallItemFragment.newInstance(search)
            childFragmentManager.beginTransaction().replace(R.id.tab_frame_layout, fragment).addToBackStack(null).commit()
        } else if(tab == 1) {
            val fragment = MessageItemFragment.newInstance(search)
            childFragmentManager.beginTransaction().replace(R.id.tab_frame_layout, fragment).addToBackStack(null).commit()
        } else {
            val fragment = RecordingItemFragment.newInstance(search)
            childFragmentManager.beginTransaction().replace(R.id.tab_frame_layout, fragment).addToBackStack(null).commit()
        }
    }
}