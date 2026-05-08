package com.example.safeline.custom

import android.content.Context
import android.util.AttributeSet
import android.view.MotionEvent
import com.google.android.material.textfield.TextInputEditText

/*
* 스크롤뷰 내부에 있는 EditText도 스크롤이 가능하게 하기 위한 클래스
*
* onTouchEvent 메소드를 오버라이드해서 EditText에 대한 터치에 한에서 부모(스크롤뷰)의 Touch Event를 가로채오도록(Intercept) 구현
* */
class CustomEditText : TextInputEditText {
    constructor(context: Context) : super(context)
    constructor(context: Context, attrs: AttributeSet) : super(context, attrs)
    constructor(context: Context, attrs: AttributeSet, defStyleAttr: Int) : super(context, attrs, defStyleAttr)

    override fun onTouchEvent(event: MotionEvent): Boolean {
        super.onTouchEvent(event)
        parent.requestDisallowInterceptTouchEvent(true)

        when (event.action and MotionEvent.ACTION_MASK) {
            MotionEvent.ACTION_UP -> {
                parent.requestDisallowInterceptTouchEvent(false)
                performClick()
            }
        }
        return true
    }
}