<div align="center">
  <img src="website/assets/icon.png" width="96" height="96" alt="inktalk Logo">
  <h1>inktalk</h1>
  <p><strong>开口即文字的 Android 语音输入法</strong></p>
  <p>Voice-first Android IME — speak and see text appear in real time</p>

  [![MIT License](https://img.shields.io/badge/license-MIT-blue.svg)](LICENSE)
  [![Android](https://img.shields.io/badge/platform-Android%2026%2B-green.svg)](https://developer.android.com)
  [![Version](https://img.shields.io/badge/version-0.5.9-orange.svg)](https://github.com/febtancot/InkTalk/releases)

  [🌐 官网 Website](https://inktalk.liveby.app) · [📖 配置指南](https://inktalk.liveby.app/config-guide.html) · [⬇️ 下载 APK](https://pub-f7277fb77b4246769bf8ad8e93fb834d.r2.dev/InkTalk-0.5.9-release.apk)
</div>

---

InkTalk 是一款**语音优先**的 Android 输入法。点击即说、实时上屏，基于火山引擎「豆包流式语音识别大模型 2.0」，并提供手写、轻量数字键盘和可选全键盘；还可接入任意 OpenAI 兼容大模型完成自由语音指令、总结、翻译与整理。

默认仍使用轻量数字键盘。需要连续键入文字时，可在设置中启用全键盘，以同一入口输入整句中文拼音、英文、数字和符号；Rime 智能拼音实验引擎默认关闭，失败时自动回退到轻量本地引擎。

### 为什么选择 InkTalk？

- 🎤 **真正的语音优先输入法** — 不是在键盘上加一个语音按钮，而是完全为语音输入设计
- ⚡ **200ms 低延迟实时上屏** — 双向流式识别，边说边出字
- 🧠 **内置 AI Chat 入口** — 语音指令改稿、总结、翻译，不离开当前应用
- ✍️ **手写精修搭档** — 语音 + 手写组合，局部修改的最佳方案
- 🔢 **轻量数字键盘** — 数字、小数、正负号、日期和时间无需逐个口述
- ⌨️ **可选全键盘** — 整句拼音、部分选词、候选翻页、本地学习、英文大小写、数字和常用符号共用一个输入面板
- `>_` **Agent CLI 语音** — 主语音页一键切换，按 Agent 加载命令热词并先生成可检查草稿
- 📋 **每日输入整理** — AI 自动生成当日输入摘要，高效回顾
- 🔥 **自适应热词** — 从每日记录逐字选择热词，并审核自动候选与可能纠错
- 🔒 **隐私安全** — 凭据只存本机；项目代码采用 MIT 协议，第三方资源保留原许可证

## 0.5.9 更新

窄屏默认显示 CLI 和整理，翻译、润色收进「更多」菜单；宽屏完整显示左上角功能。开启语音命令模式时恢复正常面板高度，取消后恢复默认布局及极简高度设置。详见 [发布说明](output/InkTalk-0.5.9-工具栏与命令模式布局修复.md)。

## 0.5.8 更新

修复 AI 结果跨输入框写入、CLI 送入后的草稿变更、命令引号与风险识别、保密输入大小写、录音错误与尾音交付、跨日整理及无效 AI 地址处理。普通 AI 操作在输入目标变化或无法验证编辑器快照时拒绝写入。详见 [发布说明](output/InkTalk-0.5.8-输入安全与稳定性修复.md)。

## 功能亮点

- 🎤 **中英混合与英文优先**：设置为“实时中英混合”时，中英文共用 `bigmodel_async`；设置为“英文优先定稿”时，可在中文与 English 间切换，English 使用 `bigmodel_nostream + en-US`。
- `>_` **CLI 语音场景**：顶部 `CLI` 是常驻一键入口。开启后可选择自动、Codex、Claude、Copilot、Cursor 或 Grok，并在「命令 / 提示」语音间切换。命令语音关闭自动标点和语义顺滑，识别内容会实时显示在草稿光标处；所有结果仍只进入 InkTalk 草稿。
- 🧩 **Agent 命令目录**：内置 Codex CLI、Claude Code、GitHub Copilot CLI、Cursor CLI 与 Grok Build 的规范入口、常用子命令和 Slash Commands。当前规范可执行文件分别为 `codex`、`claude`、`copilot`、`agent`、`grok`。
- 🛡️ **CLI 受控发送**：普通命令先「送入」终端，用户核对后再发送 Enter。权限绕过、always-approve、`--force`、`--yolo` 和高风险 Shell 命令会要求额外确认；界面只报告“已发送”，不声称命令执行成功。
- 🔢 **数字键盘或全键盘**：默认入口提供 `0–9`、`00`、小数点、正负号、冒号和斜杠。设置中启用「全键盘」后，同一位置改为键盘图标，并提供整句拼音、部分选词、候选翻页、英文大小写、数字和常用符号；点击麦克风可返回语音输入。
- 🧠 **两级拼音引擎与本地学习**：轻量 TSV 引擎支持硬分隔和缺词组合；可选 Rime 实验引擎提供离线整句解码。已选择候选只在本机按「拼音、词语、次数、时间」学习，可关闭或清除；敏感字段与 `IME_FLAG_NO_PERSONALIZED_LEARNING` 输入框不记录。
- 🖱️ **键盘触控增强**：候选及候选栏的翻页/展开按钮使用 48dp 触控区，支持候选分页、长按符号、按住连续删除、空格左右滑动光标、一次大写和大写锁定；回车键跟随搜索、发送、下一项或完成等宿主动作。
- ✍️ **中英文手写**：中文和英文 ML Kit 模型并行识别并自动合并候选，不需要手动切换语言；固定候选栏避免识别结果出现时画板跳动。
- 🔥 **每日热词与纠错候选**：每条原始记录可按字展开，支持选择一个或多个片段并加入热词；当日整理会生成待确认候选。InkTalk 还会记录可验证的删除与后续输入，将短文本变化显示为可能纠错，用户确认后才加入。
- 🚀 **用户热词优先**：用户确认的热词优先占用 ASR 热词预算，内置词使用剩余预算；已有自定义词表和主动清空状态保持不变。
- ⬇️ **安全在线更新**：设置页可检查官网更新清单；APK 下载后必须通过 SHA-256、包名和当前签名证书校验，再交由 Android 系统确认安装。
- ⌨️ **常用编辑键**：工具栏在回车后提供空格键；设置入口位于键盘右下角。
- 📐 **可选极限高度**：默认语音模式可压缩到 `128dp`，保留顶部功能栏、麦克风与设置按钮；快捷键恢复 `240dp`，数字键盘、全键盘和手写恢复 `340dp`，CLI 键盘目标高度为 `400dp`。全键盘高度上限为屏幕高度的 85%，其余模式为 50%。
- 👐 **内屏单手布局**：内屏横屏极限模式可把单排工具栏、麦克风和设置集中到左侧或右侧，并持久保存选择；内屏竖屏恢复外屏式布局，避免半屏空间不足。
- ↔️ **宽屏键盘同侧切换**：数字键盘或全键盘启动后占用用户设置的语音输入侧，语音控制区自动移到另一侧；关闭键盘后恢复原语音布局。
- ⚡ **低延迟**：使用官方推荐的双向流式优化版端点（bigmodel_async），200 ms 音频分包，结果变化才下发。
- ☀️ **识别期间常亮**：从连接开始到最终结果返回期间阻止系统因无操作自动息屏；会话结束后恢复系统策略。
- 🧠 **AI 文本处理**：优先对编辑框中当前选中的文本执行总结 / 中英互译 / 整理；没有选中文本时处理本次语音内容。接入任意 OpenAI 兼容 API，可选择追加结果或直接替换原文。
- ✦ **自由语音指令**：麦克风左侧使用无文字胶囊，在“普通麦克风 / 带星标的指令麦克风”间滑动切换。指令模式中的下一段语音只作为修改要求，不会写入文本框。支持选区修改、空文本生成和全文修改；选区模式优先使用完整文本框作为上下文；宿主仅提供局部上下文时使用可验证的选区及其附近文本，结果只替换选区。模型结果先在面板中预览，确认后才写入。
- 🔥 **热词**：通用语音内置 AI、科技、互联网企业与 IELTS 中英文词表；CLI 另有 Linux/Shell 常用命令、口述符号、Agent 词包与自定义词，并按上下文和预算动态选择。两类热词分别管理。
- ⌘ **快捷键面板**：点工具栏 ⌘ 以横向滑动动画切换编辑快捷键：ESC / Tab / 全选 / 复制 / 粘贴 / 撤销（Ctrl+Z）/ 方向键；按键采用 5×2 等宽网格。
- 🔄 **输入法切换**：右上键盘按钮切换到下一个输入法，长按打开系统输入法选择器。
- 📳 **系统触觉反馈**：麦克风、模式切换、AI 工具、编辑键和快捷键使用 Android 原生触觉反馈；长按连续删除时每次删除都会触发轻震。反馈自动遵循系统“触摸反馈”开关，不额外申请震动权限。
- 🎛️ **可控参数**：智能标点、逆文本规范化（ITN）、语义顺滑（DDC）均可在设置中开关。
- 🔒 **凭据不内置**：App ID / Access Token / API Key 默认存放在本机 SharedPreferences。配置导出文件会包含这些凭据，需按密钥文件妥善保管。
- 💾 **配置迁移**：通过独立的“导入与导出”页面备份语音识别、热词、AI 和输入模式配置；每日输入记录不会写入配置文件。

## 接入原理（火山引擎 SAUC 协议）

文档：[双向流式语音识别 WebSocket](https://docs.volcengine.com/docs/6561/2630027?lang=zh)

- 端点：`wss://openspeech.bytedance.com/api/v3/sauc/bigmodel_async`
- 资源 ID：`volc.seedasr.sauc.duration`（豆包流式语音识别大模型 2.0 · 小时版）
- 握手 Header：`X-Api-Resource-Id`、随机 `X-Api-Request-Id` 和 `X-Api-Sequence: -1`。新版控制台使用 `X-Api-Key`；旧版控制台使用 `X-Api-App-Key` + `X-Api-Access-Key`。响应头 `X-Tt-Logid` 用于排错。
- 二进制协议：4 字节 header + 请求序号 + payload size + payload，整数使用大端，payload 使用 gzip 压缩。首包序号为 1，后续音频包递增。
- 音频：16 kHz / 单声道 / PCM s16le，200 ms 一包；结束时发送带负序号的尾包。
- 识别参数：`enable_nonstream=true`（async 端点专属二遍识别，`definite` 仅由二遍输出）、`show_utterances=true`、`result_type=single`、`end_window_size=800`。
- 热词：按用户顺序选取，并使用保守的 80-token 客户端预算，避免超过服务端 100-token 上限后被静默截断。

## 准备工作

1. 开通服务：火山引擎控制台 → 语音技术 → 开通「豆包流式语音识别大模型 2.0」（按音频时长计费）。新版控制台获取 **API Key** 即可；旧版控制台则需 **APP ID** + **Access Token**。
2. （可选）准备任意 OpenAI 兼容 API 的 Base URL / API Key / 模型名，用于 AI 功能。

## 构建

需要 JDK 17+ 与 Android SDK（本工程使用 compileSdk 37 / minSdk 26、NDK 28.0.13004108、CMake 3.31.6）。首次原生构建会运行 `prepareLibrimeSources`，从固定 commit 下载并校验 librime 与 Boost 源码；下载目录已忽略，不会进入 Git。可使用 `INKTALK_LIBRIME_VENDOR_DIR` 复用外部源码缓存：

```bash
# 首次构建会自动下载 Gradle、Android 原生工具链和固定版本的 Rime 构建源码
./gradlew :app:assembleDebug
# 产物：app/build/outputs/apk/debug/app-debug.apk
```

## 安装与使用

1. 安装 APK，打开 InkTalk 设置页。
2. 按「快速开始」三步走：启用输入法 → 切换到 InkTalk → 授予录音权限。
3. 填入 API Key（或旧版的 App ID + Access Token），点「测试 ASR 连接」验证握手和首包协议（成功后显示 logid）。
4. 如需调整内置词表，在「词表与数据 → 编辑热词」中逐行编辑并保存。
5. 在任意输入框唤出 InkTalk，选择中文或 English 后，点击大麦克风开始说话；再次点击结束。默认可点击麦克风左侧的拨号盘图标输入数字。需要完整键盘时，先在「输入法布局」中启用「全键盘」，再点击同一位置的键盘图标。
6. 使用自由指令时，先按需选中文字，再点“指令”并说出修改要求。无选区的非空文本框会进入全文修改，空文本框会在光标处生成；检查预览后点“替换”。
7. 使用 Agent CLI 时，直接点击顶部 `CLI`。选择 Agent 和「命令 / 提示」后点击麦克风；检查规范化草稿，再点「送入」，核对终端内容后点「执行」。点击键盘图标可打开 CLI 键盘；输入密码前使用盾牌切换到保密直输。

## 已知限制

- AI 结果默认追加在选中文本或本次语音原文之后。设置中开启“直接替换原文”后，InkTalk 会优先替换当前选中文本；没有选中文本时，才替换本次语音原文。若处理期间选区、光标或原文发生变化，会取消写入以避免误删。
- 指令模式依赖宿主 App 通过 Android `InputConnection.getExtractedText()` 提供可靠的完整文本和选区。若宿主只提供局部上下文，只允许处理可验证的选区，不会把残缺文本当作全文。
- 指令模式单次完整上下文上限为 6,000 个 UTF-16 字符，且在密码、PIN 等敏感输入框中禁用。处理期间只要全文、选区或光标发生变化，旧结果就不能写入。
- AI 响应慢可能与模型默认开启「思考模式」有关。「关闭思考模式」会同时发送 `enable_thinking=false`、`thinking={type:disabled}` 和 `reasoning_effort=minimal` 三种兼容参数；部分提供方会因未知参数返回 HTTP 400，此时应关闭该开关，并按照 [API 配置与获取指南](output/InkTalk-API-配置与获取指南.md)选择当前支持的模型。
- InkTalk 默认不再设置 120 秒本地上限。当前火山引擎双向流式接口文档未声明固定的单次会话最大时长；实际连接仍可能因服务端策略、网络或系统资源状态而结束。
- 火山引擎的 `bigmodel_async` 不能固定 `language` 参数，因此“实时中英混合”不严格过滤中文；“英文优先定稿”虽发送 `en-US`，也仍可能返回中文内容。
- 识别参数（语言、采样率 16k、endpointing 800ms）暂为固定推荐值，未全部开放到设置页。
- 快捷键面板的「撤销」发送的是 Ctrl+Z 按键事件，是否生效取决于目标 App 自身是否实现撤销。
- 全键盘拼音始终可离线运行。轻量引擎提供整串词条、自动分段组合、部分选词和分页；Rime 智能拼音仍是默认关闭的实验引擎，初始化或查询失败会回退轻量引擎。当前没有云端拼音联想；本地学习只调整已有候选顺序，不读取宿主全文。
- CLI 模式无法读取终端前台进程、当前目录、环境变量、命令输出或退出码。Agent 和 Shell 配置由用户选择或根据 InkTalk 草稿首 token 推断；命令是否被当前 CLI 版本支持，应以设备上的 `--help` 或 `/` 菜单为准。
- CLI 草稿、原始转写和命令默认不写入每日输入历史或自动热词候选。Termux 等终端无法向输入法可靠暴露当前是否处于密码提示，因此密码输入前需要主动开启保密直输。

## 目录结构

```
app/src/main/java/com/inktalk/ime/
├── InkTalkIME.kt          # InputMethodService：面板 UI、上屏逻辑、AI 触发
├── asr/
│   ├── SaucProtocol.kt    # SAUC 二进制协议编解码（gzip / 大端 / 帧类型）
│   ├── VolcAsrClient.kt   # OkHttp WebSocket 客户端（鉴权握手、收发帧）
│   ├── AudioCapturer.kt   # AudioRecord 16k PCM，200ms 分片 + 音量回调
│   └── AsrSession.kt      # 会话状态机：增量/定稿结果合并、超时兜底
├── cli/                   # Agent 命令目录、动态热词、语音归一化、草稿与风险规则
├── ai/
│   ├── AiProcessor.kt                 # OpenAI 兼容 chat/completions 调用
│   ├── InstructionDocument.kt         # 三种目标范围、全文上下文与 prompt 契约
│   └── InstructionContextResolver.kt  # ExtractedText 读取与敏感字段保护
├── settings/              # 设置页 + SharedPreferences 封装
├── keyboard/              # 全键盘、编辑器策略、轻量/Rime 拼音与本地学习
└── ui/                    # 音量波形、全键盘和自适应面板视图
```

原生 Rime 桥接位于 `app/src/main/cpp/`；Rime 配置与由固定 AOSP 数据生成的词典位于 `app/src/main/assets/rime/`。构建只启用 permissive-only 的 librime 核心，不包含 Lua、Predict、Octagram 或外部插件。

## 相关链接

| 资源 | 链接 |
|------|------|
| 官网 | https://inktalk.liveby.app |
| 配置指南 | https://inktalk.liveby.app/config-guide.html |
| APK 下载 | [inktalk v0.5.9](https://pub-f7277fb77b4246769bf8ad8e93fb834d.r2.dev/InkTalk-0.5.9-release.apk) |
| 产品发布说明 | [InkTalk 0.5.9 产品发布说明](output/InkTalk-0.5.9-工具栏与命令模式布局修复.md) |
| 全键盘拼音升级 | [2026-09-04 实现与验证说明](output/2026-09-04-full-keyboard-pinyin-upgrade.md) |
| API 配置指南 | [API 配置与获取指南](output/InkTalk-API-配置与获取指南.md) |

## 开源协议

项目代码基于 [MIT License](LICENSE) 开源。全键盘词典来自 Android Open Source Project PinyinIME；实验引擎使用 BSD-3-Clause 的 librime，并从源码静态链接其 permissive 依赖。完整版本与归属信息见 [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)，APK 内可从「设置 → 拼音引擎开源许可」离线查看完整条款。

---

<details>
<summary><strong>Keywords / 关键词（SEO）</strong></summary>

Android voice input, speech-to-text IME, voice keyboard, 语音输入法, 语音转文字, Android 输入法, 实时语音识别, AI writing assistant, voice typing, 豆包语音识别, Volcengine ASR, OpenAI compatible, 中英混合识别, speech recognition, voice commands, 手写输入法, handwriting input, AI summarization, voice-to-text Android app

</details>
