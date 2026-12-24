package com.lcr.twittersaver

import android.app.DownloadManager
import android.content.Context
import java.util.concurrent.ConcurrentHashMap

/** 받는 중인 파일의 진행 상황 (하단 시트 표시용, 메모리에만 있음) */
object Progress {
    enum class State { DOWNLOADING, DONE, FAILED }

    class Item(private val id: Long) {
        @Volatile var state = State.DOWNLOADING
        @Volatile var error: String? = null
        private var downloaded = 0f

        /** 0~1 */
        fun fraction(dm: DownloadManager): Float {
            if (state != State.DOWNLOADING) return 1f
            downloaded = maxOf(downloaded, query(dm))
            return downloaded
        }

        private fun query(dm: DownloadManager): Float =
            dm.query(DownloadManager.Query().setFilterById(id))?.use { c ->
                if (!c.moveToFirst()) return 0f
                val got = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
                val total = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
                if (total <= 0) 0f else (got.toFloat() / total).coerceIn(0f, 1f)
            } ?: 0f
    }

    private val items = ConcurrentHashMap<Long, Item>()

    fun add(id: Long) = Item(id).also { items[id] = it }
    fun done(id: Long) { items.remove(id)?.state = State.DONE }
    fun failed(id: Long, msg: String) {
        val item = items.remove(id) ?: return
        item.error = msg
        item.state = State.FAILED
    }

    fun manager(ctx: Context) = ctx.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
}
