package com.ansh.alya

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.graphics.Path
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class MayaAccessibilityService : AccessibilityService() {

    companion object {
        var instance: MayaAccessibilityService? = null
        var currentPackage: String = ""
        var latestScreenSummary: String = ""
    }

    private val handler = Handler(Looper.getMainLooper())

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val pkg = event?.packageName?.toString() ?: return
        if (pkg == packageName || pkg.contains("systemui")) return
        currentPackage = pkg
        latestScreenSummary = captureScreenText()
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        super.onDestroy()
        instance = null
    }

    fun captureScreenText(): String {
        val root = rootInActiveWindow ?: return ""
        val sb = StringBuilder()
        collectText(root, sb, 0)
        val appLabel = currentPackage.substringAfterLast(".")
        return "Active App: $appLabel | Visible Text: ${sb.toString().take(450)}"
    }

    private fun collectText(node: AccessibilityNodeInfo?, sb: StringBuilder, depth: Int) {
        if (node == null || depth > 12 || sb.length > 500) return
        val txt = node.text?.toString()?.trim()
        if (!txt.isNullOrEmpty() && txt.length > 1) {
            sb.append(txt).append(" | ")
        }
        for (i in 0 until node.childCount) {
            collectText(node.getChild(i), sb, depth + 1)
        }
    }

    fun executeAction(
        action: String,
        target: String,
        extra: String,
        onTaskCompleteReturn: () -> Unit
    ) {
        // Trigger Rainbow Edge Border while performing task
        FloatingOrbService.setRainbowBorderActive(this, true)

        when (action.uppercase()) {
            "OPEN_APP" -> {
                val launched = launchAppByName(target)
                handler.postDelayed({
                    FloatingOrbService.setRainbowBorderActive(this, false)
                    if (!launched) onTaskCompleteReturn()
                }, 4000)
            }

            "WHATSAPP_SEND" -> {
                launchAppByName("WhatsApp")
                handler.postDelayed({
                    clickNodeByTextOrDesc("Search")
                    handler.postDelayed({
                        typeIntoFocusedField(target)
                        handler.postDelayed({
                            clickNodeByTextOrDesc(target)
                            handler.postDelayed({
                                typeIntoFocusedField(extra)
                                handler.postDelayed({
                                    clickNodeByTextOrDesc("Send")
                                    handler.postDelayed({
                                        FloatingOrbService.setRainbowBorderActive(this, false)
                                        onTaskCompleteReturn()
                                    }, 1500)
                                }, 900)
                            }, 1200)
                        }, 1500)
                    }, 1000)
                }, 1800)
            }

            "CLICK_TEXT" -> {
                clickNodeByTextOrDesc(target)
                handler.postDelayed({
                    FloatingOrbService.setRainbowBorderActive(this, false)
                    onTaskCompleteReturn()
                }, 1500)
            }

            "SCROLL_DOWN" -> {
                performSwipe(540f, 1650f, 540f, 550f)
                handler.postDelayed({
                    FloatingOrbService.setRainbowBorderActive(this, false)
                }, 1200)
            }

            "SCROLL_UP" -> {
                performSwipe(540f, 650f, 540f, 1750f)
                handler.postDelayed({
                    FloatingOrbService.setRainbowBorderActive(this, false)
                }, 1200)
            }

            "BACK" -> {
                performGlobalAction(GLOBAL_ACTION_BACK)
                handler.postDelayed({
                    FloatingOrbService.setRainbowBorderActive(this, false)
                }, 1000)
            }

            "HOME" -> {
                performGlobalAction(GLOBAL_ACTION_HOME)
                handler.postDelayed({
                    FloatingOrbService.setRainbowBorderActive(this, false)
                }, 1000)
            }

            else -> {
                FloatingOrbService.setRainbowBorderActive(this, false)
            }
        }
    }

    private fun launchAppByName(appName: String): Boolean {
        val pm = packageManager
        val intent = Intent(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) }
        val apps = pm.queryIntentActivities(intent, 0)
        val match = apps.firstOrNull {
            it.loadLabel(pm).toString().contains(appName, ignoreCase = true)
        } ?: return false
        val launchIntent = pm.getLaunchIntentForPackage(match.activityInfo.packageName) ?: return false
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        startActivity(launchIntent)
        return true
    }

    private fun clickNodeByTextOrDesc(query: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val list = root.findAccessibilityNodeInfosByText(query)
        for (node in list) {
            var curr: AccessibilityNodeInfo? = node
            while (curr != null) {
                if (curr.isClickable) {
                    return curr.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                }
                curr = curr.parent
            }
        }
        return false
    }

    private fun typeIntoFocusedField(text: String) {
        val root = rootInActiveWindow ?: return
        val focused = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) ?: findEditable(root) ?: return
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        focused.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }

    private fun findEditable(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (node == null) return null
        if (node.isEditable) return node
        for (i in 0 until node.childCount) {
            val res = findEditable(node.getChild(i))
            if (res != null) return res
        }
        return null
    }

    private fun performSwipe(x1: Float, y1: Float, x2: Float, y2: Float) {
        val path = Path().apply {
            moveTo(x1, y1)
            lineTo(x2, y2)
        }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, 320))
            .build()
        dispatchGesture(gesture, null, null)
    }
}
