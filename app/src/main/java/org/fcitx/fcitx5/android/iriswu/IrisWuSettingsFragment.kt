/*
 * SPDX-License-Identifier: LGPL-2.1-or-later
 * SPDX-FileCopyrightText: Copyright 2026 SiqYin
 */
package org.fcitx.fcitx5.android.iriswu

import android.app.AlertDialog
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.Editable
import android.text.InputFilter
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.widget.SwitchCompat
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import org.fcitx.fcitx5.android.R
import org.fcitx.fcitx5.android.ui.main.MainViewModel
import org.fcitx.fcitx5.android.utils.toast
import splitties.dimensions.dp

/**
 * 小鸢吴语输入法Android版设置页。
 *
 * 蓝色系配色对齐 https://siqyin.github.io/wugniu_zyinzozin/ ：
 * 深蓝 #1A5276 / 亮蓝 #2980B9 / 辅助灰蓝 #5B7F9E。
 */
class IrisWuSettingsFragment : Fragment() {

    private val viewModel: MainViewModel by activityViewModels()
    private var settings = IrisWuSettingsStore.load()
    private lateinit var hintsEdit: EditText
    private lateinit var schemaToggle: PillSegmentedToggle
    private lateinit var lumozyCommentToggle: PillSegmentedToggle
    private lateinit var keyboardLayoutToggle: PillSegmentedToggle
    private var standardSyncer: ((Int, Boolean) -> Unit)? = null
    private var uRhymeSyncer: ((Int, Boolean) -> Unit)? = null
    private val switchSyncers = mutableListOf<() -> Unit>()
    private var suppressUiCallbacks = false

    private val colorDeep by lazy { ContextCompat.getColor(requireContext(), R.color.iris_primary) }
    private val colorAccent by lazy { ContextCompat.getColor(requireContext(), R.color.iris_accent) }
    private val colorFootnote = Color.parseColor("#5B7F9E")

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        val ctx = requireContext()
        settings = IrisWuSettingsStore.load()
        val lang = IrisWuL10n.resolveLanguage(resources.configuration)

        val root = ScrollView(ctx).apply {
            isFillViewport = true
            setBackgroundColor(resolveSurfaceBg())
        }

        val content = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            val pad = ctx.dp(16)
            setPadding(pad, ctx.dp(12), pad, ctx.dp(28))
        }
        root.addView(content, ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ))

        // 2. 默认输入方案（气泡状二选一：左 吴语混合腔 / 右 吴语拼音文）
        content.addView(sectionHeader(IrisWuL10n.sectionSchema(lang)))
        val (schemaCard, schemaPill) = buildPillToggleCard(
            leftText = IrisWuL10n.schemaSuwu(lang),
            rightText = IrisWuL10n.schemaLumozy(lang),
            initialIndex = settings.defaultSchemaIndex
        ) { idx ->
            updateSettings(settings.copy(defaultSchemaIndex = idx))
        }
        schemaToggle = schemaPill
        content.addView(schemaCard)
        content.addView(sectionFooter(IrisWuL10n.footerSchema(lang)))

        // 3. 默认汉字标准（7 档无极滑轨 + 吴语汉字介绍）
        content.addView(sectionHeader(IrisWuL10n.sectionStandard(lang)))
        val (stdCard, stdSync) = buildSliderCard(
            options = IrisWuL10n.charsetOptions(lang),
            initialIndex = settings.chineseStandardIndex,
            showBadge = true
        ) { idx ->
            updateSettings(settings.copy(chineseStandardIndex = idx))
        }
        standardSyncer = stdSync
        content.addView(stdCard)
        content.addView(sectionFooter(IrisWuL10n.captionWyHanzi(lang)))

        // 3.5 键盘布局：独立 U+0027 小撇键 + 键盘配列（推荐布局 / 小企鹅默认布局）
        content.addView(sectionHeader(IrisWuL10n.sectionKeyboardLayout(lang)))
        content.addView(buildKeyboardLayoutCard(lang))
        val (layoutCard, layoutPill) = buildPillToggleCard(
            leftText = IrisWuL10n.keyboardLayoutRecommended(lang),
            rightText = IrisWuL10n.keyboardLayoutDefault(lang),
            initialIndex = settings.keyboardLayoutIndex
        ) { idx ->
            updateSettings(settings.copy(keyboardLayoutIndex = idx))
        }
        keyboardLayoutToggle = layoutPill
        content.addView(layoutCard, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = ctx.dp(10) })
        content.addView(sectionFooter(IrisWuL10n.footerKeyboardLayout(lang)))

        // 3.55 吴语拼音文默认汉字注释（气泡状二选一：有汉字注释 / 无汉字注释）
        content.addView(sectionHeader(IrisWuL10n.sectionLumozyComment(lang)))
        val (commentCard, commentPill) = buildPillToggleCard(
            leftText = IrisWuL10n.lumozyCommentOn(lang),
            rightText = IrisWuL10n.lumozyCommentOff(lang),
            initialIndex = if (settings.lumozyDefaultComment) 0 else 1
        ) { idx ->
            updateSettings(settings.copy(lumozyDefaultComment = (idx == 0)))
        }
        lumozyCommentToggle = commentPill
        content.addView(commentCard)
        content.addView(sectionFooter(IrisWuL10n.footerLumozyComment(lang)))

        // 3.6 吴语拼音文辅助（默认全开）
        content.addView(sectionHeader(IrisWuL10n.sectionLumozyAssist(lang)))
        content.addView(buildLumozyAssistCard(lang))
        content.addView(sectionFooter(IrisWuL10n.footerLumozyAssist(lang)))

        // 4 + 5. 兼容吴语协会拼音 + 11 个变体合并开关（默认全开）
        content.addView(sectionHeader(IrisWuL10n.sectionVariants(lang)))
        content.addView(buildTogglesCard(lang))
        content.addView(sectionFooter(IrisWuL10n.footerVariants(lang)))

        // 6. u 韵变体（5 档无极滑轨）
        content.addView(sectionHeader(IrisWuL10n.sectionURhyme(lang)))
        val (uRhymeCard, uRhymeSync) = buildSliderCard(
            options = IrisWuL10n.uRhymeOptions(lang),
            initialIndex = settings.uRhymeVariantIndex,
            showBadge = true
        ) { idx ->
            updateSettings(settings.copy(uRhymeVariantIndex = idx))
        }
        uRhymeSyncer = uRhymeSync
        content.addView(uRhymeCard)
        content.addView(sectionFooter(IrisWuL10n.footerURhyme(lang)))

        // 7. 注拼音字数（输入框 0-10，默认 1）
        content.addView(sectionHeader(IrisWuL10n.sectionHints(lang)))
        content.addView(buildHintsCard())
        content.addView(sectionFooter(IrisWuL10n.captionHints(lang)))

        // 恢复出厂设定按钮（次级小按钮；所有修改均已自动实时生效）
        val resetBtn = Button(ctx).apply {
            text = IrisWuL10n.resetButton(lang)
            setTextColor(resolveResetButtonTextColor())
            textSize = 13.5f
            isAllCaps = false
            background = GradientDrawable().apply {
                setColor(resolveCardBg())
                cornerRadius = ctx.dp(10).toFloat()
                setStroke(ctx.dp(1), Color.argb(115, 91, 127, 158))
            }
            val lp = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ctx.dp(40)
            ).apply {
                topMargin = ctx.dp(18)
            }
            layoutParams = lp
            setOnClickListener { confirmFactoryReset(lang) }
        }
        content.addView(resetBtn)
        content.addView(sectionFooter(IrisWuL10n.footerApply(lang)))

        return root
    }

    override fun onResume() {
        super.onResume()
        val lang = IrisWuL10n.resolveLanguage(resources.configuration)
        viewModel.setToolbarTitle(IrisWuL10n.pageTitle(lang))
    }

    override fun onPause() {
        commitHintsFromField()
        IrisWuAutoDeployer.flushIfPending()
        super.onPause()
    }

    private fun updateSettings(next: IrisWuSettings) {
        if (suppressUiCallbacks) return
        val norm = next.normalized()
        if (norm == settings) return
        val prev = settings
        val rimeConfigChanged = !norm.hasSameRimeConfig(prev)
        val needsDeploy = norm.needsRimeDeploy(prev)
        settings = norm
        IrisWuSettingsStore.save(norm)
        if (rimeConfigChanged) {
            runCatching { IrisWuRimeConfigWriter.writeUserConfig(norm) }
        }
        if (needsDeploy) {
            IrisWuAutoDeployer.scheduleDeploy()
        }
    }

    private fun confirmFactoryReset(lang: IrisWuLanguage) {
        val ctx = requireContext()
        AlertDialog.Builder(ctx)
            .setTitle(IrisWuL10n.resetDialogTitle(lang))
            .setMessage(IrisWuL10n.resetDialogMessage(lang))
            .setPositiveButton(IrisWuL10n.resetDialogConfirm(lang)) { _, _ ->
                performFactoryReset(lang)
            }
            .setNegativeButton(IrisWuL10n.resetDialogCancel(lang), null)
            .show()
    }

    private fun performFactoryReset(lang: IrisWuLanguage) {
        val defaults = IrisWuSettings()
        settings = defaults
        IrisWuSettingsStore.save(defaults)
        IrisWuSettingsStore.bumpSessionDefaultsVersion()
        runCatching { IrisWuRimeConfigWriter.writeUserConfig(defaults) }
        syncUiFromSettings(defaults, animate = true)

        requireContext().toast(IrisWuL10n.deployingToast(lang))
        IrisWuAutoDeployer.deployNow { ok ->
            if (isAdded) {
                requireContext().toast(
                    if (ok) IrisWuL10n.resetDoneToast(lang)
                    else IrisWuL10n.resetFailedToast(lang)
                )
            }
        }
    }

    private fun syncUiFromSettings(target: IrisWuSettings, animate: Boolean) {
        suppressUiCallbacks = true
        try {
            if (::schemaToggle.isInitialized) {
                schemaToggle.setSelectedIndex(target.defaultSchemaIndex, animate = animate, notify = false)
            }
            if (::lumozyCommentToggle.isInitialized) {
                lumozyCommentToggle.setSelectedIndex(
                    if (target.lumozyDefaultComment) 0 else 1,
                    animate = animate,
                    notify = false
                )
            }
            if (::keyboardLayoutToggle.isInitialized) {
                keyboardLayoutToggle.setSelectedIndex(
                    target.keyboardLayoutIndex,
                    animate = animate,
                    notify = false
                )
            }
            standardSyncer?.invoke(target.chineseStandardIndex, animate)
            uRhymeSyncer?.invoke(target.uRhymeVariantIndex, animate)
            switchSyncers.forEach { it.invoke() }
            if (::hintsEdit.isInitialized) {
                val str = target.spellingHints.toString()
                if (hintsEdit.text?.toString() != str) {
                    hintsEdit.setText(str)
                    hintsEdit.setSelection(str.length)
                }
            }
        } finally {
            suppressUiCallbacks = false
        }
    }

    override fun onDestroyView() {
        switchSyncers.clear()
        standardSyncer = null
        uRhymeSyncer = null
        super.onDestroyView()
    }

    private fun commitHintsFromField() {
        if (!::hintsEdit.isInitialized) return
        val raw = hintsEdit.text?.toString()?.trim().orEmpty()
        val parsed = raw.toIntOrNull()?.coerceIn(0, 10) ?: settings.spellingHints
        val clampedStr = parsed.toString()
        if (hintsEdit.text?.toString() != clampedStr) {
            suppressUiCallbacks = true
            try {
                hintsEdit.setText(clampedStr)
                hintsEdit.setSelection(clampedStr.length)
            } finally {
                suppressUiCallbacks = false
            }
        }
        updateSettings(settings.copy(spellingHints = parsed))
    }

    private fun buildPillToggleCard(
        leftText: String,
        rightText: String,
        initialIndex: Int,
        onSelected: (Int) -> Unit
    ): Pair<View, PillSegmentedToggle> {
        val ctx = requireContext()
        val card = cardContainer()
        val pill = PillSegmentedToggle(ctx).apply {
            configure(
                leftText = leftText,
                rightText = rightText,
                initialIndex = initialIndex,
                pillColor = if (isNightMode()) colorAccent else colorDeep,
                activeTextColor = Color.WHITE,
                inactiveTextColor = if (isNightMode()) Color.parseColor("#A7C3DC") else colorDeep,
                trackBgColor = if (isNightMode()) Color.parseColor("#25303C") else Color.parseColor("#E3EEF7"),
                trackStrokeColor = Color.argb(46, 91, 127, 158)
            ) { idx ->
                if (!suppressUiCallbacks) onSelected(idx)
            }
        }
        card.addView(pill, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ))
        return card to pill
    }

    private fun buildSliderCard(
        options: List<String>,
        initialIndex: Int,
        showBadge: Boolean,
        onSelected: (Int) -> Unit
    ): Pair<View, (Int, Boolean) -> Unit> {
        val ctx = requireContext()
        val card = cardContainer()
        val badge = TextView(ctx).apply {
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(colorDeep)
            gravity = Gravity.CENTER
            setPadding(ctx.dp(10), ctx.dp(4), ctx.dp(10), ctx.dp(4))
            background = GradientDrawable().apply {
                setColor(Color.argb(24, 41, 128, 185))
                cornerRadius = ctx.dp(6).toFloat()
            }
            visibility = if (showBadge) View.VISIBLE else View.GONE
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                bottomMargin = ctx.dp(8)
            }
        }
        card.addView(badge)

        val labelViews = mutableListOf<TextView>()
        fun renderSelection(idx: Int) {
            val safe = idx.coerceIn(0, options.lastIndex)
            badge.text = options[safe]
            labelViews.forEachIndexed { i, tv ->
                if (i == safe) {
                    tv.setTextColor(colorDeep)
                    tv.typeface = Typeface.DEFAULT_BOLD
                } else {
                    tv.setTextColor(colorFootnote)
                    tv.typeface = Typeface.DEFAULT
                }
            }
        }

        val slider = ContinuousSegmentSlider(ctx).apply {
            configure(
                segmentCount = options.size,
                initialIndex = initialIndex,
                activeColor = colorAccent,
                inactiveColor = if (isNightMode()) Color.argb(90, 91, 127, 158) else Color.argb(55, 91, 127, 158),
                thumbBorderColor = if (isNightMode()) Color.parseColor("#E3EEF7") else Color.WHITE
            ) { idx ->
                renderSelection(idx)
                if (!suppressUiCallbacks) onSelected(idx)
            }
        }
        card.addView(slider, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ))

        val labelsRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = ctx.dp(4) }
        }
        options.forEachIndexed { i, label ->
            val tv = TextView(ctx).apply {
                text = label
                textSize = if (options.size > 5) 10.5f else 12f
                gravity = Gravity.CENTER
                maxLines = 2
                setPadding(ctx.dp(2), ctx.dp(4), ctx.dp(2), ctx.dp(2))
                setOnClickListener {
                    slider.setSelectedIndex(i, animate = true, notify = true)
                }
            }
            labelViews.add(tv)
            labelsRow.addView(tv, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }
        card.addView(labelsRow)

        renderSelection(slider.selectedIndex)

        val syncer: (Int, Boolean) -> Unit = { idx, animate ->
            val safe = idx.coerceIn(0, options.lastIndex)
            slider.setSelectedIndex(safe, animate = animate, notify = false)
            renderSelection(safe)
        }
        return card to syncer
    }

    private fun buildKeyboardLayoutCard(lang: IrisWuLanguage): View = buildSwitchCard(
        listOf(
            ToggleRowSpec(
                IrisWuL10n.tDedicatedApostrophe(lang),
                IrisWuL10n.dDedicatedApostrophe(lang),
                { settings.dedicatedApostropheKey }
            ) { v ->
                updateSettings(settings.copy(dedicatedApostropheKey = v))
            }
        )
    )

    private fun buildLumozyAssistCard(lang: IrisWuLanguage): View = buildSwitchCard(
        listOf(
            ToggleRowSpec(
                IrisWuL10n.tLumozyAutoCap(lang),
                IrisWuL10n.dLumozyAutoCap(lang),
                { settings.lumozyAutoCap }
            ) { v ->
                updateSettings(settings.copy(lumozyAutoCap = v))
            },
            ToggleRowSpec(
                IrisWuL10n.tLumozyAutoSpace(lang),
                IrisWuL10n.dLumozyAutoSpace(lang),
                { settings.lumozyAutoSpace }
            ) { v ->
                updateSettings(settings.copy(lumozyAutoSpace = v))
            },
            ToggleRowSpec(
                IrisWuL10n.tLumozySmartSpaceFix(lang),
                IrisWuL10n.dLumozySmartSpaceFix(lang),
                { settings.lumozySmartSpaceFix }
            ) { v ->
                updateSettings(settings.copy(lumozySmartSpaceFix = v))
            },
            ToggleRowSpec(
                IrisWuL10n.tLumozyPunctEatSpace(lang),
                IrisWuL10n.dLumozyPunctEatSpace(lang),
                { settings.lumozyPunctEatSpace }
            ) { v ->
                updateSettings(settings.copy(lumozyPunctEatSpace = v))
            }
        )
    )

    private fun buildTogglesCard(lang: IrisWuLanguage): View {
        val items = listOf(
            ToggleRowSpec(IrisWuL10n.tAssociation(lang), IrisWuL10n.dAssociation(lang), { settings.associationPinyin }) { v ->
                updateSettings(settings.copy(associationPinyin = v))
            },
            ToggleRowSpec(IrisWuL10n.tJianTuan(lang), IrisWuL10n.dJianTuan(lang), { settings.jianTuan }) { v ->
                updateSettings(settings.copy(jianTuan = v))
            },
            ToggleRowSpec(IrisWuL10n.tGanGuan(lang), IrisWuL10n.dGanGuan(lang), { settings.ganGuan }) { v ->
                updateSettings(settings.copy(ganGuan = v))
            },
            ToggleRowSpec(IrisWuL10n.tQiuQuan(lang), IrisWuL10n.dQiuQuan(lang), { settings.qiuQuan }) { v ->
                updateSettings(settings.copy(qiuQuan = v))
            },
            ToggleRowSpec(IrisWuL10n.tDaDang(lang), IrisWuL10n.dDaDang(lang), { settings.daDang }) { v ->
                updateSettings(settings.copy(daDang = v))
            },
            ToggleRowSpec(IrisWuL10n.tZouJiu(lang), IrisWuL10n.dZouJiu(lang), { settings.zouJiu }) { v ->
                updateSettings(settings.copy(zouJiu = v))
            },
            ToggleRowSpec(IrisWuL10n.tLiLyu(lang), IrisWuL10n.dLiLyu(lang), { settings.liLyu }) { v ->
                updateSettings(settings.copy(liLyu = v))
            },
            ToggleRowSpec(IrisWuL10n.tMaMo(lang), IrisWuL10n.dMaMo(lang), { settings.maMo }) { v ->
                updateSettings(settings.copy(maMo = v))
            },
            ToggleRowSpec(IrisWuL10n.tGuoGuo(lang), IrisWuL10n.dGuoGuo(lang), { settings.guoGuo }) { v ->
                updateSettings(settings.copy(guoGuo = v))
            },
            ToggleRowSpec(IrisWuL10n.tWaMai(lang), IrisWuL10n.dWaMai(lang), { settings.waMai }) { v ->
                updateSettings(settings.copy(waMai = v))
            },
            ToggleRowSpec(IrisWuL10n.tSiShu(lang), IrisWuL10n.dSiShu(lang), { settings.siShu }) { v ->
                updateSettings(settings.copy(siShu = v))
            },
            ToggleRowSpec(IrisWuL10n.tUenAbbrev(lang), IrisWuL10n.dUenAbbrev(lang), { settings.uenAbbrev }) { v ->
                updateSettings(settings.copy(uenAbbrev = v))
            }
        )
        return buildSwitchCard(items)
    }

    private fun buildSwitchCard(items: List<ToggleRowSpec>): View {
        val card = cardContainer()

        val ctx = requireContext()
        val thumbTint = ColorStateList(
            arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
            intArrayOf(colorAccent, Color.LTGRAY)
        )
        val trackTint = ColorStateList(
            arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
            intArrayOf(Color.argb(110, 41, 128, 185), Color.argb(70, 128, 128, 128))
        )

        items.forEachIndexed { idx, spec ->
            if (idx > 0) {
                card.addView(View(ctx).apply {
                    setBackgroundColor(Color.argb(28, 91, 127, 158))
                }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1).apply {
                    topMargin = ctx.dp(8)
                    bottomMargin = ctx.dp(8)
                })
            }
            val row = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val textCol = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
            }
            textCol.addView(TextView(ctx).apply {
                text = spec.title
                textSize = 15.5f
                setTextColor(resolvePrimaryText())
            })
            textCol.addView(TextView(ctx).apply {
                text = spec.detail
                textSize = 12f
                setTextColor(colorFootnote)
            })
            row.addView(textCol, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = ctx.dp(12)
            })

            val sw = SwitchCompat(ctx).apply {
                isChecked = spec.getter()
                this.thumbTintList = thumbTint
                this.trackTintList = trackTint
                setOnCheckedChangeListener { _, isChecked ->
                    if (!suppressUiCallbacks) spec.setter(isChecked)
                }
            }
            switchSyncers.add {
                val want = spec.getter()
                if (sw.isChecked != want) sw.isChecked = want
            }
            row.addView(sw)
            card.addView(row)
        }
        return card
    }

    private fun buildHintsCard(): View {
        val ctx = requireContext()
        val card = cardContainer()
        hintsEdit = EditText(ctx).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            imeOptions = EditorInfo.IME_ACTION_DONE
            gravity = Gravity.END
            textSize = 16f
            hint = "0-10"
            filters = arrayOf(InputFilter.LengthFilter(2))
            setText(settings.spellingHints.toString())
            setTextColor(resolvePrimaryText())
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                override fun afterTextChanged(s: Editable?) {
                    if (suppressUiCallbacks) return
                    val raw = s?.toString()?.trim().orEmpty()
                    if (raw.isEmpty()) return
                    val parsed = raw.toIntOrNull() ?: return
                    val clamped = parsed.coerceIn(0, 10)
                    if (parsed != clamped) {
                        val str = clamped.toString()
                        suppressUiCallbacks = true
                        try {
                            hintsEdit.setText(str)
                            hintsEdit.setSelection(str.length)
                        } finally {
                            suppressUiCallbacks = false
                        }
                    }
                    updateSettings(settings.copy(spellingHints = clamped))
                }
            })
            setOnFocusChangeListener { _, hasFocus ->
                if (!hasFocus) commitHintsFromField()
            }
            setOnEditorActionListener { _, actionId, _ ->
                if (actionId == EditorInfo.IME_ACTION_DONE) {
                    commitHintsFromField()
                    clearFocus()
                }
                false
            }
        }
        card.addView(hintsEdit, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ))
        return card
    }

    private fun cardContainer(): LinearLayout = requireContext().let { ctx ->
        LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            val padH = ctx.dp(14)
            val padV = ctx.dp(12)
            setPadding(padH, padV, padH, padV)
            background = GradientDrawable().apply {
                setColor(resolveCardBg())
                cornerRadius = ctx.dp(12).toFloat()
                setStroke(1, Color.argb(38, 91, 127, 158))
            }
        }
    }

    private fun sectionHeader(title: String): TextView = requireContext().let { ctx ->
        TextView(ctx).apply {
            text = title
            textSize = 13.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(colorDeep)
            setPadding(ctx.dp(4), ctx.dp(14), ctx.dp(4), ctx.dp(6))
        }
    }

    private fun sectionFooter(textValue: String): TextView = requireContext().let { ctx ->
        TextView(ctx).apply {
            text = textValue
            textSize = 12f
            setTextColor(colorFootnote)
            setPadding(ctx.dp(4), ctx.dp(6), ctx.dp(4), ctx.dp(4))
        }
    }

    private fun isNightMode(): Boolean {
        val mask = resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK
        return mask == android.content.res.Configuration.UI_MODE_NIGHT_YES
    }

    private fun resolveSurfaceBg(): Int =
        if (isNightMode()) Color.parseColor("#12171D") else Color.parseColor("#F3F7FB")

    private fun resolveCardBg(): Int =
        if (isNightMode()) Color.parseColor("#1B232C") else Color.WHITE

    private fun resolvePrimaryText(): Int =
        if (isNightMode()) Color.parseColor("#ECF2F8") else Color.parseColor("#1A2530")

    private fun resolveResetButtonTextColor(): Int =
        if (isNightMode()) Color.parseColor("#8BB8DF") else colorDeep

    private data class ToggleRowSpec(
        val title: String,
        val detail: String,
        val getter: () -> Boolean,
        val setter: (Boolean) -> Unit
    )
}
