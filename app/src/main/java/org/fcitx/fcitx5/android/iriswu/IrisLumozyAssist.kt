/*
 * SPDX-License-Identifier: LGPL-2.1-or-later
 * SPDX-FileCopyrightText: Copyright 2026 SiqYin
 */
package org.fcitx.fcitx5.android.iriswu

import android.text.InputType
import android.view.inputmethod.EditorInfo
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.fcitx.fcitx5.android.input.FcitxInputMethodService
import org.fcitx.fcitx5.android.input.keyboard.TextKeyboard

/**
 * 吴语拼音文（wugniu_lumozy）宿主层智能辅助控制器。
 *
 * 将句首自动大写、词汇间自动空格、误按空格自动纠错（Gboard 式短时右闪后回弹）、
 * 标点前自动回吃空格从 Rime Lua 方案剥离到输入法宿主本身实现，使其能直接驱动
 * 虚拟键盘大小写状态并读取真实编辑器上下文，同时受 App 内独立开关实时控制。
 */
class IrisLumozyAssist(
    private val service: FcitxInputMethodService
) {
    private var settings: IrisWuSettings = IrisWuSettingsStore.load()

    private var autoSpaceActive: Boolean = false
    private var autoSpaceCursorPos: Int = -1
    private var smartSpaceConsumed: Boolean = false

    private var pendingFlashSpaceActive: Boolean = false
    private var flashTargetPos: Int = -1
    private var pendingFlashJob: Job? = null

    private var autoCapDismissedAtPos: Int = -1
    private var pendingPunctDuringCompose: Boolean = false

    fun reloadSettings() {
        settings = IrisWuSettingsStore.load()
        if (!settings.lumozyAutoSpace) {
            autoSpaceActive = false
            autoSpaceCursorPos = -1
        }
        if (!settings.lumozySmartSpaceFix) {
            flushPendingSpaceRollback()
        }
        if (!settings.lumozyAutoCap) {
            autoCapDismissedAtPos = -1
            service.setKeyboardAutoCaps(false)
        }
    }

    fun isActive(): Boolean =
        service.isLumozyActive && isSmartEditingAllowed(service.currentInputEditorInfo)

    fun resetSessionState() {
        flushPendingSpaceRollback()
        autoSpaceActive = false
        autoSpaceCursorPos = -1
        smartSpaceConsumed = false
        autoCapDismissedAtPos = -1
        pendingPunctDuringCompose = false
    }

    fun onWordInputStarted() {
        flushPendingSpaceRollback()
        autoSpaceActive = false
        autoSpaceCursorPos = -1
        smartSpaceConsumed = false
        autoCapDismissedAtPos = -1
    }

    fun markPendingPunctDuringCompose() {
        pendingPunctDuringCompose = true
    }

    fun onManualCapsChanged(capsState: TextKeyboard.CapsState, wasAutoApplied: Boolean) {
        if (wasAutoApplied && capsState == TextKeyboard.CapsState.None) {
            autoCapDismissedAtPos = service.currentInputSelection.start
        } else {
            autoCapDismissedAtPos = -1
        }
    }

    fun refreshAutoCap() {
        if (!isActive() || !settings.lumozyAutoCap) {
            service.setKeyboardAutoCaps(false)
            return
        }
        if (!service.isComposingEmpty) {
            if (service.isComposingSoleApostrophe) {
                val sel = service.currentInputSelection
                if (sel.isEmpty() && !(autoCapDismissedAtPos >= 0 && autoCapDismissedAtPos == sel.start)) {
                    val before = service.currentInputConnection?.getTextBeforeCursor(64, 0)
                    val shouldCap = if (before != null) isSentenceStart(before) else (sel.start == 0)
                    service.setKeyboardAutoCaps(shouldCap)
                }
            }
            return
        }
        val sel = service.currentInputSelection
        if (sel.isNotEmpty()) {
            service.setKeyboardAutoCaps(false)
            return
        }
        if (autoCapDismissedAtPos >= 0 && autoCapDismissedAtPos == sel.start) {
            return
        }
        val before = service.currentInputConnection?.getTextBeforeCursor(64, 0)
        val shouldCap = if (before != null) isSentenceStart(before) else (sel.start == 0)
        service.setKeyboardAutoCaps(shouldCap)
    }

    fun flushPendingSpaceRollback() {
        if (!pendingFlashSpaceActive) return
        pendingFlashJob?.cancel()
        pendingFlashJob = null
        pendingFlashSpaceActive = false
        flashTargetPos = -1
        val before = service.currentInputConnection?.getTextBeforeCursor(2, 0)?.toString()
        if (before == "  ") {
            service.deleteOneCharBeforeCursorForAssist()
        }
    }

    fun onIdleSpacePressed(): Boolean {
        if (!isActive()) return false

        // 在 75ms 右闪纠错窗口内再次按空格：保留这第 2 个真实空格，取消回弹
        if (pendingFlashSpaceActive) {
            pendingFlashJob?.cancel()
            pendingFlashJob = null
            pendingFlashSpaceActive = false
            flashTargetPos = -1
            autoSpaceActive = false
            autoSpaceCursorPos = -1
            smartSpaceConsumed = true
            refreshAutoCap()
            return true
        }

        // 词汇自动空格后的第 1 次误按空格：先短促右闪一个空格，再迅速回弹原位
        if (settings.lumozySmartSpaceFix && autoSpaceActive && !smartSpaceConsumed) {
            val before = service.currentInputConnection?.getTextBeforeCursor(1, 0)?.toString()
            if (before == " ") {
                autoSpaceActive = false
                autoSpaceCursorPos = -1
                smartSpaceConsumed = true
                pendingFlashSpaceActive = true
                service.insertRawSpaceForFlash()
                flashTargetPos = service.currentInputSelection.start
                pendingFlashJob = service.lifecycleScope.launch {
                    delay(FLASH_SPACE_ROLLBACK_DELAY_MS)
                    rollbackFlashSpace()
                }
                return true
            }
        }

        autoSpaceActive = false
        autoSpaceCursorPos = -1
        return false
    }

    private fun rollbackFlashSpace() {
        if (!pendingFlashSpaceActive) return
        pendingFlashJob = null
        pendingFlashSpaceActive = false
        flashTargetPos = -1
        val before = service.currentInputConnection?.getTextBeforeCursor(2, 0)?.toString()
        if (before == "  ") {
            service.deleteOneCharBeforeCursorForAssist()
        }
        refreshAutoCap()
    }

    fun handleCommitString(text: String, cursor: Int): Boolean {
        if (!isActive()) return false
        flushPendingSpaceRollback()
        val suppressAutoSpaceForPunct = pendingPunctDuringCompose
        pendingPunctDuringCompose = false

        val ic = service.currentInputConnection
        val textAfter = ic?.getTextAfterCursor(1, 0)?.toString().orEmpty()
        val shouldAutoSpace = settings.lumozyAutoSpace &&
            !suppressAutoSpaceForPunct &&
            cursor == -1 &&
            isLumozyWordCommit(text) &&
            !(textAfter.startsWith(" ") || textAfter.startsWith("\t"))

        if (shouldAutoSpace) {
            service.commitTextRaw("$text ", -1)
            autoSpaceActive = true
            smartSpaceConsumed = false
            autoSpaceCursorPos = service.currentInputSelection.start
            autoCapDismissedAtPos = -1
        } else {
            service.commitTextRaw(text, cursor)
            autoSpaceActive = false
            smartSpaceConsumed = false
            autoSpaceCursorPos = -1
            autoCapDismissedAtPos = -1
        }
        refreshAutoCap()
        return true
    }

    fun handleIdlePunctuation(ch: Char): Boolean {
        if (!isActive()) return false
        flushPendingSpaceRollback()
        if (ch == '\'') return false

        val ic = service.currentInputConnection ?: return false
        val textBefore = ic.getTextBeforeCursor(32, 0)?.toString().orEmpty()
        val isClosingQuote = (ch == '"') && (textBefore.count { it == '"' } % 2 == 1)
        val eatCandidate = isClosingQuote || ch in EAT_SPACE_BEFORE_PUNCTS

        val shouldEatSpace = settings.lumozyPunctEatSpace &&
            eatCandidate &&
            ((autoSpaceActive && textBefore.endsWith(" ")) ||
                (textBefore.length >= 2 && textBefore.last() == ' ' && !textBefore[textBefore.length - 2].isWhitespace()))

        val charBeforePunct = if (shouldEatSpace && textBefore.length >= 2) {
            textBefore[textBefore.length - 2]
        } else {
            textBefore.lastOrNull()
        }

        val textAfter = ic.getTextAfterCursor(1, 0)?.toString().orEmpty()
        val shouldAutoSpaceAfter = settings.lumozyAutoSpace &&
            (isClosingQuote || ch in AUTO_SPACE_AFTER_PUNCTS) &&
            !(ch in DECIMAL_OR_TIME_PUNCTS && charBeforePunct?.isDigit() == true) &&
            !(textAfter.startsWith(" ") || textAfter.startsWith("\t") || textAfter.startsWith("\n"))

        if (!shouldEatSpace && !shouldAutoSpaceAfter) {
            autoSpaceActive = false
            smartSpaceConsumed = false
            autoSpaceCursorPos = -1
            autoCapDismissedAtPos = -1
            service.commitTextRaw(ch.toString())
            refreshAutoCap()
            return true
        }

        val commitPayload = if (shouldAutoSpaceAfter) "$ch " else ch.toString()
        service.commitPunctWithOptionalSpaceEdit(deleteBefore = shouldEatSpace, text = commitPayload)

        autoSpaceActive = shouldAutoSpaceAfter
        smartSpaceConsumed = false
        autoSpaceCursorPos = if (shouldAutoSpaceAfter) service.currentInputSelection.start else -1
        autoCapDismissedAtPos = -1
        refreshAutoCap()
        return true
    }

    fun onBeforeReturnKey() {
        flushPendingSpaceRollback()
        if (isActive() && autoSpaceActive && service.isComposingEmpty) {
            val before = service.currentInputConnection?.getTextBeforeCursor(1, 0)?.toString()
            if (before == " ") {
                service.deleteOneCharBeforeCursorForAssist()
            }
        }
        autoSpaceActive = false
        smartSpaceConsumed = false
        autoSpaceCursorPos = -1
        autoCapDismissedAtPos = -1
    }

    fun onBeforeBackspaceKey() {
        flushPendingSpaceRollback()
        autoSpaceActive = false
        smartSpaceConsumed = false
        autoSpaceCursorPos = -1
        autoCapDismissedAtPos = -1
    }

    fun onSelectionUpdated(newSelStart: Int, newSelEnd: Int) {
        if (pendingFlashSpaceActive && newSelStart == flashTargetPos && newSelStart == newSelEnd) {
            return
        }
        if (pendingFlashSpaceActive) {
            flushPendingSpaceRollback()
        }
        if (autoSpaceActive &&
            (newSelStart != newSelEnd ||
                (autoSpaceCursorPos >= 0 && newSelStart >= 0 && newSelStart != autoSpaceCursorPos))
        ) {
            autoSpaceActive = false
            smartSpaceConsumed = false
            autoSpaceCursorPos = -1
        }
        if (autoCapDismissedAtPos >= 0 && newSelStart != autoCapDismissedAtPos) {
            autoCapDismissedAtPos = -1
        }
        refreshAutoCap()
    }

    companion object {
        private const val FLASH_SPACE_ROLLBACK_DELAY_MS = 75L

        private val EAT_SPACE_BEFORE_PUNCTS = setOf(
            ',', '.', ';', ':', '!', '?', ')', ']', '}', '…', '%', '‰',
            '，', '。', '；', '：', '！', '？', '、', '）', '】', '》', '」', '』', '’', '”'
        )

        private val AUTO_SPACE_AFTER_PUNCTS = setOf(
            ',', '.', ';', ':', '!', '?', ')', ']', '}'
        )

        private val DECIMAL_OR_TIME_PUNCTS = setOf('.', ',', ':')

        private val OPENING_WRAPPERS = setOf(
            '\'', '"', '“', '‘', '(', '[', '{', '「', '『', '《', '（'
        )

        private val CLOSING_WRAPPERS = setOf(
            '"', '”', '’', ')', ']', '}', '」', '』', '》', '）'
        )

        private val SENTENCE_END_PUNCTS = setOf(
            '.', '!', '?', '。', '！', '？', '…'
        )

        fun isSmartEditingAllowed(info: EditorInfo?): Boolean {
            if (info == null) return false
            val inputClass = info.inputType and InputType.TYPE_MASK_CLASS
            if (inputClass != InputType.TYPE_CLASS_TEXT) return false
            val variation = info.inputType and InputType.TYPE_MASK_VARIATION
            return when (variation) {
                InputType.TYPE_TEXT_VARIATION_PASSWORD,
                InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD,
                InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD,
                InputType.TYPE_TEXT_VARIATION_URI,
                InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS,
                InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS,
                InputType.TYPE_TEXT_VARIATION_FILTER,
                InputType.TYPE_TEXT_VARIATION_PHONETIC -> false
                else -> true
            }
        }

        fun isLumozyWordCommit(text: String): Boolean {
            if (text.isEmpty()) return false
            val last = text.last()
            return last in 'a'..'z' || last in 'A'..'Z'
        }

        fun isSentenceStart(textBefore: CharSequence?): Boolean {
            if (textBefore == null) return false
            if (textBefore.isEmpty()) return true

            var idx = textBefore.length - 1
            while (idx >= 0 && textBefore[idx] in OPENING_WRAPPERS) {
                idx--
            }
            if (idx < 0) return true
            if (textBefore[idx] == '\n' || textBefore[idx] == '\r') return true

            var spaceCount = 0
            while (idx >= 0 && (textBefore[idx] == ' ' || textBefore[idx] == '\t' || textBefore[idx] == '\u00A0')) {
                spaceCount++
                idx--
            }
            if (spaceCount == 0) return false
            if (idx < 0) return true
            if (textBefore[idx] == '\n' || textBefore[idx] == '\r') return true

            while (idx >= 0 && textBefore[idx] in CLOSING_WRAPPERS) {
                idx--
            }
            return idx >= 0 && textBefore[idx] in SENTENCE_END_PUNCTS
        }
    }
}
