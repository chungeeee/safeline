package com.example.safeline.ui.Activty

import android.annotation.SuppressLint
import android.content.ContentValues
import android.content.ContentValues.TAG
import android.content.Context
import android.content.DialogInterface
import android.content.Intent
import android.graphics.PorterDuff
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.LayoutInflater
import android.view.MenuItem
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.EditText
import android.widget.ImageView
import android.widget.SearchView
import android.widget.TextView
import androidx.annotation.RequiresApi
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.Observer
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.OneTimeWorkRequest
import androidx.work.PeriodicWorkRequest
import androidx.work.WorkManager
import com.example.safeline.Common.Helper.Utils
import com.example.safeline.Common.Linstener.OnItemClickListener
import com.example.safeline.Common.Repository.LocalItemRepository
import com.example.safeline.Common.Service.BackgroundService
import com.example.safeline.Common.Service.ForegroundService
import com.example.safeline.Common.Service.MsgReceiver
import com.example.safeline.Common.Worker.SendFailedDataWorker
import com.example.safeline.Common.Worker.SynchronizeWorker
import com.example.safeline.R
import com.example.safeline.ui.Fragment.CallDetailFragment
import com.example.safeline.ui.Fragment.ListFragment
import com.example.safeline.ui.Fragment.MessageDetailFragment
import com.example.safeline.ui.Fragment.RecordingAddFragment
import com.example.safeline.ui.Fragment.RecordingDetailFragment
import com.example.safeline.ui.Fragment.RecyclerViewAdapter.MyCallItemRecyclerViewAdapter
import com.example.safeline.ui.Fragment.UserSettingFragment
import com.google.android.material.textfield.TextInputEditText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

// ToolActivity에서 인터페이스 정의
interface SearchQueryListener {
    fun onSearchQuery(query: String)
}
class ToolActivity : AppCompatActivity(), OnItemClickListener, SearchQueryListener, LifecycleOwner {

    private lateinit var tab_list: ListFragment
    private lateinit var call: CallDetailFragment
    private lateinit var message: MessageDetailFragment
    private lateinit var recording: RecordingDetailFragment
    private lateinit var recordingAdd: RecordingAddFragment

    private lateinit var foregroundServiceIntent: Intent
    private lateinit var backgroundServiceIntent: Intent


    private lateinit var searchIcon: ImageView
    private lateinit var searchView: SearchView

    private lateinit var myCallItemRecyclerViewAdapter: MyCallItemRecyclerViewAdapter
    private lateinit var localItemRepository: LocalItemRepository

    private var userSettingFragmentImage: Uri? = null

    @SuppressLint("MissingInflatedId", "ClickableViewAccessibility")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.toolbar_main)


        // Toolbar 뒤로가기 버튼
        val toolbar : Toolbar = findViewById(R.id.main_tool_bar)
        setSupportActionBar(toolbar)
        supportActionBar?.setDisplayShowTitleEnabled(false)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        supportActionBar?.setDisplayShowHomeEnabled(true)

//        foregroundServiceIntent = Intent(this, ForegroundService::class.java)
//        startService(foregroundServiceIntent)
//        backgroundServiceIntent = Intent(this, BackgroundService::class.java)
//        startService(backgroundServiceIntent)

        tab_list = ListFragment()
        tab_list.setOnItemClickListener(this)

        // 테스트
        message = MessageDetailFragment()
        call = CallDetailFragment()
        recording = RecordingDetailFragment()

        // 가장 처음 나올때라서 Stack에 안넣어줌
        supportFragmentManager.beginTransaction().add(R.id.toolbar_frame_layout, tab_list).commit()

        // 유저세팅화면
        val userSettings: ImageView = findViewById(R.id.user_settings)
        userSettings.setImageResource(R.drawable.profile)
        // 아이콘 클릭 효과(터치 시 어둡게)
        userSettings.setOnTouchListener { _, event ->
            when (event.action){
                MotionEvent.ACTION_DOWN -> {
                    userSettings.setColorFilter(
                        ContextCompat.getColor(this@ToolActivity, R.color.touch_overlay),
                        PorterDuff.Mode.SRC_OVER
                    )
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    userSettings.clearColorFilter()
                }
            }
            false

        }

        // 돋보기 아이콘 클릭시 검색 다이얼로그 띄우기
        searchIcon = findViewById(R.id.search_icon)
        searchIcon.setOnClickListener {
            showSearchDialog()
        }

        userSettings.setOnClickListener {
            val userSettingFragment = UserSettingFragment()
            changeView(userSettingFragment)
        }


        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_PAN)

        //최초 실행 시 동기화
        val syncSharedPreferences = getSharedPreferences("app_synchronization", Context.MODE_PRIVATE)
        val isSync = syncSharedPreferences.getBoolean("isSync", false)

        if(!isSync) {
            AlertDialog.Builder(this).apply {
                setTitle("동기화 진행")
                setMessage("동기화를 진행하시겠습니까?")
                setPositiveButton("네") { _, _ ->
                    synchronizeAppData()
                    syncSharedPreferences.edit().putBoolean("isSync", true).apply()
                }
                setNegativeButton("아니요") { _, _ ->
                    syncSharedPreferences.edit().putBoolean("isSync", true).apply()
                }
                show()
            }
        }


//        searchView = findViewById(R.id.search_icon)
//        // SearchView에 이벤트 리스너 설정
//        searchView.setOnQueryTextListener(object : SearchView.OnQueryTextListener {
//            override fun onQueryTextSubmit(query: String): Boolean {
//                // 사용자가 검색 버튼을 눌렀을 때 호출됨
//                // query 변수에는 사용자가 입력한 검색어가 포함됨
//
//                Log.d(TAG, "onQueryTextSubmit 호출")
//
//                handleSearch(query)
//                return true
//            }
//
//            override fun onQueryTextChange(newText: String): Boolean {
//                // 사용자가 검색어를 변경할 때마다 호출됨
//                // newText 변수에는 현재 입력된 검색어가 포함됨
//
//                Log.d(TAG, "onQueryTextChange 호출")
//                return false
//            }
//        })

        // RecyclerView 어댑터 초기화 및 설정
//        myCallItemRecyclerViewAdapter = MyCallItemRecyclerViewAdapter(context, dataList, itemClickListener, localItemRepository)
//        myCallItemRecyclerViewAdapter.setSearchQueryListener(this)


//        myCallItemRecyclerViewAdapter = MyCallItemRecyclerViewAdapter(this, emptyList(), object : OnItemClickListener{
//            override fun onItemDetailClicked(data: Array<String>, div: String) {
//                val ph = data[1]
//                val message = "클릭된 전화번호 : $ph"
//                Toast.makeText(this@ToolActivity, message, Toast.LENGTH_SHORT).show()
//            }
//        },
//            localItemRepository
//        )


    }

    private lateinit var alertDialog: AlertDialog

    fun synchronizeAppData() {
        //최초 실행 시 동기화
        val synchronizeWorkRequest = OneTimeWorkRequest.Builder(SynchronizeWorker::class.java).build()
        WorkManager.getInstance(this).enqueue(synchronizeWorkRequest)

        val isRunningSyncSharedPreferences = this.getSharedPreferences("synchronizing", Context.MODE_PRIVATE)
        isRunningSyncSharedPreferences.edit().putBoolean("sync_run", true).apply()

        val builder = AlertDialog.Builder(this)
            .setTitle("동기화 작업")
            .setMessage("동기화 작업이 진행중입니다")
            .setCancelable(false)

        alertDialog = builder.create()
        alertDialog.show()

        WorkManager.getInstance(this).getWorkInfoByIdLiveData(synchronizeWorkRequest.id).observe(this, Observer { workInfo ->
            if(workInfo != null && workInfo.state.isFinished) {
                alertDialog.dismiss()
                Log.d("syncFinish","동기화 작업 완료")
                Utils.printToast(this, "동기화 작업 완료")
                isRunningSyncSharedPreferences.edit().putBoolean("sync_run", false).apply()
            }
        })
    }

//    override fun onSearchQuery(query: String) {
//
//        Log.d(TAG, "이 함수 타는 거 맞아?")
//
//        // 사용자 입력값을 MyCallItemRecyclerViewAdapter로 전달
//        myCallItemRecyclerViewAdapter.updateSearchQuery(query)
//    }
//
//    // 검색어를 처리하는 메서드
//    private fun handleSearch(query: String) {
//        // 입력된 검색어(query)를 여기에서 활용할 수 있음
//        // 예: RecyclerView를 업데이트하거나 검색 결과를 처리하는 등의 작업 수행
//
//        Log.d("SearchView", "User input: $query")
//        onSearchQuery(query)
//    }

    fun updateProfileImage(selectedImageUri: Uri){
        val toolbarProfileImage: ImageView = findViewById(R.id.user_settings)
        toolbarProfileImage.setImageURI(selectedImageUri)
    }

    fun setUserSettingFragmentImage(imageUri: Uri?){
        userSettingFragmentImage = imageUri
    }
    fun getUserSettingFragmentImage(): Uri? {
        return userSettingFragmentImage
    }

    override fun onSearchQuery(query: String) {
        Log.d(TAG, "검색어 onSearchQuery : $query")
        // ListFragment에 검색어 전달
//        val listFragment = supportFragmentManager.findFragmentById(R.id.toolbar_frame_layout) as? ListFragment
//        listFragment?.updateSearchQuery(query)    
    }
    fun showSearchDialog(){
        val dialogView = layoutInflater.inflate(R.layout.dialog_search, null)
        val editTextSearch: EditText = dialogView.findViewById(R.id.editText_search)

        var builder = AlertDialog.Builder(this)
        builder.setTitle("검색")
        builder.setView(dialogView)
        builder.setPositiveButton("찾기") { _, _ ->

            val search = editTextSearch.text.toString()
            Log.d(TAG, "검색어: $search") // 검색어를 로그에 출력

            // 검색로직
            tab_list.updateSearchQuery(search)


        }
        builder.setNegativeButton("취소") { dialog, _ -> dialog.dismiss() }

            builder.show()

    }


    private fun changeView(frame: Fragment){
        val currentFragment: Fragment = supportFragmentManager.findFragmentById(R.id.toolbar_frame_layout)!!

        if(currentFragment::class.java != UserSettingFragment::class.java) {
            findViewById<ImageView>(R.id.search_icon).setImageResource(android.R.color.transparent)
            findViewById<ImageView>(R.id.search_icon).isClickable = false
            var selectedFragment : Fragment? = null
            selectedFragment = frame
            selectedFragment?.let {
                // 이전 Fragment를 Stack에 담고 Fragment 띄워주기
                supportFragmentManager.beginTransaction().add(R.id.toolbar_frame_layout, it).addToBackStack(null).commit()
            }
        }
    }




    // ItemFragment 클릭했을때, Detail 페이지 나오도록 하기
    override fun onItemDetailClicked(data: Array<String>, div: String) {

        call = CallDetailFragment.newInstance(data)
        message = MessageDetailFragment.newInstance(data)
        recording = RecordingDetailFragment.newInstance(data)

        var selectedFragment : Fragment? = null
        var params = null

        if(div === "call"){
            selectedFragment = call
        }
        else if(div === "message"){
            selectedFragment = message
        }
        else if(div ==="recording"){
            selectedFragment = recording
        }

        findViewById<ImageView>(R.id.search_icon).setImageResource(android.R.color.transparent)
        findViewById<ImageView>(R.id.search_icon).isClickable = false

        // 이전 Fragment를 Stack에 담고 Fragment 띄워주기
        selectedFragment?.let {
            supportFragmentManager.beginTransaction().add(R.id.toolbar_frame_layout, it).addToBackStack(null).commit()
        }
    }

//    override fun onCallClicked(data: Array<String>) {
//        // 전화걸기
//        val phoneNumber = data.getOrElse(1) {""}
//        val intent = Intent(Intent.ACTION_CALL)
//        intent.data = Uri.parse("tel:$phoneNumber")
//        startActivity(intent)
//    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        when(item.itemId) {
            android.R.id.home -> {
                // 뒤로가기 버튼 또는 핸드폰의 뒤로가기 버튼 눌렀을 때의 동작
                onBackPressed()
                return true
            }

            // 다른 메뉴 아이템 처리
            else -> return super.onOptionsItemSelected(item)
        }
    }

    override fun onChangeRecordingAdd() {
        recordingAdd = RecordingAddFragment()
        supportFragmentManager.beginTransaction().add(R.id.toolbar_frame_layout, recordingAdd).addToBackStack(null).commit()
    }

    @SuppressLint("MissingSuperCall")
    override fun onBackPressed() {
        // Fragment의 Stack이 있을때
        if(supportFragmentManager.backStackEntryCount > 1) {
            supportFragmentManager.popBackStack()
        } else if(supportFragmentManager.backStackEntryCount == 1) {
            findViewById<ImageView>(R.id.search_icon).setImageResource(R.drawable.search_icon)
            findViewById<ImageView>(R.id.search_icon).isClickable = true
            supportFragmentManager.popBackStack()
        } else {
            // 없을때
            LogoutDialog("로그아웃", "로그아웃 하시겠습니까?")
//            super.onBackPressed() // 부모의 동작을 수행하려면 이 줄을 주석 해제하세요.
        }
    }

    fun LogoutDialog(title:String, message:String) {
        var inflater = getSystemService(Context.LAYOUT_INFLATER_SERVICE) as LayoutInflater
        var view = inflater.inflate(R.layout.toolbar_main, null)

        AlertDialog.Builder(view.context).apply {
            setTitle(title)
            setMessage(message)
            setPositiveButton("Yes", DialogInterface.OnClickListener { dialog, which ->
                Log.d(TAG, "Yes 버튼")

                // 로그인 정보 캐시 삭제
                val sharedPreferences = getSharedPreferences("SafelineLogin", Context.MODE_PRIVATE)
                val editor = sharedPreferences.edit()
                editor.clear()
                editor.apply()

                val sharedTokenPreferences = getSharedPreferences("SafelineToken", Context.MODE_PRIVATE)
                val tokenInfo = sharedTokenPreferences.edit()
                tokenInfo.clear()
                tokenInfo.apply()

                // 로그아웃 시 Service 종료
//                stopService(foregroundServiceIntent)
//                stopService(backgroundServiceIntent)


                finish()
            })
            setNegativeButton("No", DialogInterface.OnClickListener { dialog, which ->
                Log.d(TAG, "No 버튼")
                dialog.dismiss()
            })
            show()
        }
    }

    fun logOut() {
        val sharedPreferences = getSharedPreferences("SafelineLogin", Context.MODE_PRIVATE)
        val editor = sharedPreferences.edit()
        editor.clear()
        editor.apply()

        val sharedTokenPreferences = getSharedPreferences("SafelineToken", Context.MODE_PRIVATE)
        val tokenInfo = sharedTokenPreferences.edit()
        tokenInfo.clear()
        tokenInfo.apply()

        // 로그아웃 시 Service 종료
//        stopService(foregroundServiceIntent)
//        stopService(backgroundServiceIntent)

        finish()
    }

    override fun onDestroy() {
        super.onDestroy()
        finish()
    }
}
