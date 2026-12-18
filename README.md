# 语燕输入法 K 版 · YuyanImeK

<p align="center">
  <b>基于语燕输入法持续定制的 Android 输入法</b><br/>
  Rime 内核 · Android 6.0+ · 乱序 17 键 · 单键客制化 · 主题换肤 · 离线语音
</p>

<p align="center">
  <img src="docs/readme/keyboard-17.png" width="270" alt="乱序 17 键" />
  <img src="docs/readme/keyboard-9.png" width="270" alt="中文 9 键" />
  <img src="docs/readme/keyboard-26.png" width="270" alt="拼音全键 + 候选" />
</p>

<p align="center">
  <a href="https://github.com/kuangru52/YuyanImeK">GitHub 主页</a> ·
  <a href="https://github.com/gurecn/YuyanIme">上游语燕输入法</a> ·
  当前版本 <b>K113</b>
</p>

语燕输入法 K 版（YuyanImeK）基于开源项目 [语燕输入法](https://github.com/gurecn/YuyanIme) 二次开发，保留原版以 Rime 为核心的输入能力与轻量设计，重点扩展**主题皮肤、单键客制化、词库管理、候选词体验、中英混输、离线语音与手势交互**。

> K 版不是语燕官方版本，也不代表原作者的开发路线。目标是在原版输入体验之上，把"可定制"和"顺手"做到更细。

---

## 目录

- [能力一览](#能力一览)
- [键盘布局：9 键 / 17 键 / 26 键 / 笔画](#键盘布局9-键--17-键--26-键--笔画)
- [中英混输：中文布局里直接打英文](#中英混输中文布局里直接打英文)
- [主题与单键客制化](#主题与单键客制化)
- [背景透明与高斯模糊](#背景透明与高斯模糊)
- [隐藏手势全公开](#隐藏手势全公开)
- [单手模式](#单手模式)
- [悬浮键盘](#悬浮键盘)
- [表情、符号与工具栏](#表情符号与工具栏)
- [词库、语音与输入能力](#词库语音与输入能力)
- [与原版语燕的区别](#与原版语燕的区别)
- [构建与安装](#构建与安装)
- [更新日志](#更新日志)
- [致谢](#致谢)

---

## 能力一览

| 方向 | K 版做了什么 |
|---|---|
| 键盘布局 | 中文 9 键、拼音全键、乱序 17 键、笔画键盘、小鹤双拼，一键切换 |
| 中英混输 | 9 键 / 17 键 / 26 键都能直接出英文候选，英文放在候选第三位，不再来回切中英 |
| 主题 | 内置 15 套渐变、奶霜、薄荷等主题，支持百度 `.bds` 皮肤导入、`.yus` 主题导入导出、可视化编辑 |
| 客制化 | 单个按键的颜色、上滑符号、滑动手势可独立配置，可导出为 YUS 主题 |
| 外观 | 键盘背景高斯模糊、深浅遮罩透明度、玻璃高光边框、按键不透明度 |
| 手势 | 空格滑动移光标 / 翻候选、删除键左滑撤回删除、键位上滑符号、长按 Logo 编辑工具栏、斜滑进单手、双击横杠退出悬浮 |
| 其它 | 首笔画筛选、离线语音、外部词库导入（`.scel` / `.bdict` / `.qcel` / `.txt`）、剪贴板与常用语 |

---

## 键盘布局：9 键 / 17 键 / 26 键 / 笔画

<p align="center">
  <img src="docs/readme/keyboard-26.png" width="210" alt="拼音全键" />
  <img src="docs/readme/keyboard-9.png" width="210" alt="中文 9 键" />
  <img src="docs/readme/keyboard-17.png" width="210" alt="乱序 17 键" />
  <img src="docs/readme/keyboard-stroke.png" width="210" alt="笔画键盘" />
</p>

工具栏左侧的键盘图标即可切换布局，也可以在设置里指定默认布局：

<p align="center">
  <img src="docs/readme/panel-layout.png" width="560" alt="布局切换面板" />
</p>

- **拼音全键**：标准 26 键，顶栏胶囊按键放常用标点与笔画筛选入口。
- **中文 9 键**：九宫格输入，适合单手快速打字。
- **乱序 17 键**：把高频字母组合压到 17 个键面上，键位图重排以减少手指移动；`HP / SH / ZH / CH` 等键面都带多字母，同一路径可以命中不同字母组合。
- **笔画键盘**：横竖撇捺折直接选笔画，配合首笔画筛选查生僻字。
- **语音键盘**：面板里的「语音输入」切过去就是按住说话的语音键盘（见下文语音章节）。

> 乱序 17 键的键面字母是"多字母展开"的：打 `hello` 时按 `HP` 或 `SH` 起手都能出候选，不必死记唯一路径。

---

## 中英混输：中文布局里直接打英文

在 9 键、乱序 17 键、26 键里都能输入英文单词，英文候选固定出现在**候选第三位**，命中开关沿用设置里的「中英混输」，不需要切到英文键盘再切回来。

<p align="center">
  <img src="docs/readme/cn-en-hello.png" width="250" alt="17 键打 hello" />
  <img src="docs/readme/cn-en-sh-route.png" width="250" alt="换一个键位也能打 hello" />
  <img src="docs/readme/cn-en-shopping.png" width="250" alt="多键编码打 shopping" />
</p>

- `hello`：`SH → WZ → L → L → oXv`，或 `HP → …` 起手同样可选到。
- `shopping`：`SH → HP → oXv → HP → HP → JK → NR → G`，键面字母会按组合自动展开。
- 9 键下直接敲字母序列即可，英文候选与中文候选同栏展示。

---

## 主题与单键客制化

设置首页把常用项集中在一屏，主题、按键效果、键盘设置、背景设置、按键客制化都在「外观与交互」里：

<p align="center">
  <img src="docs/readme/settings-home.png" width="215" alt="设置首页" />
  <img src="docs/readme/theme-page.png" width="215" alt="主题页（顶部实时预览）" />
  <img src="docs/readme/theme-gallery.png" width="215" alt="主题库：15 套内置主题" />
</p>

- 主题页顶部是**实时预览键盘**，改了立刻能看到效果。
- 主题库内置 15 套配色：青瓷月白、蜜桃奶霜、雾霭青蓝、薄荷汽水、珊瑚晴白、焦糖拿铁、月虹渐变 17 / 26、复刻-微信、琥珀暗金、松林夜雨……每张卡片右下的小圆点是该主题的主色。
- 亮色 / 暗色主题分开设置，可指定只对某个应用生效（例如只给 QQ 用暗色主题）。
- 支持跟随系统夜间模式，覆盖手动选择。
- 支持百度 `.bds` 皮肤导入（含 9-Patch 拉伸、`light` / `dark` 资源识别），以及 `.yus` 原生主题的导入导出。

「月虹渐变 17」这种逐键渐变的主题应用后长这样，同一套键位从紫到青一路过渡：

<p align="center">
  <img src="docs/readme/theme-gradient.png" width="330" alt="应用月虹渐变 17 后的键盘" />
</p>

单键客制化：点预览图里输入区的任意按键，就能单独改这个键的颜色、上滑符号和下滑功能：

<p align="center">
  <img src="docs/readme/key-custom-list.png" width="250" alt="按键客制化入口" />
  <img src="docs/readme/key-custom-detail.png" width="230" alt="单键定制面板：上滑符号、下滑功能、按键背景色" />
</p>

下滑功能可以从「无 / 全选 / 复制 / 粘贴 / 剪切 / 清空」里挑，设好之后在这个键上往下滑即触发，不用去翻工具栏。调好的整套配色可以「导出为 YUS 主题」带走，也可以一键恢复默认。

---

## 背景透明与高斯模糊

设置 → 外观与交互 → 背景设置，可以让键盘不再是一块实心色板：

<p align="center">
  <img src="docs/readme/bg-settings.png" width="215" alt="背景设置：模糊半径、遮罩透明度、按键不透明度" />
  <img src="docs/readme/bg-blur.png" width="260" alt="半透明 + 高斯模糊的键盘" />
</p>

- **键盘高斯模糊**：Android 12+ 生效，只对不带壁纸的 `.yus` 主题开放（百度皮肤与带壁纸主题会自动禁用）。
- **模糊半径**：默认 30dp，越大背后的内容越糊。
- **浅色 / 深色遮罩不透明度**：控制键盘底色压暗或提亮的程度。
- **玻璃高光边框**：给键帽加一层拟真折射与描边高光。
- **按键不透明度**：调到 40% 左右，键盘就变成半透明的毛玻璃，能看清下面被遮住的内容。

---

## 隐藏手势全公开

这些操作没有按钮，全靠手势：

<p align="center">
  <img src="docs/readme/gesture-space.png" width="250" alt="空格左右滑" />
  <img src="docs/readme/gesture-delete.png" width="250" alt="删除键左滑撤回删除" />
  <img src="docs/readme/gesture-symbol.png" width="250" alt="键位上滑与长按" />
</p>

| 手势 | 位置 | 效果 |
|---|---|---|
| 左右滑动 | 空格键 | 有候选时翻候选，无候选时移动光标 |
| 左滑 | 删除键 | 撤回删除：恢复刚刚被删掉的内容 |
| 上滑 | 任意键位 | 输出该键的上滑符号（灵敏度可调） |
| 长按 | 任意键位 | 弹出该键的符号选择面板 |
| 长按 | 工具栏 Logo | 进入功能栏编辑态，可拖动排序、点条目删除 |
| 斜滑 | 左上 Logo ／ 右上折叠键 | 非输入状态下进左手 ／ 右手单手模式 |
| 双击 | 悬浮键盘底部横杠 | 退出悬浮，恢复全宽键盘 |
| 左右滑动 | 候选栏 | 翻页 |
| 左右滑动 | "按住说话"上方空白长条 | 移动输入光标 |
| 长按 | 空格键 | 直接进语音输入 |

这些行为都能在「键盘设置 → 按键与手势」里单独开关或调灵敏度：

<p align="center">
  <img src="docs/readme/keyboard-settings.png" width="235" alt="按键与手势设置" />
</p>

---

## 单手模式

不在输入状态时，用两个斜滑手势切换，不用进设置翻菜单：

- 左上角 **Logo 向右下斜滑** → 左手单手模式
- 右上角 **折叠键 ∨ 向左下斜滑** → 右手单手模式

<p align="center">
  <img src="docs/readme/onehand-left.png" width="240" alt="左手单手模式" />
  <img src="docs/readme/onehand-right.png" width="240" alt="右手单手模式" />
</p>

进入单手模式后：键盘收靠一侧，空白区出现两个圆按钮——**十字箭头退出单手**、**键盘图标左右手互换**；此时斜滑手势不再响应，避免误触。

---

## 悬浮键盘

Logo 菜单里点「悬浮键盘」，整块键盘会缩成居中卡片浮在屏幕上，方便看它挡住的内容：

<p align="center">
  <img src="docs/readme/float-keyboard.png" width="300" alt="悬浮键盘，双击底部横杠退出" />
</p>

- 卡片可以拖着换位置，宽度比全宽键盘窄一圈，两侧露出页面内容。
- 退出只要**双击卡片底部的横杠**，立刻回到全宽键盘，不用进设置。

---

## 表情、符号与工具栏

<p align="center">
  <img src="docs/readme/panel-emoji.png" width="280" alt="表情面板" />
</p>

- 表情面板分「Emoji / 颜文字」，另有最近、笑脸、手势、动物、食物、出行等分类。
- 剪贴板与常用语合并在同一面板，长文本可展开查看。
- 工具栏图标重绘并对齐，左下 Logo 是主题入口，长按可编辑功能栏。

---

## 词库、语音与输入能力

**输入方式**：拼音全键、中文 9 键、小鹤双拼、乱序 17 键、笔画输入与首笔画筛选、中英文混合输入、中文联想。

**词库导入**：

| 格式 | 说明 |
|---|---|
| `.scel` | 搜狗细胞词库 |
| `.bdict` | 百度词库 |
| `.qcel` / `.qpyd` | QQ 分类词库 |
| `.txt` / `.csv` | 通用文本词库 |

导入后每个词库独立成卡片，可单独启用 / 停用 / 清除，并按输入方案限定适用范围。文件存放于应用外部目录 `imported_dicts/`，词条写入独立 SQLite 库，不污染 Rime 的 `custom_phrase.txt`。长词候选做过词频与长度加权，避免音节很少时超长词占据候选前排。

**离线语音**：可在设置里配置离线模型下载或导入本地模型，准备完成后不依赖在线识别服务。布局面板右侧的「语音输入」切过去就是专用语音键盘，按住大按钮说话，结果直接上屏：

<p align="center">
  <img src="docs/readme/voice-keyboard.png" width="250" alt="语音键盘：按住说话" />
</p>

---

## 与原版语燕的区别

| 对比方向 | 原版语燕 | K 版的扩展 |
|---|---|---|
| 主题与皮肤 | 内置主题 + 常规设置 | 百度 `.bds` 导入、`.yus` 导入导出、可视化分区编辑、实时预览 |
| 按键定制 | 键盘布局与常规设置 | 单键颜色 / 上滑符号 / 滑动手势独立定制 |
| 中英混输 | 26 键为主的混输 | 9 键、乱序 17 键同样出英文候选，固定第三位 |
| 候选词辅助 | Rime 候选 | 首笔画筛选、长词词频衰减 |
| 词库扩展 | 常见词库 | 独立词库卡片、方案适配、启停与清除 |
| 语音输入 | 原版能力 | 离线语音与本地模型导入 |
| 交互 | 原版工具栏与面板 | 单手斜滑手势、空格滑动、删除左滑、工具栏编辑 |

暂时移除了手写输入：识别效果未达预期，生僻字优先用笔画输入 + 首笔画筛选。

---

## 构建与安装

| 项目 | 信息 |
|---|---|
| 当前版本名 | **K113**（versionCode 由日期生成） |
| Android 最低版本 | Android 6.0（API 23） |
| Compile / Target SDK | 36 |
| 构建工具 | JDK 17 · Gradle 8.9 · AGP 8.3.2 · Kotlin 2.0.0 · CMake 3.22.1 |
| 主要语言 | Kotlin、Java、C / C++ |

```bash
# 注意：Android Studio 自带 JBR 若已是 JDK 25，需显式指定 JDK 17
export JAVA_HOME=/path/to/jdk-17
./gradlew :app:assembleOfflineDebug     # 调试包
./gradlew :app:assembleRelease          # 发布包
```

安装后可先用「设置 → 点击此处开始输入测试」验证键盘是否正常弹出。

> 覆盖安装旧版本时，K 版会清理用户目录里遗留的老版本主题文件，只保留当前内置主题，避免旧主题因兼容问题不显示；主题导入失败不会残留资源文件；亮/暗两套主题删除其中一个时，共享资源会保留，两个都删除才清理。

---

## 更新日志

**K113**

- 新增中英混输 P0：9 键与乱序 17 键直接出英文候选，英文固定候选第三位，复用「中英混输」开关。
- 乱序 17 键英文编码改为按键面字母多键展开：`h` 走 `HP / SH / ZH / CH`，`s` 走 `SH / MS`，`z` 走 `ZH / WZ`，`c` 走 `CH / CF`。
- 新增单手模式斜滑手势：Logo 右下斜滑进左手、折叠键左下斜滑进右手；单手模式下手势自动禁用。
- 覆盖安装时清理老版本主题文件，修复新版主题因旧文件残留而不显示的问题。

---

## 致谢

基础能力与部分组件来自这些开源项目：

- [语燕输入法 YuyanIme](https://github.com/gurecn/YuyanIme)
- [语燕输入法 SDK yuyansdk](https://github.com/gurecn/yuyansdk)
- [Rime 输入法引擎 librime](https://github.com/rime/librime)
- [同文输入法](https://github.com/osfans)
- [小企鹅输入法](https://github.com/fcitx5-android/fcitx5-android)
- [雾凇拼音](https://github.com/iDvel/rime-ice)
- [白霜拼音](https://github.com/gaboolic/rime-frost)

本项目为个人二次开发，非语燕官方版本；上游代码与第三方资源遵循其原有许可证，使用或再分发前请阅读仓库 `LICENSE` 与上游声明。

---

## ☕ 赞赏支持

> 又到了互联网要饭环节了，都看到这里了，打赏一瓶可乐不过分吧？

<p align="center">
  <img src="WeChat.png" width="320" alt="微信打赏" />
</p>
