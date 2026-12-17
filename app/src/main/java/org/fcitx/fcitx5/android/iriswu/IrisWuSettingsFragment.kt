/*
 * SPDX-License-Identifier: LGPL-2.1-or-later
 * SPDX-FileCopyrightText: Copyright 2026 SiqYin
 */
package org.fcitx.fcitx5.android.iriswu

import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.InputFilter
import android.text.InputType
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import androidx.appcompat.widget.SwitchCompat
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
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

    private val colorDeep by lazy { ContextCompat.getColor(requireContext(), R.color.iris_primary) }
    private val colorAccent by lazy { ContextCompat.getColor(requireContext(), R.color.iris_accent) }
    private val colorFootnote = Color.parseColor("#5B7F9E")

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        val ctx = requireContext()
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

        // 2. 默认输入方案（滑块：左 吴语混合腔 / 右 吴语拼音文）
        content.addView(sectionHeader(IrisWuL10n.sectionSchema(lang)))
        content.addView(buildSliderCard(
            options = listOf(IrisWuL10n.schemaSuwu(lang), IrisWuL10n.schemaLumozy(lang)),
            initialIndex = settings.defaultSchemaIndex,
            showBadge = false
        ) { idx ->
            updateSettings(settings.copy(defaultSchemaIndex = idx))
        })
        content.addView(sectionFooter(IrisWuL10n.footerSchema(lang)))

        // 3. 默认汉字标准（7 档滑块 + 吴语汉字介绍）
        content.addView(sectionHeader(IrisWuL10n.sectionStandard(lang)))
        content.addView(buildSliderCard(
            options = IrisWuL10n.charsetOptions(lang),
            initialIndex = settings.chineseStandardIndex,
            showBadge = true
        ) { idx ->
            updateSettings(settings.copy(chineseStandardIndex = idx))
        })
        content.addView(sectionFooter(IrisWuL10n.captionWyHanzi(lang)))

        // 3.5 键盘布局：独立 U+0027 小撇键
        content.addView(sectionHeader(IrisWuL10n.sectionKeyboardLayout(lang)))
        content.addView(buildKeyboardLayoutCard(lang))

        // 3.6 吴语拼音文辅助（默认全开）
        content.addView(sectionHeader(IrisWuL10n.sectionLumozyAssist(lang)))
        content.addView(buildLumozyAssistCard(lang))
        content.addView(sectionFooter(IrisWuL10n.footerLumozyAssist(lang)))

        // 4 + 5. 兼容吴语协会拼音 + 11 个变体合并开关（默认全开）
        content.addView(sectionHeader(IrisWuL10n.sectionVariants(lang)))
        content.addView(buildTogglesCard(lang))
        content.addView(sectionFooter(IrisWuL10n.footerVariants(lang)))

        // 6. u 韵变体（5 档滑块）
        content.addView(sectionHeader(IrisWuL10n.sectionURhyme(lang)))
        content.addView(buildSliderCard(
            options = IrisWuL10n.uRhymeOptions(lang),
            initialIndex = settings.uRhymeVariantIndex,
            showBadge = true
        ) { idx ->
            updateSettings(settings.copy(uRhymeVariantIndex = idx))
        })
        content.addView(sectionFooter(IrisWuL10n.footerURhyme(lang)))

        // 7. 注拼音字数（输入框 0-10，默认 1）
        content.addView(sectionHeader(IrisWuL10n.sectionHints(lang)))
        content.addView(buildHintsCard())
        content.addView(sectionFooter(IrisWuL10n.captionHints(lang)))

        // 应用并重新部署按钮
        val applyBtn = Button(ctx).apply {
            text = IrisWuL10n.applyButton(lang)
            setTextColor(Color.WHITE)
            textSize = 16f
            isAllCaps = false
            typeface = Typeface.DEFAULT_BOLD
            background = GradientDrawable().apply {
                setColor(colorDeep)
                cornerRadius = ctx.dp(10).toFloat()
            }
            val lp = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ctx.dp(48)
            ).apply {
                topMargin = ctx.dp(18)
            }
            layoutParams = lp
            setOnClickListener { applyAndRedeploy(lang) }
        }
        content.addView(applyBtn)
        content.addView(sectionFooter(IrisWuL10n.footerApply(lang)))

        return root
    }

    override fun onResume() {
        super.onResume()
        val lang = IrisWuL10n.resolveLanguage(resources.configuration)
        viewModel.setToolbarTitle(IrisWuL10n.pageTitle(lang))
    }

    private fun updateSettings(next: IrisWuSettings) {
        val norm = next.normalized()
        if (norm == settings) return
        val rimeChanged = !norm.hasSameRimeConfig(settings)
        settings = norm
        IrisWuSettingsStore.save(norm)
        if (rimeChanged) {
            runCatching { IrisWuRimeConfigWriter.writeUserConfig(norm) }
        }
    }

    private fun commitHintsFromField() {
        if (!::hintsEdit.isInitialized) return
        val raw = hintsEdit.text?.toString()?.trim().orEmpty()
        val parsed = raw.toIntOrNull()?.coerceIn(0, 10) ?: settings.spellingHints
        val clampedStr = parsed.toString()
        if (hintsEdit.text?.toString() != clampedStr) {
            hintsEdit.setText(clampedStr)
            hintsEdit.setSelection(clampedStr.length)
        }
        updateSettings(settings.copy(spellingHints = parsed))
    }

    private fun applyAndRedeploy(lang: IrisWuLanguage) {
        commitHintsFromField()
        val current = settings.normalized()
        IrisWuSettingsStore.save(current)
        IrisWuSettingsStore.bumpSessionDefaultsVersion()
        runCatching { IrisWuRimeConfigWriter.writeUserConfig(current) }

        val ctx = requireContext()
        ctx.toast(IrisWuL10n.deployingToast(lang))
        viewLifecycleOwner.lifecycleScope.launch {
            val ok = runCatching {
                viewModel.fcitx.runOnReady {
                    deployRime()
                }
            }.isSuccess
            if (isAdded) {
                requireContext().toast(
                    if (ok) IrisWuL10n.deployedToast(lang)
                    else IrisWuL10n.deployFailedToast(lang)
                )
            }
        }
    }

    private fun buildSliderCard(
        options: List<String>,
        initialIndex: Int,
        showBadge: Boolean,
        onSelected: (Int) -> Unit
    ): View {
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

        val seekBar = SeekBar(ctx).apply {
            max = options.lastIndex
            progress = initialIndex.coerceIn(0, options.lastIndex)
            progressTintList = ColorStateList.valueOf(colorAccent)
            thumbTintList = ColorStateList.valueOf(colorAccent)
        }
        card.addView(seekBar, LinearLayout.LayoutParams(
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
        val labelViews = mutableListOf<TextView>()
        options.forEachIndexed { i, label ->
            val tv = TextView(ctx).apply {
                text = label
                textSize = if (options.size > 5) 10.5f else 12f
                gravity = when {
                    options.size == 2 && i == 0 -> Gravity.START
                    options.size == 2 && i == 1 -> Gravity.END
                    else -> Gravity.CENTER
                }
                maxLines = 2
                setPadding(ctx.dp(2), ctx.dp(4), ctx.dp(2), ctx.dp(2))
                setOnClickListener {
                    seekBar.progress = i
                }
            }
            labelViews.add(tv)
            labelsRow.addView(tv, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }
        card.addView(labelsRow)

        fun renderSelection(idx: Int) {
            badge.text = options[idx]
            labelViews.forEachIndexed { i, tv ->
                if (i == idx) {
                    tv.setTextColor(colorDeep)
                    tv.typeface = Typeface.DEFAULT_BOLD
                } else {
                    tv.setTextColor(colorFootnote)
                    tv.typeface = Typeface.DEFAULT
                }
            }
        }
        renderSelection(seekBar.progress)

        seekBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                renderSelection(progress)
                onSelected(progress)
            }
            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {}
        })

        return card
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
                    spec.setter(isChecked)
                }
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

    private data class ToggleRowSpec(
        val title: String,
        val detail: String,
        val getter: () -> Boolean,
        val setter: (Boolean) -> Unit
    )
}
