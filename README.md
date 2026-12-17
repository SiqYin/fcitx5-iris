<div align="center">
    <img width="200" height="200" alt="小鸢吴语输入法Android版" src="brand/readme-hero.png">
    <h1>小鸢吴语输入法Android版</h1>
    <p><b>把 Rime 输入引擎与吴语两套方案打进一个 APK，装完即用；内置 App 条件变体设置。</b></p>
</div>

**小鸢吴语输入法Android版**（Iris Shanghainese Keyboard）是 [fcitx5-android](https://github.com/fcitx5-android/fcitx5-android)（小企鹅输入法）的独立发行版：把 Rime 输入引擎与两套吴语方案直接打进**一个 APK**，词库在构建机上预编译好随包分发，安装激活后**开箱即用**——不再需要装插件 APK，也不再需要手动「部署」。

> 西安话两方案（城区音 / 南郊音）已独立为 [蒹葭西安话输入法](https://github.com/SiqYin/fcitx5-jianjia)；iOS 版见 [小鸢吴语输入法Apple版（SiqYin/hamster-iris）](https://github.com/SiqYin/hamster-iris)。

## 内置方案（仅吴语两方案）

| 方案 | schema | 说明 |
|---|---|---|
| 吴语·苏沪混合腔 | `wugniu_suwu` | **默认方案**，全量搜狗词表、`q` 普通话反查、`x` 笔画反查 |
| 吴语拼音文 | `wugniu_lumozy` | 汉字 ⇄ 拼音文互换（复用 `wugniu_suwu` 词典与 `lua/lumozy.lua`） |

输入法只有两个：**Rime（中州韵）** 与 **English**，其中 Rime 是默认输入法。方案菜单在键盘上按 `Ctrl+`` 或 F4 切换。

方案来源：

- 吴语两方案：[SiqYin/wugniu_suwu](https://github.com/SiqYin/wugniu_suwu)（安卓包内同步自该方案库）
- 引擎与界面：上游 [fcitx5-android](https://github.com/fcitx5-android/fcitx5-android) 及 librime 全家

## App 内设置（小鸢设置）

主界面首位「**小鸢设置**」提供与 Apple 版对齐的完整定制能力，蓝色系界面配色（参考 [wugniu_zyinzozin](https://siqyin.github.io/wugniu_zyinzozin/)），App 界面随系统语言自动切换 **简体中文 / 繁體中文 / English / 日本語**（其他语言回退简体中文）：

1. **默认输入方案**滑块：左为吴语混合腔（默认）、右为吴语拼音文；键盘内可临时切换，切到其他输入法再切回时自动回归默认方案。
2. **默认汉字标准**滑块（7 档）：Rime繁体 / 吴语汉字（默认，下方附吴语汉字说明小字）/ 香港繁体 / 台湾正体 / 日本新字体 / 大陆简体 / 雪萤汉字；键盘内也可调节。
3. **键盘布局 — 独立小撇键（`'`）开关**（默认开启）：在小地球右侧、空格键左侧增设独立 `U+0027` 键，Z 键默认符号改为 `` ` ``；关闭后复原常规键位。在苏沪混合腔中兼作音节分隔符与标准 `'` 输出；在吴语拼音文中 `'` 永久接入选词联想（用于词首第 1 调如 `'ciba` 与特定声母阴调如 `m'ehau`/`gn'iu`，不用于词中分隔）。
4. **吴语拼音文辅助**（4 项独立开关，默认全开）：句首自动大写（联动虚拟键盘 Shift）、词汇间自动空格、误按空格自动纠错（短促右闪后回弹，按第二次起正常空格）、标点前自动回吃空格。
5. **兼容吴语协会拼音**开关（默认打开：`q→h`、`gni→nyi/ny`、`er→r`）。
6. **11 个变体合并开关**（默认全开）：尖团不分、干官不分、求拳不分、打党不分、走酒不分、李旅不分、麻摩不分、郭国不分、袜麦不分、司书不分、uen 韵简拼。
7. **u 韵变体**滑块（5 档）：依苏州 / 依评弹音 / 依苏沪混合腔 / 依上海 / 兼容（默认）。
8. **注拼音字数**输入框（默认 `1`，可填 `0–10`，`0` 即不备注）。
9. **容差规则裁定**：`au ⇒ ao`、`ao ⇒ oa` 按设置规范不启用；`oe ⇒ eo` 默认启用；键盘皮肤等原版外观保持不变。

修改拼音变体与注拼音字数后点击页末「**应用并重新部署**」生效；键盘布局与吴语拼音文辅助选项修改后立即生效，无需重新部署；默认方案与汉字标准在下次进入键盘时生效。

## 下载

见 [Releases](https://github.com/SiqYin/fcitx5-iris/releases)。每个 Release 提供 **4 个 APK**，对应 4 个 ABI，一般手机选 **arm64-v8a**。

安装后打开应用，按引导在系统设置中启用「小鸢吴语输入法Android版」并切换为默认输入法，即可直接打字。

## 更新提醒

调出键盘时会在后台查一次新版：有更新就弹一条**系统通知**，点通知里的「更新」前往下载页。同一版本只提醒一次——无论点了更新、划掉了通知、还是没理会，只要版本没再升高就不会重复打扰。

## 与旧直装包的关系

本仓库整合了 [SiqYin/fcitx5-wugniu](https://github.com/SiqYin/fcitx5-wugniu)（吴语）的输入方案。包名不同（`io.github.siqyin.iris`），可与旧包并存安装。

## 开箱即用的原理

- 构建时（CI）在 Ubuntu 上用与安卓包**同版本的 librime**（1.16.1，取自 `lib/fcitx5/src/main/cpp/prebuilt` 子模块）编译 `rime_deployer`，按默认设置把 2 个吴语方案与全部词典编译成 `table/prism/reverse` 产物，连同 `buildinfo.txt` 版本戳打进 APK 的 `assets/usr/share/rime-data/build/`；
- 应用首次启动时（`Fcitx.prepareRimePrebuiltDeployment` / `RimePreset`）按 App 默认设置生成 `wugniu_suwu.custom.yaml`，对比 `.iris_buildinfo` 并预写 `user.yaml`（`var/last_build_time` 与 `var/previously_selected_schema`），实现**开箱秒级可用**；
- 当用户在「小鸢设置」中更改开关并点击「应用并重新部署」时，App 重新写入 `wugniu_suwu.custom.yaml` 并触发 Rime 重新部署编译。

## 构建

```bash
git clone --recurse-submodules https://github.com/SiqYin/fcitx5-iris.git
cd fcitx5-iris
./gradlew :app:assembleRelease
```

## 许可证

遵循上游 `fcitx5-android` 与 `fcitx5-rime` 的 LGPL-2.1-or-later 许可协议。
