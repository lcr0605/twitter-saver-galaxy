package com.lcr.twittersaver

import android.app.Activity
import android.content.ClipboardManager
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.TextView

class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        val input = findViewById<EditText>(R.id.urlInput)
        val error = findViewById<TextView>(R.id.urlError)
        val go = findViewById<Button>(R.id.goBtn)
        input.setOnEditorActionListener { _, _, _ -> go.performClick(); true }
        go.setOnClickListener {
            val text = input.text.toString()
            if (TweetApi.parse(text) == null) {
                error.text = if (text.isBlank()) "링크를 먼저 붙여넣어 주세요" else "트윗 링크가 아니에요"
                error.visibility = View.VISIBLE
                return@setOnClickListener
            }
            error.visibility = View.GONE
            startActivity(Intent(this, ShareActivity::class.java)
                .setAction(Intent.ACTION_SEND).setType("text/plain")
                .putExtra(Intent.EXTRA_TEXT, text))
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        // 클립보드에 트윗 링크가 있으면 자동으로 채워줌 (포커스 있을 때만 읽기 가능)
        if (!hasFocus) return
        val input = findViewById<EditText>(R.id.urlInput)
        if (input.text.isNotEmpty()) return
        val cm = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
        val clip = cm.primaryClip?.getItemAt(0)?.coerceToText(this)?.toString() ?: return
        if (TweetApi.parse(clip) != null) input.setText(clip)
    }
}
