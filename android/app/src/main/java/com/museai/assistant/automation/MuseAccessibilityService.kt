package com.museai.assistant.automation

import android.accessibilityservice.AccessibilityService
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Universal App Assistant powered by Android's official AccessibilityService API.
 * Strictly user-initiated: reads screen content, fills forms, or taps UI nodes only
 * when requested by the user through MUSE AI.
 */
class MuseAccessibilityService : AccessibilityService() {

    var activePackageName: String? = null
        private set

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            activePackageName = event.packageName?.toString()
        }
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        if (instance === this) instance = null
        super.onDestroy()
    }

    fun captureVisibleScreenSummary(maxLines: Int = 25): String {
        val root = rootInActiveWindow ?: return "No active screen window accessible."
        val items = mutableListOf<String>()
        collectText(root, items, maxLines)
        return if (items.isEmpty()) {
            "No readable text found on the current screen."
        } else {
            "Screen (${root.packageName}):\n" + items.joinToString("\n")
        }
    }

    fun clickNodeByText(target: String): Boolean {
        if (target.isBlank()) return false
        val root = rootInActiveWindow ?: return false
        val nodes = root.findAccessibilityNodeInfosByText(target)
        for (node in nodes) {
            if (clickSelfOrParent(node)) return true
        }
        return false
    }

    fun fillFieldByHint(hintOrLabel: String, value: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val candidate = findEditableNode(root, hintOrLabel.lowercase()) ?: return false
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, value)
        }
        return candidate.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }

    fun scrollScreen(forward: Boolean): Boolean {
        val root = rootInActiveWindow ?: return false
        val scrollable = findScrollableNode(root) ?: return false
        val action = if (forward) {
            AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
        } else {
            AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
        }
        return scrollable.performAction(action)
    }

    private fun collectText(node: AccessibilityNodeInfo, out: MutableList<String>, limit: Int) {
        if (out.size >= limit) return
        val label = node.text?.toString()?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: node.contentDescription?.toString()?.trim()?.takeIf { it.isNotEmpty() }
        if (label != null && out.lastOrNull() != label) {
            out.add(label)
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            collectText(child, out, limit)
        }
    }

    private fun clickSelfOrParent(node: AccessibilityNodeInfo?): Boolean {
        var current = node
        var depth = 0
        while (current != null && depth < 5) {
            if (current.isClickable) {
                return current.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            }
            current = current.parent
            depth++
        }
        return false
    }

    private fun findEditableNode(node: AccessibilityNodeInfo, hint: String): AccessibilityNodeInfo? {
        if (node.isEditable) {
            val text = "${node.hintText ?: ""} ${node.contentDescription ?: ""} ${node.text ?: ""}".lowercase()
            if (hint.isBlank() || text.contains(hint)) return node
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val found = findEditableNode(child, hint)
            if (found != null) return found
        }
        return null
    }

    private fun findScrollableNode(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        if (node.isScrollable) return node
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val found = findScrollableNode(child)
            if (found != null) return found
        }
        return null
    }

    companion object {
        @Volatile
        var instance: MuseAccessibilityService? = null
            private set
    }
}
