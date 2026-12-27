package com.casper.app.accessibility

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class CasperScreenReaderService : AccessibilityService() {
    companion object {
        const val ACTION_SCREEN_TEXT = "com.casper.app.SCREEN_TEXT"
        const val EXTRA_SCREEN_TEXT = "screen_text"
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val root = rootInActiveWindow ?: return
        val text = collectText(root).distinct().joinToString("\n").take(12000)
        if (text.isBlank()) return
        sendBroadcast(
            Intent(ACTION_SCREEN_TEXT).apply {
                putExtra(EXTRA_SCREEN_TEXT, text)
            }
        )
    }

    override fun onInterrupt() = Unit

    private fun collectText(node: AccessibilityNodeInfo): List<String> {
        val result = mutableListOf<String>()
        if (node.isPassword) return result
        node.text?.takeIf { it.isNotBlank() }?.let { result.add(it.toString()) }
        node.contentDescription?.takeIf { it.isNotBlank() }?.let { result.add(it.toString()) }
        for (index in 0 until node.childCount) {
            node.getChild(index)?.let { child ->
                result.addAll(collectText(child))
                child.recycle()
            }
        }
        return result
    }
}
