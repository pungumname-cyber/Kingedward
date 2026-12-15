package com.cyberhacker.keyboard

import android.annotation.SuppressLint
import android.content.Context
import android.inputmethodservice.InputMethodService
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.ExtractedTextRequest
import android.view.inputmethod.InputMethodManager
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient

class CyberHackerIMEService : InputMethodService() {

    private var webView: WebView? = null

    override fun onEvaluateFullscreenMode(): Boolean {
        // Keep the target app/website visible above the keyboard
        return false
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreateInputView(): View {
        val root = layoutInflater.inflate(R.layout.keyboard_view, null)
        webView = root.findViewById<WebView>(R.id.keyboardWebView).apply {
            setBackgroundColor(0xFF05080D.toInt())
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.allowFileAccess = true
            webViewClient = WebViewClient()
            addJavascriptInterface(AndroidIMEBridge(), "AndroidIME")
            loadUrl("file:///android_asset/keyboard.html")
        }
        return root
    }

    private fun vibrateTick() {
        try {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                vm.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createOneShot(12, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(12)
            }
        } catch (_: Exception) {}
    }

    inner class AndroidIMEBridge {

        @JavascriptInterface
        fun commitText(text: String) {
            vibrateTick()
            currentInputConnection?.commitText(text, 1)
        }

        @JavascriptInterface
        fun commitSnippet(text: String, cursorBack: Int) {
            vibrateTick()
            val ic = currentInputConnection ?: return
            ic.commitText(text, 1)
            if (cursorBack > 0) {
                val extracted = ic.getExtractedText(ExtractedTextRequest(), 0)
                if (extracted != null) {
                    val pos = (extracted.selectionEnd - cursorBack).coerceAtLeast(0)
                    ic.setSelection(pos, pos)
                } else {
                    repeat(cursorBack) {
                        sendDownUpKeyEvents(KeyEvent.KEYCODE_DPAD_LEFT)
                    }
                }
            }
        }

        @JavascriptInterface
        fun deleteBack(count: Int) {
            vibrateTick()
            val ic = currentInputConnection ?: return
            val selected = ic.getSelectedText(0)
            if (!selected.isNullOrEmpty()) {
                ic.commitText("", 1)
            } else {
                ic.deleteSurroundingText(count, 0)
            }
        }

        @JavascriptInterface
        fun deleteWordBack() {
            vibrateTick()
            val ic = currentInputConnection ?: return
            val selected = ic.getSelectedText(0)
            if (!selected.isNullOrEmpty()) {
                ic.commitText("", 1)
                return
            }
            val before = ic.getTextBeforeCursor(64, 0)?.toString() ?: return
            if (before.isEmpty()) return
            var idx = before.length - 1
            while (idx > 0 && before[idx].isWhitespace()) idx--
            while (idx > 0 && !before[idx - 1].isWhitespace()) idx--
            val deleteCount = before.length - idx
            if (deleteCount > 0) {
                ic.deleteSurroundingText(deleteCount, 0)
            }
        }

        @JavascriptInterface
        fun deleteForward(count: Int) {
            vibrateTick()
            val ic = currentInputConnection ?: return
            val selected = ic.getSelectedText(0)
            if (!selected.isNullOrEmpty()) {
                ic.commitText("", 1)
            } else {
                ic.deleteSurroundingText(0, count)
            }
        }

        @JavascriptInterface
        fun deleteWordForward() {
            vibrateTick()
            val ic = currentInputConnection ?: return
            val after = ic.getTextAfterCursor(64, 0)?.toString() ?: return
            if (after.isEmpty()) return
            var idx = 0
            while (idx < after.length && !after[idx].isWhitespace()) idx++
            while (idx < after.length && after[idx].isWhitespace()) idx++
            if (idx > 0) {
                ic.deleteSurroundingText(0, idx)
            }
        }

        @JavascriptInterface
        fun sendKey(keyCode: Int) {
            vibrateTick()
            sendDownUpKeyEvents(keyCode)
        }

        @JavascriptInterface
        fun sendKeyWithMeta(keyCode: Int, metaState: Int) {
            vibrateTick()
            val ic = currentInputConnection ?: return
            val now = System.currentTimeMillis()
            ic.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0, metaState))
            ic.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0, metaState))
        }

        @JavascriptInterface
        fun performContextAction(action: String) {
            vibrateTick()
            val ic = currentInputConnection ?: return
            val id = when (action) {
                "selectAll" -> android.R.id.selectAll
                "copy" -> android.R.id.copy
                "cut" -> android.R.id.cut
                "paste" -> android.R.id.paste
                "undo" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) android.R.id.undo else return
                "redo" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) android.R.id.redo else return
                else -> return
            }
            ic.performContextMenuAction(id)
        }

        @JavascriptInterface
        fun duplicateLine() {
            vibrateTick()
            val ic = currentInputConnection ?: return
            val before = ic.getTextBeforeCursor(200, 0)?.toString() ?: ""
            val after = ic.getTextAfterCursor(200, 0)?.toString() ?: ""
            val lineStartOffset = before.lastIndexOf('\n')
            val leftPart = if (lineStartOffset == -1) before else before.substring(lineStartOffset + 1)
            val lineEndOffset = after.indexOf('\n')
            val rightPart = if (lineEndOffset == -1) after else after.substring(0, lineEndOffset)
            val fullLine = leftPart + rightPart
            if (rightPart.isNotEmpty()) {
                repeat(rightPart.length) { sendDownUpKeyEvents(KeyEvent.KEYCODE_DPAD_RIGHT) }
            }
            ic.commitText("\n" + fullLine, 1)
        }

        @JavascriptInterface
        fun toggleLineComment() {
            vibrateTick()
            val ic = currentInputConnection ?: return
            val before = ic.getTextBeforeCursor(200, 0)?.toString() ?: ""
            val lineStartOffset = before.lastIndexOf('\n')
            val leftPart = if (lineStartOffset == -1) before else before.substring(lineStartOffset + 1)
            if (leftPart.startsWith("// ")) {
                repeat(leftPart.length) { sendDownUpKeyEvents(KeyEvent.KEYCODE_DPAD_LEFT) }
                ic.deleteSurroundingText(0, 3)
            } else {
                repeat(leftPart.length) { sendDownUpKeyEvents(KeyEvent.KEYCODE_DPAD_LEFT) }
                ic.commitText("// ", 1)
                repeat(leftPart.length) { sendDownUpKeyEvents(KeyEvent.KEYCODE_DPAD_RIGHT) }
            }
        }

        @JavascriptInterface
        fun toggleSelectionCase() {
            vibrateTick()
            val ic = currentInputConnection ?: return
            val selected = ic.getSelectedText(0)?.toString() ?: return
            if (selected.isEmpty()) return
            val toggled = if (selected == selected.uppercase()) selected.lowercase() else selected.uppercase()
            ic.commitText(toggled, 1)
        }

        @JavascriptInterface
        fun wrapSelection(openStr: String, closeStr: String) {
            vibrateTick()
            val ic = currentInputConnection ?: return
            val selected = ic.getSelectedText(0)?.toString()
            if (!selected.isNullOrEmpty()) {
                ic.commitText(openStr + selected + closeStr, 1)
            } else {
                commitSnippet(openStr + closeStr, closeStr.length)
            }
        }

        @JavascriptInterface
        fun unindentLine() {
            vibrateTick()
            val ic = currentInputConnection ?: return
            val before = ic.getTextBeforeCursor(200, 0)?.toString() ?: ""
            val lineStartOffset = before.lastIndexOf('\n')
            val leftPart = if (lineStartOffset == -1) before else before.substring(lineStartOffset + 1)
            if (leftPart.startsWith("  ")) {
                repeat(leftPart.length) { sendDownUpKeyEvents(KeyEvent.KEYCODE_DPAD_LEFT) }
                ic.deleteSurroundingText(0, 2)
                repeat((leftPart.length - 2).coerceAtLeast(0)) { sendDownUpKeyEvents(KeyEvent.KEYCODE_DPAD_RIGHT) }
            } else if (leftPart.startsWith("\t")) {
                repeat(leftPart.length) { sendDownUpKeyEvents(KeyEvent.KEYCODE_DPAD_LEFT) }
                ic.deleteSurroundingText(0, 1)
                repeat((leftPart.length - 1).coerceAtLeast(0)) { sendDownUpKeyEvents(KeyEvent.KEYCODE_DPAD_RIGHT) }
            }
        }

        @JavascriptInterface
        fun hideKeyboard() {
            requestHideSelf(0)
        }

        @JavascriptInterface
        fun switchKeyboard() {
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            imm.showInputMethodPicker()
        }
    }
}
