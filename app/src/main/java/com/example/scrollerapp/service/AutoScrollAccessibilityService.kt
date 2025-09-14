package com.example.scrollerapp.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class AutoScrollAccessibilityService : AccessibilityService() {

    private val handler = Handler(Looper.getMainLooper())
    private var runnable: Runnable? = null
    private var intervalMs: Long = 30_000L // default 30s

    companion object {
        private const val TAG = "AutoScrollService"
        @Volatile
        var instance: AutoScrollAccessibilityService? = null
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        Log.d(TAG, "Accessibility Service connected")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Not used
    }

    override fun onInterrupt() {
        stopScrolling()
        Log.d(TAG, "Service interrupted, scrolling stopped")
    }

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        instance = null
        stopScrolling()
        Log.d(TAG, "Service unbound, scrolling stopped")
        return super.onUnbind(intent)
    }

    fun startScrolling(interval: Long) {
        stopScrolling()
        intervalMs = interval
        runnable = object : Runnable {
            override fun run() {
                performScroll()
                handler.postDelayed(this, intervalMs)
            }
        }
        handler.post(runnable!!)
        Log.d(TAG, "Started scrolling every $intervalMs ms")
    }

    fun stopScrolling() {
        runnable?.let { handler.removeCallbacks(it) }
        runnable = null
        Log.d(TAG, "Stopped scrolling")
    }

    private fun performScroll() {
        val root: AccessibilityNodeInfo = rootInActiveWindow ?: run {
            Log.w(TAG, "No active window root, cannot scroll")
            return
        }

        // Try to find a scrollable node first
        val scrollableNode = findScrollableNode(root)

        if (scrollableNode != null) {
            val success = scrollableNode.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)
            if (success) {
                Log.d(TAG, "Performed scroll forward on ${scrollableNode.className}")
                return
            } else {
                Log.w(TAG, "Scroll action failed on ${scrollableNode.className}, falling back to swipe gesture")
            }
        } else {
            Log.w(TAG, "No scrollable node found, performing swipe gesture")
        }

        // Fallback: perform swipe gesture
        performSwipeGesture()
    }

    private fun performSwipeGesture() {
        val metrics = resources.displayMetrics
        val width = metrics.widthPixels
        val height = metrics.heightPixels

        val startX = (width / 2).toFloat()
        val startY = (height * 0.8f) // bottom-ish
        val endY = (height * 0.2f)   // top-ish

        val path = Path().apply {
            moveTo(startX, startY)
            lineTo(startX, endY)
        }

        val stroke = GestureDescription.StrokeDescription(path, 0, 500)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()

        dispatchGesture(gesture, object : GestureResultCallback() {
            override fun onCompleted(gestureDescription: GestureDescription) {
                super.onCompleted(gestureDescription)
                Log.d(TAG, "Swipe gesture completed")
            }

            override fun onCancelled(gestureDescription: GestureDescription) {
                super.onCancelled(gestureDescription)
                Log.w(TAG, "Swipe gesture cancelled")
            }
        }, null)
    }

    private fun findScrollableNode(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (node == null) return null
        if (node.isScrollable) return node

        for (i in 0 until node.childCount) {
            val result = findScrollableNode(node.getChild(i))
            if (result != null) return result
        }
        return null
    }
}
