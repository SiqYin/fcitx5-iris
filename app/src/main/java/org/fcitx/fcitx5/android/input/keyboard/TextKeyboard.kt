/*
 * SPDX-License-Identifier: LGPL-2.1-or-later
 * SPDX-FileCopyrightText: Copyright 2021-2026 Fcitx5 for Android Contributors
 */
package org.fcitx.fcitx5.android.input.keyboard

import android.annotation.SuppressLint
import android.content.Context
import android.view.View
import androidx.annotation.Keep
import androidx.core.view.allViews
import org.fcitx.fcitx5.android.R
import org.fcitx.fcitx5.android.core.InputMethodEntry
import org.fcitx.fcitx5.android.core.KeyState
import org.fcitx.fcitx5.android.core.KeyStates
import org.fcitx.fcitx5.android.data.prefs.AppPrefs
import org.fcitx.fcitx5.android.data.prefs.ManagedPreference
import org.fcitx.fcitx5.android.data.theme.Theme
import org.fcitx.fcitx5.android.input.popup.PopupAction
import org.fcitx.fcitx5.android.iriswu.IrisWuSettingsStore
import splitties.views.imageResource

@SuppressLint("ViewConstructor")
class TextKeyboard(
    context: Context,
    theme: Theme,
    private val dedicatedApostrophe: Boolean = IrisWuSettingsStore.load().dedicatedApostropheKey,
    private val keyboardLayoutIndex: Int = IrisWuSettingsStore.load().keyboardLayoutIndex
) : BaseKeyboard(context, theme, buildLayout(dedicatedApostrophe, keyboardLayoutIndex)) {

    enum class CapsState { None, Once, Lock }

    companion object {
        const val Name = "Text"

        private val KEEP_CAPS_ON_CHAR = setOf("'", "(", "[", "{", "\"", "“", "‘")

        fun buildLayout(
            dedicatedApostrophe: Boolean,
            keyboardLayoutIndex: Int = 0
        ): List<List<KeyDef>> {
            // 0 = 推荐布局（逗号移到空格与句号之间），1 = 小企鹅默认布局
            val recommended = keyboardLayoutIndex == 0
            val row4 = buildList {
                add(LayoutSwitchKey("?123", ""))
                if (!recommended) {
                    add(CommaKey(0.1f, KeyDef.Appearance.Variant.Alternative))
                }
                add(LanguageKey())
                if (dedicatedApostrophe) {
                    add(ApostropheKey(0.1f, KeyDef.Appearance.Variant.Alternative))
                }
                add(SpaceKey())
                if (recommended) {
                    add(CommaKey(0.1f, KeyDef.Appearance.Variant.Alternative))
                }
                add(SymbolKey(".", 0.1f, KeyDef.Appearance.Variant.Alternative))
                add(ReturnKey())
            }
            return listOf(
                listOf(
                    AlphabetKey("Q", "1"),
                    AlphabetKey("W", "2"),
                    AlphabetKey("E", "3"),
                    AlphabetKey("R", "4"),
                    AlphabetKey("T", "5"),
                    AlphabetKey("Y", "6"),
                    AlphabetKey("U", "7"),
                    AlphabetKey("I", "8"),
                    AlphabetKey("O", "9"),
                    AlphabetKey("P", "0")
                ),
                listOf(
                    AlphabetKey("A", "@"),
                    AlphabetKey("S", "*"),
                    AlphabetKey("D", "+"),
                    AlphabetKey("F", "-"),
                    AlphabetKey("G", "="),
                    AlphabetKey("H", "/"),
                    AlphabetKey("J", "#"),
                    AlphabetKey("K", "("),
                    AlphabetKey("L", ")")
                ),
                listOf(
                    CapsKey(),
                    AlphabetKey("Z", if (dedicatedApostrophe) "`" else "'"),
                    AlphabetKey("X", ":"),
                    AlphabetKey("C", "\""),
                    AlphabetKey("V", "?"),
                    AlphabetKey("B", "!"),
                    AlphabetKey("N", "~"),
                    AlphabetKey("M", "\\"),
                    BackspaceKey()
                ),
                row4
            )
        }

        val Layout: List<List<KeyDef>> = buildLayout(true)
    }

    val caps: ImageKeyView by lazy { findViewById(R.id.button_caps) }
    val backspace: ImageKeyView by lazy { findViewById(R.id.button_backspace) }
    val quickphrase: ImageKeyView by lazy { findViewById(R.id.button_quickphrase) }
    val lang: ImageKeyView by lazy { findViewById(R.id.button_lang) }
    val space: TextKeyView by lazy { findViewById(R.id.button_space) }
    val `return`: ImageKeyView by lazy { findViewById(R.id.button_return) }

    private val showLangSwitchKey = AppPrefs.getInstance().keyboard.showLangSwitchKey

    @Keep
    private val showLangSwitchKeyListener = ManagedPreference.OnChangeListener<Boolean> { _, v ->
        updateLangSwitchKey(v)
    }

    private val keepLettersUppercase by AppPrefs.getInstance().keyboard.keepLettersUppercase

    init {
        updateLangSwitchKey(showLangSwitchKey.getValue())
        showLangSwitchKey.registerOnChangeListener(showLangSwitchKeyListener)
    }

    private val textKeys: List<TextKeyView> by lazy {
        allViews.filterIsInstance(TextKeyView::class.java).toList()
    }

    private var capsState: CapsState = CapsState.None
    private var capsStateAutoApplied: Boolean = false

    var onManualCapsChangeListener: ((CapsState, Boolean) -> Unit)? = null
    var onAttachOrImeUpdateListener: (() -> Unit)? = null

    fun setAutoCaps(enable: Boolean) {
        if (capsState == CapsState.Lock) return
        if (enable && capsState == CapsState.None) {
            capsState = CapsState.Once
            capsStateAutoApplied = true
            updateCapsButtonIcon()
            updateAlphabetKeys()
        } else if (!enable && capsState == CapsState.Once && capsStateAutoApplied) {
            capsState = CapsState.None
            capsStateAutoApplied = false
            updateCapsButtonIcon()
            updateAlphabetKeys()
        }
    }

    private fun transformAlphabet(c: String): String {
        return when (capsState) {
            CapsState.None -> c.lowercase()
            else -> c.uppercase()
        }
    }

    private var punctuationMapping: Map<String, String> = mapOf()
    private fun transformPunctuation(p: String) = punctuationMapping.getOrDefault(p, p)

    override fun onAction(action: KeyAction, source: KeyActionListener.Source) {
        var transformed = action
        when (action) {
            is KeyAction.FcitxKeyAction -> when (source) {
                KeyActionListener.Source.Keyboard -> {
                    val isLetter = action.act.length == 1 && action.act[0].isLetter()
                    if (isLetter) {
                        when (capsState) {
                            CapsState.None -> {
                                transformed = action.copy(act = action.act.lowercase())
                            }
                            CapsState.Once -> {
                                transformed = action.copy(
                                    act = action.act.uppercase(),
                                    states = KeyStates(KeyState.Virtual, KeyState.Shift)
                                )
                                capsStateAutoApplied = false
                                switchCapsState()
                            }
                            CapsState.Lock -> {
                                transformed = action.copy(
                                    act = action.act.uppercase(),
                                    states = KeyStates(KeyState.Virtual, KeyState.CapsLock)
                                )
                            }
                        }
                    } else if (capsState == CapsState.Once && action.act !in KEEP_CAPS_ON_CHAR) {
                        capsStateAutoApplied = false
                        switchCapsState()
                    }
                }
                KeyActionListener.Source.Popup -> {
                    if (capsState == CapsState.Once && action.act !in KEEP_CAPS_ON_CHAR) {
                        capsStateAutoApplied = false
                        switchCapsState()
                    }
                }
            }
            is KeyAction.ApostropheAction -> {
                // Keep CapsState.Once active so 'Ciba at sentence start capitalizes C
            }
            is KeyAction.CapsAction -> {
                val wasAuto = capsStateAutoApplied
                capsStateAutoApplied = false
                switchCapsState(action.lock)
                onManualCapsChangeListener?.invoke(capsState, wasAuto)
            }
            else -> {}
        }
        super.onAction(transformed, source)
    }

    override fun onAttach() {
        capsState = CapsState.None
        capsStateAutoApplied = false
        updateCapsButtonIcon()
        updateAlphabetKeys()
        onAttachOrImeUpdateListener?.invoke()
    }

    override fun onReturnDrawableUpdate(returnDrawable: Int) {
        `return`.img.imageResource = returnDrawable
    }

    override fun onPunctuationUpdate(mapping: Map<String, String>) {
        punctuationMapping = mapping
        updatePunctuationKeys()
    }

    override fun onInputMethodUpdate(ime: InputMethodEntry) {
        space.mainText.text = when {
            ime.uniqueName == "rime" &&
                ime.subMode.name == IrisWuSettingsStore.SCHEMA_NAME_LUMOZY -> "拼音文"
            ime.uniqueName == "rime" &&
                ime.subMode.name == IrisWuSettingsStore.SCHEMA_NAME_SUWU -> "混合腔"
            else -> buildString {
                append(ime.displayName)
                ime.subMode.run { label.ifEmpty { name.ifEmpty { null } } }?.let { append(" ($it)") }
            }
        }
        if (capsState != CapsState.None) {
            capsStateAutoApplied = false
            switchCapsState()
        }
        onAttachOrImeUpdateListener?.invoke()
    }

    private fun transformPopupPreview(c: String): String {
        if (c.length != 1) return c
        if (c[0].isLetter()) return transformAlphabet(c)
        return transformPunctuation(c)
    }

    override fun onPopupAction(action: PopupAction) {
        val newAction = when (action) {
            is PopupAction.PreviewAction -> {
                if (dedicatedApostrophe && action.content == "'") action
                else action.copy(content = transformPopupPreview(action.content))
            }
            is PopupAction.PreviewUpdateAction -> {
                if (dedicatedApostrophe && action.content == "'") action
                else action.copy(content = transformPopupPreview(action.content))
            }
            is PopupAction.ShowKeyboardAction -> {
                when (action.keyboard) {
                    is KeyDef.Popup.Keyboard.Preset -> {
                        val label = action.keyboard.label
                        if (dedicatedApostrophe && (label == "z" || label == "Z")) {
                            val items = if (label == "z") {
                                arrayOf("`", "Z", "'", "ž", "ź", "ż")
                            } else {
                                arrayOf("`", "z", "'", "Ž", "Ź", "Ż")
                            }
                            action.copy(keyboard = KeyDef.Popup.Keyboard.Explicit(items))
                        } else if (label.length == 1 && label[0].isLetter()) {
                            action.copy(
                                keyboard = action.keyboard.copy(label = transformAlphabet(label))
                            )
                        } else {
                            action
                        }
                    }
                    is KeyDef.Popup.Keyboard.Explicit -> action
                }
            }
            else -> action
        }
        super.onPopupAction(newAction)
    }

    private fun switchCapsState(lock: Boolean = false) {
        capsState =
            if (lock) {
                when (capsState) {
                    CapsState.Lock -> CapsState.None
                    else -> CapsState.Lock
                }
            } else {
                when (capsState) {
                    CapsState.None -> CapsState.Once
                    else -> CapsState.None
                }
            }
        updateCapsButtonIcon()
        updateAlphabetKeys()
    }

    private fun updateCapsButtonIcon() {
        caps.img.apply {
            imageResource = when (capsState) {
                CapsState.None -> R.drawable.ic_capslock_none
                CapsState.Once -> R.drawable.ic_capslock_once
                CapsState.Lock -> R.drawable.ic_capslock_lock
            }
        }
    }

    private fun updateLangSwitchKey(visible: Boolean) {
        lang.visibility = if (visible) View.VISIBLE else View.GONE
    }

    private fun updateAlphabetKeys() {
        textKeys.forEach {
            if (it.def !is KeyDef.Appearance.AltText) return
            it.mainText.text = it.def.displayText.let { str ->
                if (str.length != 1 || !str[0].isLetter()) return@forEach
                if (keepLettersUppercase) str.uppercase() else transformAlphabet(str)
            }
        }
    }

    private fun updatePunctuationKeys() {
        textKeys.forEach {
            if (it.id == R.id.button_apostrophe) return@forEach
            if (it is AltTextKeyView) {
                it.def as KeyDef.Appearance.AltText
                it.altText.text = transformPunctuation(it.def.altText)
            } else {
                it.def as KeyDef.Appearance.Text
                it.mainText.text = it.def.displayText.let { str ->
                    if (str[0].run { isLetter() || isWhitespace() }) return@forEach
                    transformPunctuation(str)
                }
            }
        }
    }

}