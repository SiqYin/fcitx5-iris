/*
 * SPDX-License-Identifier: LGPL-2.1-or-later
 * SPDX-FileCopyrightText: Copyright 2026 SiqYin
 */
package org.fcitx.fcitx5.android.iriswu

import android.content.res.Configuration
import android.os.Build
import java.util.Locale

enum class IrisWuLanguage {
    ZH_HANS,
    ZH_HANT,
    EN,
    JA
}

/**
 * 小鸢吴语输入法Android版四语（简体中文 / 繁體中文 / English / 日本語）配套逻辑。
 *
 * 策略：若系统语言属于四种之一则直接采用；否则回退简体中文。
 * 术语统一规定：
 * - 吴语 = Shanghainese / 呉越語
 * - 吴语汉字 = Shanghainese Chinese / 呉越語漢字
 * - 雪萤汉字 = SiqYin Chinese / 雪螢漢字
 */
object IrisWuL10n {

    fun resolveLanguage(config: Configuration): IrisWuLanguage {
        val locales = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            val list = config.locales
            List(list.size()) { list[it] }
        } else {
            @Suppress("DEPRECATION")
            listOf(config.locale)
        }
        for (locale in locales) {
            when (locale.language) {
                "zh" -> {
                    val country = locale.country
                    val script = locale.script
                    return if (script == "Hant" || country in setOf("TW", "HK", "MO")) {
                        IrisWuLanguage.ZH_HANT
                    } else {
                        IrisWuLanguage.ZH_HANS
                    }
                }
                "en" -> return IrisWuLanguage.EN
                "ja" -> return IrisWuLanguage.JA
            }
        }
        return IrisWuLanguage.ZH_HANS
    }

    fun resolveAppLocale(config: Configuration): Locale = when (resolveLanguage(config)) {
        IrisWuLanguage.ZH_HANS -> Locale.SIMPLIFIED_CHINESE
        IrisWuLanguage.ZH_HANT -> Locale.TRADITIONAL_CHINESE
        IrisWuLanguage.EN -> Locale.ENGLISH
        IrisWuLanguage.JA -> Locale.JAPANESE
    }

    private fun currentLanguage(): IrisWuLanguage {
        val cfg = android.content.res.Resources.getSystem().configuration
        return resolveLanguage(cfg)
    }

    private fun t(
        lang: IrisWuLanguage,
        zhHans: String,
        zhHant: String,
        en: String,
        ja: String
    ): String = when (lang) {
        IrisWuLanguage.ZH_HANS -> zhHans
        IrisWuLanguage.ZH_HANT -> zhHant
        IrisWuLanguage.EN -> en
        IrisWuLanguage.JA -> ja
    }

    fun pageTitle(lang: IrisWuLanguage = currentLanguage()): String =
        t(lang, "小鸢设置", "小鳶設置", "Iris Wu Settings", "小鳶設定")

    fun categoryTitle(lang: IrisWuLanguage = currentLanguage()): String =
        t(lang, "小鸢吴语", "小鳶吳語", "Iris Shanghainese", "小鳶呉越語")

    fun pageSubtitle(lang: IrisWuLanguage = currentLanguage()): String =
        t(
            lang,
            "默认方案、汉字标准、拼音文辅助、键盘布局与拼音变体",
            "默認方案、漢字標準、拼音文輔助、鍵盤佈局與拼音變體",
            "Schema, Chinese standard, Pinyin assist, keyboard layout & variants",
            "既定スキーム、漢字規範、ピンイン補助、配列と変種"
        )

    fun sectionSchema(lang: IrisWuLanguage = currentLanguage()): String =
        t(lang, "默认输入方案", "默認輸入方案", "Default Input Schema", "既定入力スキーム")

    fun schemaSuwu(lang: IrisWuLanguage = currentLanguage()): String =
        t(lang, "吴语混合腔", "吳語混合腔", "Shanghainese Mixed", "呉越語混合腔")

    fun schemaLumozy(lang: IrisWuLanguage = currentLanguage()): String =
        t(lang, "吴语拼音文", "吳語拼音文", "Shanghainese Pinyin", "呉越語ピンイン")

    fun footerSchema(lang: IrisWuLanguage = currentLanguage()): String =
        t(
            lang,
            "默认输入方案在键盘内可临时切换；切换到其他输入法再切回小鸢吴语输入法Android版时，将自动回归此处设定的默认方案。",
            "默認輸入方案在鍵盤內可臨時切換；切換到其他輸入法再切回小鳶吳語輸入法Android版時，將自動回歸此處設定的默認方案。",
            "The default schema can be switched temporarily in the keyboard; when you switch away to another keyboard and come back, it resets to the default chosen here.",
            "既定スキームはキーボード内で一時的に切り替えできます。他の入力方法へ切り替えて戻ると、ここで設定した既定スキームに戻ります。"
        )

    fun sectionStandard(lang: IrisWuLanguage = currentLanguage()): String =
        t(lang, "默认汉字标准", "默認漢字標準", "Default Chinese Standard", "既定漢字規範")

    fun charsetOptions(lang: IrisWuLanguage = currentLanguage()): List<String> = when (lang) {
        IrisWuLanguage.ZH_HANS -> listOf("Rime繁体", "吴语汉字", "香港繁体", "台湾正体", "日本新字体", "大陆简体", "雪萤汉字")
        IrisWuLanguage.ZH_HANT -> listOf("Rime繁體", "吳語漢字", "香港繁體", "臺灣正體", "日本新字體", "大陸簡體", "雪螢漢字")
        IrisWuLanguage.EN -> listOf("Rime Trad.", "Shanghainese Chinese", "HK Trad.", "Taiwan", "Shinjitai", "Simplified", "SiqYin Chinese")
        IrisWuLanguage.JA -> listOf("Rime繁体字", "呉越語漢字", "香港繁体字", "台湾正体", "日本新字体", "大陸簡体字", "雪螢漢字")
    }

    fun captionWyHanzi(lang: IrisWuLanguage = currentLanguage()): String =
        t(
            lang,
            "吴语汉字是照吴文用字标准做了专门优化搭适配的大陆繁体标准汉字，建议使用。",
            "吳語漢字是照吳文用字標準做了專門優化搭適配的大陸繁體標準漢字，建議使用。",
            "Shanghainese Chinese is the Mainland-traditional hanzi standard specially optimized and adapted for the Shanghainese written standard. Recommended.",
            "呉越語漢字は、呉文用字標準に合わせて大陸の繁体字を專門的に最適化・適配したもので、推奨します。"
        )

    fun sectionVariants(lang: IrisWuLanguage = currentLanguage()): String =
        t(lang, "拼音变体（默认全开）", "拼音變體（默認全開）", "Spelling Variants (on by default)", "拼音変種（既定で全てオン）")

    fun footerVariants(lang: IrisWuLanguage = currentLanguage()): String =
        t(
            lang,
            "以下开关默认全部打开，对应吴语拼音的模糊容差；关闭后仅接受标准吴拼写法。",
            "以下開關默認全部打開，對應吳語拼音的模糊容差；關閉後僅接受標準吳拼寫法。",
            "The toggles below are on by default and provide fuzzy tolerance for Shanghainese spelling; turning one off restricts input to the standard spelling.",
            "以下のスイッチは既定で全てオンで、呉越語ピンインの曖昧許容に対応します。オフにすると標準表記のみ受け付けます。"
        )

    fun tAssociation(lang: IrisWuLanguage = currentLanguage()): String =
        t(lang, "兼容吴语协会拼音", "兼容吳語協會拼音", "Wugniu Society Pinyin compatible", "呉越語協会式拼音互換")

    fun dAssociation(lang: IrisWuLanguage = currentLanguage()): String =
        t(lang, "q→h、gni→nyi/ny、er→r", "q→h、gni→nyi/ny、er→r", "q→h, gni→nyi/ny, er→r", "q→h、gni→nyi/ny、er→r")

    fun tJianTuan(lang: IrisWuLanguage = currentLanguage()): String =
        t(lang, "尖团不分", "尖團不分", "Sharp–rounded merger", "尖団不分")

    fun dJianTuan(lang: IrisWuLanguage = currentLanguage()): String =
        t(lang, "tsi-ci tshi-chi si-shi zi-zhi 前者并入后者", "tsi-ci tshi-chi si-shi zi-zhi 前者併入後者", "tsi-ci tshi-chi si-shi zi-zhi (former into latter)", "tsi-ci tshi-chi si-shi zi-zhi（前者を後者へ統合）")

    fun tGanGuan(lang: IrisWuLanguage = currentLanguage()): String =
        t(lang, "干官不分", "干官不分", "Gan–guan merger", "干官不分")

    fun dGanGuan(lang: IrisWuLanguage = currentLanguage()): String =
        t(lang, "uoe 并入 oe", "uoe 併入 oe", "uoe merges into oe", "uoe を oe に統合")

    fun tQiuQuan(lang: IrisWuLanguage = currentLanguage()): String =
        t(lang, "求拳不分", "求拳不分", "Qiu–quan merger", "求拳不分")

    fun dQiuQuan(lang: IrisWuLanguage = currentLanguage()): String =
        t(lang, "ieu、ioe 混", "ieu、ioe 混", "ieu and ioe mixed", "ieu・ioe 混同")

    fun tDaDang(lang: IrisWuLanguage = currentLanguage()): String =
        t(lang, "打党不分", "打黨不分", "Da–dang merger", "打党不分")

    fun dDaDang(lang: IrisWuLanguage = currentLanguage()): String =
        t(lang, "an、aon 混", "an、aon 混", "an and aon mixed", "an・aon 混同")

    fun tZouJiu(lang: IrisWuLanguage = currentLanguage()): String =
        t(lang, "走酒不分", "走酒不分", "Zou–jiu merger", "走酒不分")

    fun dZouJiu(lang: IrisWuLanguage = currentLanguage()): String =
        t(lang, "ieu 并入 eu", "ieu 併入 eu", "ieu merges into eu", "ieu を eu に統合")

    fun tLiLyu(lang: IrisWuLanguage = currentLanguage()): String =
        t(lang, "李旅不分", "李旅不分", "Li–lyu merger", "李旅不分")

    fun dLiLyu(lang: IrisWuLanguage = currentLanguage()): String =
        t(lang, "部分 iu 并入 i", "部分 iu 併入 i", "some iu merges into i", "一部の iu を i に統合")

    fun tMaMo(lang: IrisWuLanguage = currentLanguage()): String =
        t(lang, "麻摩不分", "麻摩不分", "Ma–mo merger", "麻摩不分")

    fun dMaMo(lang: IrisWuLanguage = currentLanguage()): String =
        t(lang, "mu 并入 mo", "mu 併入 mo", "mu merges into mo", "mu を mo に統合")

    fun tGuoGuo(lang: IrisWuLanguage = currentLanguage()): String =
        t(lang, "郭国不分", "郭國不分", "Guo–gueq merger", "郭国不分")

    fun dGuoGuo(lang: IrisWuLanguage = currentLanguage()): String =
        t(lang, "ueq、oq 混", "ueq、oq 混", "ueq and oq mixed", "ueq・oq 混同")

    fun tWaMai(lang: IrisWuLanguage = currentLanguage()): String =
        t(lang, "袜麦不分", "襪麥不分", "Waq–maq merger", "袜麦不分")

    fun dWaMai(lang: IrisWuLanguage = currentLanguage()): String =
        t(lang, "aeq 并入 aq", "aeq 併入 aq", "aeq merges into aq", "aeq を aq に統合")

    fun tSiShu(lang: IrisWuLanguage = currentLanguage()): String =
        t(lang, "司书不分", "司書不分", "Sy–shy merger", "司书不分")

    fun dSiShu(lang: IrisWuLanguage = currentLanguage()): String =
        t(lang, "yu 并入 y", "yu 併入 y", "yu merges into y", "yu を y に統合")

    fun tUenAbbrev(lang: IrisWuLanguage = currentLanguage()): String =
        t(lang, "uen 韵简拼", "uen 韻簡拼", "uen abbreviation", "uen韻簡拼")

    fun dUenAbbrev(lang: IrisWuLanguage = currentLanguage()): String =
        t(lang, "uen 可作 un", "uen 可作 un", "uen may be typed as un", "uen は un でも入力可")

    fun sectionURhyme(lang: IrisWuLanguage = currentLanguage()): String =
        t(lang, "u 韵变体", "u 韻變體", "U-rhyme Variants", "u韻変体")

    fun uRhymeOptions(lang: IrisWuLanguage = currentLanguage()): List<String> = when (lang) {
        IrisWuLanguage.ZH_HANS -> listOf("依苏州", "依评弹音", "依苏沪混合腔", "依上海", "兼容")
        IrisWuLanguage.ZH_HANT -> listOf("依蘇州", "依評彈音", "依蘇滬混合腔", "依上海", "兼容")
        IrisWuLanguage.EN -> listOf("Suzhou", "Pingtan", "Su-Hu Mixed", "Shanghai", "Compatible")
        IrisWuLanguage.JA -> listOf("蘇州準拠", "評弾音準拠", "蘇滬混合腔準拠", "上海準拠", "互換")
    }

    fun footerURhyme(lang: IrisWuLanguage = currentLanguage()): String =
        t(
            lang,
            "对应方案中的 u 韵变体与 wu 音变体规则；默认「兼容」，即 u/ou 与 wu/ghou 双向兼容。",
            "對應方案中的 u 韻變體與 wu 音變體規則；默認「兼容」，即 u/ou 與 wu/ghou 雙向兼容。",
            "Corresponds to the u-rhyme and wu-syllable variant rules in the schema; \"Compatible\" keeps both directions enabled as upstream.",
            "スキーマ内の u 韻変体・wu 音変体規則に対応。既定の「互換」は u/ou と wu/ghou の双方を許容します。"
        )

    fun sectionHints(lang: IrisWuLanguage = currentLanguage()): String =
        t(lang, "注拼音字数", "註拼音字數", "Pinyin Annotation Count", "ピンイン注記字数")

    fun captionHints(lang: IrisWuLanguage = currentLanguage()): String =
        t(
            lang,
            "可以自行填写 0 至 10 间任一数字，0 即不备注。",
            "可以自行填寫 0 至 10 間任一數字，0 即不備註。",
            "Enter any number from 0 to 10; 0 disables the annotation.",
            "0〜10 の任意の数値を入力できます。0 で注記しません。"
        )

    fun applyButton(lang: IrisWuLanguage = currentLanguage()): String =
        t(lang, "应用并重新部署", "應用並重新部署", "Apply & Redeploy", "適用して再配置")

    fun sectionKeyboardLayout(lang: IrisWuLanguage = currentLanguage()): String =
        t(lang, "键盘布局", "鍵盤佈局", "Keyboard Layout", "キーボード配列")

    fun tDedicatedApostrophe(lang: IrisWuLanguage = currentLanguage()): String =
        t(lang, "独立小撇键（'）", "獨立小撇鍵（'）", "Dedicated Apostrophe Key (')", "独立アポストロフィキー（'）")

    fun dDedicatedApostrophe(lang: IrisWuLanguage = currentLanguage()): String =
        t(
            lang,
            "在小地球与空格键之间增设独立 '（U+0027）键，Z 键默认符号改为 `；关闭后恢复常规键位。吴语拼音文中 ' 参与选词联想始终生效。",
            "在小地球與空格鍵之間增設獨立 '（U+0027）鍵，Z 鍵默認符號改為 `；關閉後恢復常規鍵位。吳語拼音文中 ' 參與選詞聯想始終生效。",
            "Adds a dedicated ' (U+0027) key between the globe and spacebar, changing Z's default alt symbol to `. Turn off to restore the standard layout. In Shanghainese Pinyin, ' always participates in candidate matching.",
            "地球キーとスペースキーの間に独立した '（U+0027）キーを追加し、Z キーの既定記号を ` に変更します。オフにすると通常配列に戻ります。呉越語ピンインでの ' の候補予測は常に有効です。"
        )

    fun keyboardLayoutRecommended(lang: IrisWuLanguage = currentLanguage()): String =
        t(lang, "推荐布局", "推薦佈局", "Recommended", "おすすめ配列")

    fun keyboardLayoutDefault(lang: IrisWuLanguage = currentLanguage()): String =
        t(lang, "小企鹅默认布局", "小企鵝默認佈局", "Fcitx5 Default", "Fcitx5 既定配列")

    fun footerKeyboardLayout(lang: IrisWuLanguage = currentLanguage()): String =
        t(
            lang,
            "推荐布局将逗号键移到空格与句号之间，地球键与小撇键紧贴数字切换键；小企鹅默认布局保持原版键位。",
            "推薦佈局將逗號鍵移到空格與句號之間，地球鍵與小撇鍵緊貼數字切換鍵；小企鵝默認佈局保持原版鍵位。",
            "Recommended moves the comma key between Space and Period, placing the Globe and Apostrophe keys next to ?123; Fcitx5 Default keeps the original arrangement.",
            "おすすめ配列はコンマキーをスペースとピリオドの間に移動し、地球キーとアポストロフィキーを ?123 の隣に配置します。Fcitx5 既定配列は元の配置のままです。"
        )

    fun sectionLumozyComment(lang: IrisWuLanguage = currentLanguage()): String =
        t(lang, "吴语拼音文默认汉字注释", "吳語拼音文默認漢字註釋", "Shanghainese Pinyin Default Hanzi Annotations", "呉越語ピンイン既定漢字注釈")

    fun lumozyCommentOn(lang: IrisWuLanguage = currentLanguage()): String =
        t(lang, "有汉字注释", "有漢字註釋", "With Hanzi", "漢字注釈あり")

    fun lumozyCommentOff(lang: IrisWuLanguage = currentLanguage()): String =
        t(lang, "无汉字注释", "無漢字註釋", "No Hanzi", "漢字注釈なし")

    fun footerLumozyComment(lang: IrisWuLanguage = currentLanguage()): String =
        t(
            lang,
            "控制吴语拼音文候选词后默认是否附带汉字注释（出厂默认有汉字注释）；键盘内仍可临时切换，重新进入键盘时回归此处默认值。",
            "控制吳語拼音文候選詞後默認是否附帶漢字註釋（出廠默認有漢字註釋）；鍵盤內仍可臨時切換，重新進入鍵盤時回歸此處默認值。",
            "Controls whether Shanghainese Pinyin candidates include Hanzi annotations by default (enabled by factory default). You can still toggle it temporarily in the keyboard.",
            "呉越語ピンインの候補に既定で漢字注釈を表示するかを指定します（工場出荷時はあり）。キーボード内で一時的に切り替えも可能です。"
        )

    fun sectionLumozyAssist(lang: IrisWuLanguage = currentLanguage()): String =
        t(lang, "吴语拼音文辅助", "吳語拼音文輔助", "Shanghainese Pinyin Assist", "呉越語ピンイン補助")

    fun tLumozyAutoCap(lang: IrisWuLanguage = currentLanguage()): String =
        t(lang, "句首自动大写", "句首自動大寫", "Auto-Capitalization", "文頭自動大文字")

    fun dLumozyAutoCap(lang: IrisWuLanguage = currentLanguage()): String =
        t(
            lang,
            "输入光标位于句首时，虚拟键盘自动开启首字母大写",
            "輸入光標位於句首時，虛擬鍵盤自動開啟首字母大寫",
            "Automatically enables Shift on the virtual keyboard at sentence starts",
            "カーソルが文頭にあるとき、仮想キーボードのシフトを自動で有効にします"
        )

    fun tLumozyAutoSpace(lang: IrisWuLanguage = currentLanguage()): String =
        t(lang, "词汇间自动空格", "詞彙間自動空格", "Auto-Space Between Words", "単語間の自動スペース")

    fun dLumozyAutoSpace(lang: IrisWuLanguage = currentLanguage()): String =
        t(
            lang,
            "词汇上屏及部分标点输入后自动补入词间空格",
            "詞彙上屏及部分標點輸入後自動補入詞間空格",
            "Automatically inserts a space after committing words and punctuation",
            "単語や句読点の確定後にスペースを自動挿入します"
        )

    fun tLumozySmartSpaceFix(lang: IrisWuLanguage = currentLanguage()): String =
        t(lang, "误按空格自动纠错", "誤按空格自動糾錯", "Auto-Fix Accidental Space", "誤入力スペースの自動補正")

    fun dLumozySmartSpaceFix(lang: IrisWuLanguage = currentLanguage()): String =
        t(
            lang,
            "自动空格后多按一次空格将自动回退修复；按第二次空格起正常输入空格",
            "自動空格後多按一次空格將自動回退修復；按第二次空格起正常輸入空格",
            "Automatically corrects one accidental extra space after auto-spacing; pressing Space a second time inserts a space normally",
            "自動スペース直後の1回目の余分なスペースを自動補正し、2回目以降は通常どおりスペースを入力します"
        )

    fun tLumozyPunctEatSpace(lang: IrisWuLanguage = currentLanguage()): String =
        t(lang, "标点前自动回吃空格", "標點前自動回吃空格", "Eat Space Before Punctuation", "句読点前のスペース自動削除")

    fun dLumozyPunctEatSpace(lang: IrisWuLanguage = currentLanguage()): String =
        t(
            lang,
            "输入逗号、句号等标点时自动回吃前方的空格",
            "輸入逗號、句號等標點時自動回吃前方的空格",
            "Automatically deletes a preceding space before commas, periods, and similar punctuation",
            "コンマやピリオドなどの入力時に直前のスペースを自動で削除します"
        )

    fun footerLumozyAssist(lang: IrisWuLanguage = currentLanguage()): String =
        t(
            lang,
            "以上辅助选项仅在吴语拼音文方案中生效，修改后立即生效，无需重新部署。",
            "以上輔助選項僅在吳語拼音文方案中生效，修改後立即生效，無需重新部署。",
            "These assist options apply only to Shanghainese Pinyin and take effect immediately without redeploying.",
            "上記の補助オプションは呉越語ピンインスキームでのみ有効で、変更は再配置なしで即座に反映されます。"
        )

    fun footerApply(lang: IrisWuLanguage = currentLanguage()): String =
        t(
            lang,
            "所有设置修改后均自动实时生效，无需手动重新部署。",
            "所有設置修改後均自動實時生效，無需手動重新部署。",
            "All settings take effect automatically in real time — no manual redeploy needed.",
            "すべての設定は変更と同時に自動で即時反映されます。手動での再配置は不要です。"
        )

    fun resetButton(lang: IrisWuLanguage = currentLanguage()): String =
        t(lang, "恢复出厂设定", "恢復出廠設定", "Reset to Factory Defaults", "工場出荷時の設定に戻す")

    fun resetDialogTitle(lang: IrisWuLanguage = currentLanguage()): String =
        t(lang, "恢复出厂设定", "恢復出廠設定", "Reset to Factory Defaults", "工場出荷時の設定に戻す")

    fun resetDialogMessage(lang: IrisWuLanguage = currentLanguage()): String =
        t(
            lang,
            "确定将所有小鸢设置恢复为出厂默认值吗？",
            "確定將所有小鳶設置恢復為出廠默認值嗎？",
            "Reset all Iris Wu settings to factory defaults?",
            "すべての小鳶設定を工場出荷時の既定値に戻しますか？"
        )

    fun resetDialogConfirm(lang: IrisWuLanguage = currentLanguage()): String =
        t(lang, "恢复默认", "恢復默認", "Reset", "戻す")

    fun resetDialogCancel(lang: IrisWuLanguage = currentLanguage()): String =
        t(lang, "取消", "取消", "Cancel", "キャンセル")

    fun resetDoneToast(lang: IrisWuLanguage = currentLanguage()): String =
        t(lang, "已恢复出厂设定并重新部署完成", "已恢復出廠設定並重新部署完成", "Factory defaults restored & redeployed", "工場出荷時の設定に戻し、再配置が完了しました")

    fun resetFailedToast(lang: IrisWuLanguage = currentLanguage()): String =
        t(lang, "已恢复出厂设定，重新部署未完成", "已恢復出廠設定，重新部署未完成", "Factory defaults restored, redeploy failed", "工場出荷時の設定に戻しましたが、再配置に失敗しました")

    fun deployingToast(lang: IrisWuLanguage = currentLanguage()): String =
        t(lang, "正在重新部署 Rime 方案…", "正在重新部署 Rime 方案…", "Redeploying Rime schemas…", "Rime スキームを再配置中…")

    fun deployedToast(lang: IrisWuLanguage = currentLanguage()): String =
        t(lang, "已应用并重新部署完成", "已應用並重新部署完成", "Applied & redeployed", "適用して再配置が完了しました")

    fun deployFailedToast(lang: IrisWuLanguage = currentLanguage()): String =
        t(lang, "保存成功，重新部署未完成", "儲存成功，重新部署未完成", "Saved, redeploy failed", "保存済み・再配置に失敗しました")

    fun updateDialogTitle(lang: IrisWuLanguage = currentLanguage()): String =
        t(lang, "发现新版本", "發現新版本", "New Version Available", "新しいバージョンが見つかりました")

    fun updateDialogMessage(latestVersion: String, lang: IrisWuLanguage = currentLanguage()): String =
        t(
            lang,
            "小鸢吴语输入法Android版已发布新版本 v$latestVersion，是否前往下载更新？",
            "小鳶吳語輸入法Android版已發布新版本 v$latestVersion，是否前往下載更新？",
            "Iris Shanghainese Keyboard (Android) v$latestVersion is now available. Would you like to download the update?",
            "小鳶呉越語入力法Android版の新しいバージョン v$latestVersion が公開されました。ダウンロードページへ移動しますか？"
        )

    fun updateActionNow(lang: IrisWuLanguage = currentLanguage()): String =
        t(lang, "更新", "更新", "Update", "更新")

    fun updateActionLater(lang: IrisWuLanguage = currentLanguage()): String =
        t(lang, "暂不更新", "暫不更新", "Not Now", "後で更新")

    fun updateNotificationMessage(latestVersion: String, lang: IrisWuLanguage = currentLanguage()): String =
        t(
            lang,
            "小鸢吴语输入法Android版 v$latestVersion 已发布，点击「更新」前往下载。",
            "小鳶吳語輸入法Android版 v$latestVersion 已發布，點擊「更新」前往下載。",
            "Iris Shanghainese Keyboard (Android) v$latestVersion is available. Tap Update to download.",
            "小鳶呉越語入力法Android版 v$latestVersion が公開されました。「更新」をタップしてダウンロードしてください。"
        )

    fun updateChannelName(lang: IrisWuLanguage = currentLanguage()): String =
        t(lang, "版本更新", "版本更新", "App Updates", "アプリの更新")

    fun updateChannelDescription(lang: IrisWuLanguage = currentLanguage()): String =
        t(
            lang,
            "检测到小鸢吴语输入法Android版有新版本时推送提醒",
            "偵測到小鳶吳語輸入法Android版有新版本時推送提醒",
            "Notifies when a new version of Iris Shanghainese Keyboard (Android) is available",
            "小鳶呉越語入力法Android版の新しいバージョンを検出したときに通知します"
        )
}
