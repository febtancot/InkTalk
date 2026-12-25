---
title: InkTalk CLI 输入模式产品与技术设计
created: 2026-09-04
source_type: user-request-current-code-and-official-documentation
content_type: product-spec
status: implemented-awaiting-runtime-validation
tags:
  - source/user-request
  - source/current-code
  - source/official-documentation
  - content/product-spec
  - domain/android-ime
  - domain/cli-input
  - domain/voice-asr
  - workflow/command-compose
  - workflow/guarded-execution
  - component/full-keyboard
  - component/input-connection
  - component/cli-hotword-pack
  - component/agent-cli-catalog
  - artifact/product-spec
  - status/implemented-awaiting-runtime-validation
related_raw_inputs:
  - ../raw/2026-09-04-cli-input-mode-request.md
  - ../raw/2026-09-04-cli-voice-agent-hotword-expansion.md
related_references:
  - ./2026-09-04-agent-cli-voice-hotword-catalog.md
---

# InkTalk CLI 输入模式产品与技术设计

## 结论

InkTalk 的 CLI 模式不应只是「增加几个符号键的英文键盘」，而应同时改造键盘、语音和命令理解。完整模式由四个相互分离的能力组成：

1. **命令编写器**：命令先进入 InkTalk 自己的暂存区。用户可以移动光标、补全、修改、语音输入和检查语法，不会边写边把残缺命令送进终端。
2. **终端控制键盘**：提供 `Esc`、`Tab`、`Ctrl`、`Alt` 和方向键等 CLI 与 TUI 常用按键，并支持直接交互。
3. **CLI 语音配置**：CLI 模式启用独立 ASR 参数、口述符号语法和动态 Agent 热词包。首批覆盖 Codex CLI、Claude Code、GitHub Copilot CLI、Cursor CLI 与 Grok Build。
4. **受控执行流程**：默认先「送入终端」，再由用户点击「执行」发送 Enter。AI、语音、候选和粘贴都不能自动执行命令。

CLI 是影响键盘与语音的一级场景模式。主语音页顶部常驻 `CLI` 一键入口；开启后，Agent、语音意图、热词、命令草稿和键盘一起切换。现有右上角 terminal 图标继续表示「编辑快捷键」，不改变既有语义；现有语音、指令、手写和辅助键盘胶囊也不增加第四个按钮。

CLI 模式首版以 Android 终端、远程 Shell 客户端和 Agent CLI 会话为目标，优先支持 POSIX Shell（`sh`、`bash`、`zsh`）。输入法负责识别、规范化、编辑和发送按键，命令仍由当前终端或 Agent CLI 执行。InkTalk 看不到终端输出、当前目录、前台进程、环境变量或退出码，因此只能报告「已请求送入」或「已发送 Enter」，不能报告「执行成功」。

Agent 热词、口述别名和当前官方命令子集单独维护在 [Agent CLI 语音热词与命令目录](./2026-09-04-agent-cli-voice-hotword-catalog.md)。

## 当前实现状态

2026-09-04 已实现 P0 主链：

- 主语音页顶部常驻 `CLI` 一键入口。
- 自动、Codex、Claude、Copilot、Cursor、Grok 六种配置选择。
- 命令语音与 Agent 提示语音切换。
- 通用热词、CLI 内置 Agent 词包和用户 CLI 热词分层。
- 按当前 Agent、草稿前缀和 80-token 预算动态选择 ASR 热词。
- CLI 命令语音关闭 PUNC 与 DDC，并使用独立 ITN 开关。
- 口述符号、Agent 名称与受限误识别别名归一化。
- 本地命令草稿、CLI 键盘、交互直发与保密直输。
- 风险分类、额外确认及「送入终端 → 发送 Enter」两阶段流程。
- 独立 CLI 热词管理页，并纳入配置导入导出。

自动验证为 128 项 JVM 单元测试通过、Android Lint 0 error、Debug APK 构建通过。当前环境没有连接设备或 AVD，因此以下项目仍未验收：真实火山引擎 CLI 热词效果、Termux/SSH/Agent CLI 的 `InputConnection` 与特殊键兼容性、窄屏和折叠屏视觉、TalkBack、密码提示切换以及命令实际执行结果。

## 1. 产品定位

### 1.1 目标用户

- 在 Android 手机、平板或折叠屏上使用 Termux、SSH 客户端和远程终端的开发者。
- 需要频繁输入路径、选项、管道、重定向和控制组合键的用户。
- 希望通过语音生成命令草稿，但仍要在执行前检查准确性的用户。
- 在 `vim`、`nano`、`tmux`、交互式解释器或其他 TUI 中需要直接按键控制的用户。

### 1.2 核心任务

- 快速编写一条完整、可检查的命令。
- 高效输入 CLI 高频符号和选项。
- 使用补全、片段或语音减少长命令的输入成本。
- 通过语音准确输入 Agent 名称、启动命令、参数和 Slash Commands。
- 在 Agent CLI 会话内快速口述普通提示词，同时保留 CLI 专有名词。
- 把命令送入当前终端，并通过明确动作执行。
- 在交互式程序中发送控制键、方向键和组合键。

### 1.3 非目标

- InkTalk 不内置 Shell，也不使用 `Runtime.exec()` 在输入法进程中执行命令。
- 首版不读取终端标准输出、文件系统、`PATH`、别名、历史记录或当前工作目录。
- 首版不承诺理解完整 Shell 语法，不执行变量展开、命令替换、别名展开或脚本求值。
- 首版不支持 PowerShell、Windows CMD 和多行 Shell 脚本的完整语义分析。
- InkTalk 不自动判断终端当前运行的是哪一个 Agent。Agent 配置由用户选择，或从 InkTalk 草稿中的规范可执行文件推断。
- 热词目录不能保证某条命令在用户安装的 CLI 版本、账户或当前会话上下文中可用。
- 风险扫描不等同于安全证明。扫描结果只能是「未发现已知风险」「需要复核」「高风险」或「无法判断」，不能显示「安全」。

## 2. 与 InkTalk 现有能力的关系

当前 InkTalk 已具备以下可复用基础：

| 现有能力 | CLI 模式的复用方式 | 需要保持的边界 |
| --- | --- | --- |
| `FullKeyboardLayout` / `FullKeyboardView` | 复用按键模型、候选条、触觉反馈和展开高度 | 不把 CLI 逻辑塞进中文拼音组合逻辑 |
| `InputConnection` 写入 | 发送普通文本、Enter 和特殊按键 | 接受请求不代表终端已执行成功 |
| 全键盘宽屏位置策略 | CLI 作为辅助键盘参与左右分配 | 关闭后恢复用户原布局 |
| `AsrSession` | 根据 CLI 语音上下文加载动态热词与请求参数，结果写入本地命令草稿 | 不能直接写入终端，更不能自动执行 |
| `HotwordCatalog.forRequest()` | 复用保守 token 预算和去重方法 | CLI 热词必须独立分层，不能直接追加到 301 个通用默认词之后 |
| 指令模式的 operation ID 和迟到回调保护 | 防止旧的 AI 命令建议污染新草稿 | CLI 使用独立状态，不复用文档替换范围模型 |
| 本地输入历史 | CLI 默认绕过自动历史记录 | 不能把命令、令牌和主机名自动纳入每日记录或热词候选 |

建议新增独立组件，不继续扩张 `FullKeyboardLanguage` 的职责：

- `CliKeyboardView`
- `CliKeyboardLayout`
- `CommandBuffer`
- `PosixShellTokenizer`
- `CliSuggestionEngine`
- `AgentCliCommandCatalog`
- `CliHotwordPackResolver`
- `CliTranscriptNormalizer`
- `CommandRiskClassifier`
- `TerminalInputAdapter`
- `CliCommandPromptBuilder`
- `CliEditorPolicy`
- `CliSessionController`

`InkTalkIME` 只协调生命周期、状态和视图，不直接实现 Shell 解析或风险规则。

ASR 配置必须通过显式参数传递，避免 `AsrSession` 在录音开始后读取已经变化的全局 UI 状态：

```kotlin
fun AsrSession.start(
    mode: SpeechInputMode,
    domainProfile: AsrDomainProfile,
)

fun AsrRequestPayload.build(
    context: Context,
    inputMode: SpeechInputMode,
    englishRecognitionStrategy: EnglishRecognitionStrategy,
    usesLanguageSpecificEndpoint: Boolean,
    domainProfile: AsrDomainProfile,
): String
```

一次语音会话冻结 Agent、语音意图、热词子集和 PUNC/DDC/ITN 参数。录音期间切换 Agent 时，应先结束或取消当前会话，再使用新配置启动下一次录音。

## 3. 入口与模式层级

### 3.1 推荐入口

主语音页顶部功能栏将 `CLI` 放在第一个可见位置：

```text
[CLI] [总结] [翻译] [整理]              [快捷键] [删除] [回车] …
```

- 用户从通用语音进入 CLI 只需点击一次。
- `CLI` 使用选中背景、语义化 `selected` 状态和 TalkBack 文案，不能只靠颜色区分。
- 开启后，顶部功能栏切换为 `[CLI] [自动/Codex/…] [命令/提示]`。
- CLI 场景在切换输入目标时退出；最近选择的 Agent 与语音意图保存为下次默认值，但命令草稿不会保存。
- CLI 场景中的键盘按钮直接打开 CLI 键盘，不再经过数字键盘或全键盘页面。

进入 CLI 后，顶部增加 Agent 配置按钮：

```text
[自动 ▾]  可选：自动 / Codex / Claude / Copilot / Cursor / Grok
```

- `自动` 用于普通 POSIX 命令，并可根据 InkTalk 草稿首 token 推断 Agent。
- 选择 Agent 后，键盘候选、ASR 热词、口述归一化和风险规则一起切换。
- `Auto` 只能根据 InkTalk 草稿首 token 推断，例如 `codex` 或 `claude`；不能根据终端画面或前台进程推断。
- Agent 配置保存为下一次进入 CLI 的默认值，但不声称与终端当前前台进程一致。

不推荐以下入口：

- 不把现有右上角 terminal 图标改成 CLI。该图标已表示编辑快捷键。
- 不在语音用途胶囊中增加第四个图标。当前窄屏宽度不足，也会把键盘类型和语音用途混为一层。
- 不把 CLI 仅放在全键盘、长按菜单或设置页中。核心语音场景需要一键可见入口。

### 3.2 两个常驻子模式与保密直输

CLI 提供两个常驻子模式和一个临时保密状态：

| 模式 | 默认行为 | 适用场景 |
| --- | --- | --- |
| **命令** | 字符写入 InkTalk 暂存区；特殊键优先编辑本地草稿 | 编写、补全、检查和发送一条命令 |
| **交互** | 字符和特殊键直接发送给当前终端 | `vim`、`tmux`、REPL、正在运行的进程和 TUI |
| **保密直输** | 字符直接发送；InkTalk 不预览、不暂存、不补全 | 密码、令牌和其他不应显示在输入法中的内容 |

进入 CLI 时默认使用「命令」。切换到「交互」前显示一次简短说明：「交互模式下，按键会直接发送到终端。」切换状态必须持续可见，不能在第一次提示后完全隐藏。Agent 配置与这两个子模式正交：例如 Codex 可以处于「命令」草稿模式，也可以处于「交互」直发模式。

「保密直输」不占用第三个常驻标签。顶部使用持续可见的盾牌按钮进入，面板随即隐藏草稿、候选和麦克风，并显示「保密直输 · 内容不会在 InkTalk 中显示」。离开当前输入目标后自动退出该状态。

## 4. 核心交互流程

### 4.1 编写并执行命令

```text
进入 CLI
  → 命令模式
  → 选择 Shell 或 Agent 配置
  → 解析当前 ASR 热词包与语音参数
  → 字符、候选、片段或语音进入本地草稿
  → 将明确的口述符号和 Agent 别名规范化
  → 本地分词和风险检查
  → 用户点击「送入终端」
  → InkTalk 请求终端写入命令，但不发送 Enter
  → 用户在终端行中核对
  → 用户点击「执行」
  → InkTalk 发送 Enter
```

「送入终端」与「执行」必须分开，原因如下：

- Android `InputConnection` 可以接收文本或按键，但 InkTalk 无法读取终端渲染结果来证明整条命令已正确出现。
- 某些终端偏好 `commitText()`，另一些终端对 raw key events 的处理更完整。
- 若命令传输失败、只传输一部分或连接在发送期间失效，自动补发 Enter 会把不完整内容当成命令执行。

### 4.2 发送结果状态

发送状态使用以下语义：

| 状态 | 含义 | 后续动作 |
| --- | --- | --- |
| `DRAFT` | 命令仅存在 InkTalk 内部 | 可以继续编辑 |
| `SEND_REQUEST_ACCEPTED` | `InputConnection` 接受了写入请求 | 提示用户核对终端行；不等同于已完整显示 |
| `SEND_REJECTED` | 当前连接明确拒绝请求 | 保留草稿，不发送 Enter |
| `SEND_OUTCOME_UNKNOWN` | 发送过程中连接变化、异常或结果无法确认 | 保留草稿，禁止自动重试和自动发送 Enter |
| `ENTER_SENT` | InkTalk 已发送 Enter | 只显示「已发送执行键」；不显示「执行成功」 |

发送结果不确定时，不能自动换另一种传输方式重试。原方式可能已经产生部分副作用，自动回退会造成重复命令或重复字符。

### 4.3 交互模式

交互模式不使用暂存和风险扫描。所有按键直接送往终端：

- `Esc`、`Tab` 和方向键发送对应 `KeyEvent`。
- `Ctrl`、`Alt` 为一次性修饰键；点击后高亮，下一键发送后自动释放。
- 双击修饰键可锁定，但必须显示持续高亮和「已锁定」状态；再次点击或切换输入目标时释放。
- `Ctrl+C`、`Ctrl+D`、`Ctrl+Z` 等组合键只在用户明确完成组合键操作后发送。
- P0 使用单次按键；长按方向键和退格重复后置到 P1。`Esc` 不提供重复，避免连续退出多层界面。

切换输入字段、切换 App、关闭键盘或销毁服务时，必须释放所有修饰键，防止锁定状态进入新目标。

## 5. UI 设计

### 5.1 命令模式

```text
┌─────────────────────────────────────────────┐
│ [POSIX] [Codex ▾] [命令 ●│交互]  [盾牌] [收起]│
├─────────────────────────────────────────────┤
│ $ git sta▌                                  │
│ 未发现已知风险 · 未连接终端上下文            │
├─────────────────────────────────────────────┤
│ [exec] [resume] [review] [/model] [--last]  │
├─────────────────────────────────────────────┤
│  q   w   e   r   t   y   u   i   o   p      │
│   a   s   d   f   g   h   j   k   l         │
│ Esc  z   x   c   v   b   n   m   ⌫          │
│ [123] [Tab] [ / ] [   space   ] [ . ]       │
├─────────────────────────────────────────────┤
│ [清空]   [🎙 命令│提示]      [送入终端]       │
└─────────────────────────────────────────────┘
```

设计要求：

- 命令草稿使用等宽字体，至少显示两行，可横向或纵向滚动。
- 光标、选区和不可见空格必须可辨认；默认不把空格渲染成特殊字符，开启「显示空白」后再显示。
- 候选条按当前 token 提供命令、子命令、选项和操作符候选。
- Agent 按钮持续显示当前热词包。不能仅在设置页保存后隐藏当前 Agent。
- 麦克风旁提供「命令 / 提示」语音意图切换；两者都只写入草稿。
- 语音归一化发生后显示可撤销的修订摘要，例如「gork → grok」「斜杠 model → /model」。
- 风险状态显示文字和图标，不只使用绿、橙、红三种颜色。
- 底部主按钮是「送入终端」，不是「运行」。
- CLI 模式隐藏不相关的「总结 / 翻译 / 整理」，把顶部空间让给 Shell 类型、子模式和草稿操作。

### 5.2 等待执行

命令送入后，InkTalk 不再继续修改同一草稿，底部切换为核对状态：

```text
┌─────────────────────────────────────────────┐
│ 已请求送入终端，请核对终端中的命令            │
│                                             │
│            [返回编辑]      [执行 Enter]      │
└─────────────────────────────────────────────┘
```

- 「返回编辑」只恢复 InkTalk 草稿，不尝试删除终端中已经出现的文本。
- InkTalk 无法证明终端行仍与草稿一致，因此「执行 Enter」必须被视为用户对终端当前可见内容的确认。
- 执行后保留一份仅驻留内存的最近草稿，支持「再次编辑」，但不自动持久化。

### 5.3 交互模式

```text
┌─────────────────────────────────────────────┐
│ [POSIX]   [命令│交互 ●]    按键将直接发送     │
├─────────────────────────────────────────────┤
│ [Esc] [Tab] [Ctrl] [Alt] [直发] [←][↓][↑][→]│
│  q   w   e   r   t   y   u   i   o   p      │
│   a   s   d   f   g   h   j   k   l         │
│    z   x   c   v   b   n   m   ⌫            │
│ [Ctrl+C] [←] [↓] [↑] [→] [Ctrl+D] [Enter]  │
└─────────────────────────────────────────────┘
```

- 页面持续显示「按键将直接发送」。
- `Enter` 的无障碍文案使用「向终端发送 Enter」，不能使用普通文本框中的「换行」。
- `Ctrl+C` 的文案说明「通常用于中断当前进程」，不将其描述为复制。
- `Ctrl+D` 的文案说明「通常发送 EOF；在部分 Shell 中可能退出会话」。

### 5.4 高风险提示

```text
检测到需要重点复核的命令

rm -rf ./build

原因：包含递归删除。变量、别名和命令替换尚未求值。

[返回编辑]                     [按住送入]
```

提示必须包含：

- 原始命令，不做省略或自动改写。
- 触发的本地规则。
- 扫描边界，例如「未求值变量和别名」。
- 可逆的返回操作。
- 高风险命令不提供「送入并执行」。

## 6. 键盘与编辑能力

### 6.1 高频键

字母页保留 QWERTY，并把以下字符放在一跳可达位置：

```text
-  _  /  .  ~  :  =  |  &  >  <  $  *  ?  '  "  `  \
```

推荐交互：

- P0 将 `-`、`_`、`/`、`\`、`.`、`|`、`&` 和 `>` 放在字母页或符号页直接输入。
- P1 可增加 `- → _`、`/ → \`、`| → ||`、`& → &&`、`> → >>` 等上滑快捷操作。
- P1 可为 `.` 增加 `..` 与 `../` 候选。
- 引号和括号默认成对插入，光标停在中间；已有右侧闭合符时，点击闭合符只移动光标。
- 删除键短按删除一个 code point；按 token 删除与键盘内长按连续删除后置到 P1。顶部既有删除键仍保留原连续删除行为。

手势必须同时提供无手势替代入口，保证 TalkBack 和运动控制受限用户可完成相同操作。

### 6.2 本地命令编辑

当前 P0 `CommandBuffer` 支持：

- 在本地光标处插入和删除。
- 按 Unicode code point 移动，避免拆开代理对。
- 使用候选补全当前命令或 token。
- 清空草稿前二次点击确认。
- 语音发生规范化时，整体撤销本次语音输入。
- 单行命令。输入换行时不直接接受，而是提示首版暂不支持多行脚本。

P1 再增加选区、按 token 移动、通用撤销/重做、成对符号插入，以及跳过已有闭合符。

P0 建议将草稿上限设为 4,096 个 Unicode code point。达到上限后停止追加并保留现有草稿；该数值属于实现参数，可在开发前根据真机内存、布局和目标命令长度调整。

### 6.3 补全

首版补全只使用本地、确定性来源：

1. 内置常用命令目录。
2. 当前 Agent 的官方命令目录，包括启动命令、参数和 Slash Commands。
3. 常用子命令和选项，例如 `git status`、`codex resume`、`/model` 和 `--help`。
4. 用户明确保存的片段和自定义 CLI 热词。
5. 当前草稿中已经出现的 token。

补全不假装知道以下信息：

- 当前目录中的文件。
- 当前主机安装了哪些命令。
- 环境变量、别名、函数和 Shell 历史。
- SSH 远端主机的目录和状态。
- 当前终端正在运行 Codex、Claude Code、Copilot、Cursor 还是 Grok。
- 插件、技能或 MCP 在当前 Agent 会话中动态增加了哪些 Slash Commands。

未接入终端上下文时，候选条持续显示「本地候选」或在状态区显示「未连接终端上下文」。Agent 命令可能受版本、平台、账户和会话状态影响；候选只表示「本地目录中存在」，不能表示「当前会话可用」。

## 7. CLI 语音、热词与 AI 命令生成

### 7.1 语音目标与意图

CLI 语音必须同时知道「要输入到哪里」和「用户在说什么类型的内容」：

```kotlin
enum class CliVoiceTarget {
    SHELL,
    CODEX,
    CLAUDE_CODE,
    GITHUB_COPILOT,
    CURSOR,
    GROK_BUILD,
}

enum class CliVoiceIntent {
    COMMAND,
    AGENT_PROMPT,
}
```

| 语音意图 | 处理方式 | 示例 |
| --- | --- | --- |
| **命令** | 启用 CLI 热词、口述符号语法和规范命令匹配 | 「Codex resume 双横线 last」→ `codex resume --last` |
| **提示** | 保留自然语言，只提升 Agent、模型、MCP、文件和编程术语 | 「检查登录模块的并发问题」→ 原文提示草稿 |

两个意图都只写入 `CommandBuffer`。语音结束、Agent 切换、别名修订和符号转换都不能自动触发 `commitText()`、Enter 或宿主执行。

### 7.2 Agent 配置决定整条语音链

选择 Codex、Claude、Copilot、Cursor 或 Grok 后，同时切换：

- ASR 热词包。
- 可执行文件、子命令、参数和 Slash Command 候选。
- 品牌与常见误识别别名。
- 口述符号转换的允许位置。
- 权限放宽、直接 Shell 和删除类命令的风险标签。

首批规范身份为：

| 配置 | 规范可执行文件 | 关键说明 |
| --- | --- | --- |
| Codex CLI | `codex` | 覆盖 `exec`、`resume`、`review`、`plugin`、`mcp` 和会话内 Slash Commands |
| Claude Code | `claude` | 产品名是 Claude Code，但命令头不包含 `code` |
| GitHub Copilot CLI | `copilot` | 覆盖 Shell 入口、会话 Slash Commands 和 Agent 模式词汇 |
| Cursor CLI | `agent` | 当前官方入口是 `agent`；旧版 `cursor-agent` 只作兼容别名 |
| Grok Build | `grok` | 用户原文中的 `gork` 只作识别纠错别名，规范输出始终是 `grok` |

完整初始目录见 [Agent CLI 语音热词与命令目录](./2026-09-04-agent-cli-voice-hotword-catalog.md)。

### 7.3 CLI 热词与通用热词分层

当前 `HotwordCatalog` 把用户热词和通用内置词合并，再由 `forRequest()` 在保守的 80-token 估算预算内依次选择。不能把五套 Agent 命令直接追加到现有默认词表末尾。这样会产生两个问题：

- 前面的通用词会消耗预算，真正需要的 Agent 命令可能无法进入请求。
- 普通语音会话会被大量 `exec`、`resume`、`sandbox` 等 CLI 词干扰。

建议增加独立上下文：

```kotlin
sealed interface AsrDomainProfile {
    data object General : AsrDomainProfile
    data class Cli(
        val target: CliVoiceTarget,
        val intent: CliVoiceIntent,
        val draftPrefix: String,
    ) : AsrDomainProfile
}
```

CLI 热词解析顺序：

1. 当前 Agent 的规范名称和可执行文件。
2. 用户固定的 CLI 专用热词。
3. 当前草稿前缀对应的下一层命令，例如 `codex plugin` 后优先 `marketplace`。
4. 当前 Agent 的高频命令和 Slash Command 词干。
5. `MCP`、`sandbox`、`worktree`、`resume`、`review` 等公共 CLI 词。
6. 预算仍有剩余时再加入其他 Agent 名称与通用用户热词。

完整命令目录可以包含数百项，但一次 ASR 请求只能携带动态筛选后的相关子集。热词覆盖能力与单次请求热词数量必须分开衡量。

### 7.4 CLI 专用 ASR 请求参数

当前 `AsrRequestPayload` 直接读取通用的 `enable_punc`、`enable_itn` 和 `enable_ddc` 设置。CLI 命令语音需要运行时配置覆盖：

| 参数 | 命令意图建议值 | Agent 提示意图 | 原因 |
| --- | --- | --- | --- |
| `enable_punc` | `false` | 跟随用户通用设置 | 自动标点可能向命令插入逗号或句号 |
| `enable_ddc` | `false` | 跟随用户通用设置 | 语义顺滑可能改写命令 token 或重复字符 |
| `enable_itn` | 初始建议 `true`，必须实测 | 跟随用户通用设置 | 数字规整有利于参数和版本号，但仍可能改变用户预期 |
| `hotwords` | 动态 CLI 子集 | 当前 Agent 品牌与技术术语子集 | 两种语音意图需要不同预算 |

这些值是待实现和供应商实测的产品建议，不是当前 ASR 已验证行为。若真实识别显示 ITN 会破坏版本号、短参数或路径，应将 CLI 命令意图默认值改为 `false`。

### 7.5 命令听写流水线

```text
选择 Agent 与「命令」意图
  → 解析动态热词和 ASR 参数
  → ASR 返回原始中间文本
  → 中间文本仅在 InkTalk 内预览
  → ASR 返回定稿文本
  → CliTranscriptNormalizer 识别显式口述符号
  → AgentCliCommandCatalog 匹配规范命令
  → 显示可撤销修订摘要
  → 写入 CommandBuffer
  → Shell 分词与风险检查
  → 等待用户送入
```

中间文本不做不可逆规范化，避免增量 ASR 反复变化时造成光标跳动。定稿后才执行别名与符号转换，并同时保留原始 ASR 文本和转换步骤，直到本次草稿被清空。

### 7.6 口述符号语法

P0 支持明确、不依赖猜测的口述：

| 口述 | 输出 | 限制 |
| --- | --- | --- |
| 「斜杠 model」 | `/model` | 仅 Agent 会话命令起始位置 |
| 「双横线 model」 | `--model` | 不在自由提示或引号内 |
| 「短横线 p」 | `-p` | 参数字母明确 |
| 「艾特 src」 | `@src` | 只转换明确的「艾特」，不转换普通英文 `at` |
| 「管道」 | `|` | 前后已有命令 token |
| 「双与」 | `&&` | 命令意图 |
| 「重定向」 | `>` | 命令意图 |
| 「追加重定向」 | `>>` | 命令意图 |
| 「单引号包住测试」 | `'测试'` | 开始和结束边界明确 |
| 「双引号包住 review changes」 | `"review changes"` | 开始和结束边界明确 |

普通话语中的「和」「在」「斜杠」「管道」不自动替换。无法确定边界时，InkTalk 提供两个候选，不静默选择。

### 7.7 Agent 命令示例

```text
Codex：
「Codex resume 双横线 last」
→ codex resume --last

Codex 会话：
「斜杠 permissions」
→ /permissions

Claude Code：
「Claude 短横线 p 双引号 review current changes 双引号」
→ claude -p "review current changes"

GitHub Copilot CLI：
「Copilot init」
→ copilot init

Cursor CLI：
「Cursor agent resume」
→ agent resume

Grok Build：
「Gork inspect」
→ grok inspect

Grok 会话：
「斜杠 plan」
→ /plan
```

每个示例的输出仍是本地草稿。即使输出与本地目录完全匹配，也必须经过用户检查和既定发送流程。

### 7.8 别名修订边界

`code x → codex`、`cusor → Cursor`、`gork → grok` 等别名只在以下条件同时成立时应用：

- CLI 的「命令」语音意图已开启。
- 已选择对应 Agent，或草稿头已经出现对应规范命令。
- 词位于可执行文件、子命令或 Slash Command 位置。
- 词不在引号、路径、环境变量值或自由提示内容中。

所有修订在 UI 中可见并可单独撤销。低确定性的品牌匹配只生成候选，不直接替换。

### 7.9 自然语言生成命令

带星标的语音入口仍可以执行「描述需求，生成命令草稿」。例如：

```text
用户：使用 Codex 非交互检查当前改动

建议草稿：
codex review

依据：
- 目标 Agent：Codex CLI
- 本地官方命令目录包含 codex review
```

模型请求只包含：

- 用户的自然语言描述。
- 用户选择的 Shell 和 Agent 类型。
- 用户主动填写的运行环境说明。
- 当前 InkTalk 草稿（仅在用户明确选择「基于当前草稿修改」时）。

模型请求默认不包含终端输出、Shell 历史、剪贴板、主机名、当前目录或其他 App 内容。模型返回值必须先解析为结构化 `CommandProposal`：

```kotlin
data class CommandProposal(
    val dialect: ShellDialect,
    val agent: AgentCliId?,
    val command: String,
    val explanation: String,
    val assumptions: List<String>,
)
```

模型返回的命令先与本地 Agent 目录交叉检查。目录不存在不等于命令错误，但必须标记「本地目录未确认」。风险级别仍由本地 `CommandRiskClassifier` 重新计算，不能信任模型自报的「安全」或「低风险」。

## 8. Shell 分词与风险检查

### 8.1 分词边界

P0 的 `PosixShellTokenizer` 只做词法识别，不执行命令：

- 普通 token、空白和操作符。
- 单引号、双引号和反斜杠转义状态。
- `|`、`||`、`&`、`&&`、`;`、`>`、`>>`、`<`、`2>` 等常见操作符。
- `$VAR`、`${VAR}`、`$(...)` 和反引号命令替换的存在性标记。
- 未闭合引号、括号或命令替换。

遇到 here-document、复杂算术展开、嵌套解析失败或不支持的 Shell 方言时，分类为 `UNKNOWN`。不能通过删除未知片段或猜测展开结果继续给出确定结论。

### 8.2 风险状态

```kotlin
enum class CommandRiskLevel {
    NO_KNOWN_HAZARD,
    REVIEW_REQUIRED,
    HIGH_RISK,
    UNKNOWN,
}
```

| 状态 | UI 文案 | 操作策略 |
| --- | --- | --- |
| `NO_KNOWN_HAZARD` | 未发现已知风险 | 仍执行「送入后再执行」两步流程 |
| `REVIEW_REQUIRED` | 需要复核 | 展示命中规则和原命令，确认后允许送入 |
| `HIGH_RISK` | 高风险 | 只允许按住确认后送入，不提供一键送入并执行 |
| `UNKNOWN` | 无法完整判断 | 按需要复核处理，并说明未知原因 |

首批规则建议覆盖：

- 递归或广域删除，例如 `rm -r`、`rm -rf`、通配符删除。
- 块设备和文件系统操作，例如 `dd`、`mkfs`、直接写入 `/dev/*`。
- 递归权限或属主变更，例如 `chmod -R`、`chown -R`。
- 强制覆盖或不可逆版本控制操作，例如 `git reset --hard`、`git clean -fd`。
- 下载后直接送入解释器，例如 `curl ... | sh`、`wget ... | bash`。
- `eval`、`sh -c`、`bash -c`、命令替换和无法展开的变量。
- `sudo` 或其他权限提升入口。
- 可能上传本地数据的网络命令和参数。
- Agent CLI 的权限放宽参数，例如 `--force`、`--yolo`、`--always-approve`、`--dangerously-skip-permissions` 和 `--dangerously-bypass-approvals-and-sandbox`。
- Agent 会话内的直接 Shell 入口，例如 `! COMMAND`、`/terminal COMMAND` 和 `/shell COMMAND`；内层命令必须再次执行 Shell 风险扫描。
- 会删除会话、项目状态或本地数据的 Agent 命令，例如 `/delete` 或 purge 类命令。
- 会在终端输出凭据的命令，例如 `claude setup-token`。

规则命中只能证明存在已知模式；未命中不能证明命令安全。别名、函数、变量、远端 Shell、目录权限和工具实际版本都可能改变命令含义。

危险词仍应进入识别目录，避免 ASR 把它们听成无害命令；但识别能力不能自动提升为候选推荐或执行授权。

## 9. Android 输入边界与兼容策略

Android 官方输入法接口允许 IME 通过 `InputConnection` 提交文本、读取光标附近文本或发送 raw key events。`EditorInfo` 提供宿主包名、输入类型、初始选区和 IME 选项，但这些字段不包含终端工作目录、Shell 类型或命令结果。参见 [Create an input method](https://developer.android.com/develop/ui/views/touch-and-input/creating-input-method) 和 [EditorInfo](https://developer.android.com/reference/android/view/inputmethod/EditorInfo)。

Termux 自身的 extra keys 分别处理 `Esc`、`Tab`、方向键等 `KeyEvent` 和普通文本。由此可以推导，CLI 键盘需要同时具备文本通道和按键通道，而不能把所有内容都当成字符串提交；这不等于第三方 IME 的所有按键已经得到 Termux 兼容保证。参见 Termux 的 [ExtraKeysConstants](https://github.com/termux/termux-app/blob/master/termux-shared/src/main/java/com/termux/shared/termux/extrakeys/ExtraKeysConstants.java) 与 [ExtraKeysInfo](https://github.com/termux/termux-app/blob/master/termux-shared/src/main/java/com/termux/shared/termux/extrakeys/ExtraKeysInfo.java)。

### 9.1 终端适配器

```kotlin
interface TerminalInputAdapter {
    fun sendText(text: String): SendOutcome
    fun sendKey(key: TerminalKey, modifiers: Set<Modifier>): SendOutcome
}
```

适配策略：

- 普通文本优先使用一次 `commitText(command, 1)` 请求。
- `Esc`、`Tab`、方向键、Enter 和组合键使用成对的 key-down / key-up 事件。
- 可以使用 `beginBatchEdit()` / `endBatchEdit()` 包裹文本传输，但不能把批处理返回值当作终端已显示的证明。
- 每个宿主包名使用经过真机验证的能力档案；未知宿主使用保守默认值。
- 不通过自动发送测试字符来探测能力。探测会改变用户终端状态。
- 一次发送结果不确定后停止，不自动切换 `commitText` 与逐字符 `KeyEvent` 重试。

### 9.2 敏感输入

普通 App 的输入目标明确表示密码、可见密码、数字密码或 PIN 时，CLI 强制进入「保密直输」：

- 字符直接送往当前输入目标，不在 InkTalk 面板显示明文或圆点预览。
- 禁用语音、AI、剪贴板候选、命令持久化和自动补全学习。
- 不显示最近命令、用户片段、候选或风险扫描结果。
- 进入和离开输入字段时立即清空暂存草稿与修饰键。

终端 App 需要单独处理。Termux 当前实现可能根据设置把同一个 `TerminalView` 标为 `TYPE_NULL`，也可能标为 `TYPE_TEXT_VARIATION_VISIBLE_PASSWORD | TYPE_TEXT_FLAG_NO_SUGGESTIONS`。这用于终端输入兼容，不表示当前一定是密码提示。参见 Termux 的 [TerminalView](https://github.com/termux/termux-app/blob/master/terminal-view/src/main/java/com/termux/view/TerminalView.java)。

因此，已验证终端 App 使用 `TERMINAL_AMBIGUOUS` 策略：

- 允许用户进入命令模式，但 CLI 仍默认不持久化任何内容。
- 持续显示盾牌入口和「密码提示时请切换保密直输」。
- 输入法不能根据终端画面自动判断 `sudo`、SSH 或其他密码提示。
- 每次启动语音或 AI 都是独立的联网动作；不能因宿主包名是终端而在后台自动上传草稿。
- 未知 App 的密码 variation 按普通敏感字段处理，不使用终端例外。

这部分不能直接复用当前面向文档指令的 `InstructionContextResolver.isSensitiveInputType()`。建议新增 `CliEditorPolicy`，显式区分 `CONFIRMED_SENSITIVE`、`TERMINAL_AMBIGUOUS` 和 `REGULAR`。

## 10. 隐私与数据策略

CLI 命令可能包含访问令牌、数据库连接串、内部主机名、文件路径和业务数据。P0 采用以下默认值：

- CLI 草稿只保存在内存中。
- CLI 输入不写入现有 `input_entries`、`edit_events`、每日整理或热词候选。
- 不读取系统剪贴板生成候选。
- 不上传命令用于遥测、补全或风险检查。
- Agent 命令目录随 APK 提供；输入法启动时不实时抓取厂商网页更新命令。
- 语音和 AI 按当前服务配置联网，但在操作前持续显示联网标识。
- 语音或 AI 关闭时，CLI 键盘、暂存、控制键和本地规则仍可离线使用。

后续若增加命令历史，必须由用户单独开启，并满足：

- 与普通输入历史使用独立开关和独立数据表。
- 默认排除敏感输入字段。
- 支持按条保存，而不是自动保存全部命令。
- 明确显示保存内容，不依赖不能保证完整的令牌脱敏器。
- 不把 CLI 历史自动用于每日 AI 整理或热词学习。

CLI 专用热词分为内置 Agent 词包和用户自定义层。用户编辑自定义 CLI 热词时，不能删除或覆盖内置 Agent 词包；禁用某个 Agent 包必须是独立设置。配置导出可以包含启用状态和用户自定义 CLI 热词，但不包含最近草稿、命令历史或 ASR 原始音频。

## 11. 状态模型

```kotlin
enum class CliSubmode { COMPOSE, INTERACTIVE, SECURE_DIRECT }

sealed interface CliState {
    data object Off : CliState
    data class Editing(
        val buffer: CommandBufferSnapshot,
        val target: CliVoiceTarget,
        val voiceIntent: CliVoiceIntent,
        val risk: CommandRiskAssessment,
    ) : CliState
    data class Listening(
        val base: CommandBufferSnapshot,
        val asrProfile: AsrDomainProfile.Cli,
        val operationId: Long,
    ) : CliState
    data class NormalizingTranscript(
        val base: CommandBufferSnapshot,
        val rawTranscript: String,
        val asrProfile: AsrDomainProfile.Cli,
        val operationId: Long,
    ) : CliState
    data class Generating(
        val base: CommandBufferSnapshot,
        val operationId: Long,
    ) : CliState
    data class ReviewingProposal(
        val proposal: CommandProposal,
        val risk: CommandRiskAssessment,
        val operationId: Long,
    ) : CliState
    data class ConfirmingRisk(
        val buffer: CommandBufferSnapshot,
        val risk: CommandRiskAssessment,
    ) : CliState
    data class AwaitingTerminalReview(
        val buffer: CommandBufferSnapshot,
        val sendOutcome: SendOutcome,
    ) : CliState
    data class Failed(
        val buffer: CommandBufferSnapshot,
        val message: String,
        val outcomeMayBePartial: Boolean,
    ) : CliState
}
```

状态约束：

- operation ID 不匹配的 ASR 或 AI 回调必须丢弃。
- Agent 或语音意图变化后，旧热词配置对应的 ASR 结果必须失效，不能按新 Agent 规则重新解释。
- 输入目标变化后，所有未完成的语音、AI、发送确认和修饰键状态失效。
- `AwaitingTerminalReview` 只能由用户动作发送 Enter。
- `SEND_REJECTED` 和 `SEND_OUTCOME_UNKNOWN` 不能进入可执行状态。
- 进入交互模式前取消未完成 AI 请求；草稿可在内存中保留，但不得继续显示旧的可执行确认。
- 进入 `SECURE_DIRECT` 前清空草稿、候选、撤销栈和联网操作；该状态不在 InkTalk UI 中回显输入字符。

## 12. 设置项

P0 建议只增加必要设置：

| 设置 | 默认值 | 说明 |
| --- | --- | --- |
| 默认 Shell | POSIX | 首版唯一完整支持项；其他类型标记实验性 |
| 默认 Agent 配置 | 自动 | 可选 Codex、Claude、Copilot、Cursor、Grok；在 CLI 顶部选择 |
| CLI 默认语音意图 | 命令 | 用户可在 CLI 面板切换为「提示」 |
| 内置 Agent 热词包 | 全部开启 | 单次 ASR 只加载当前相关子集，不同时发送全部词 |
| 按键声音/触觉 | 跟随现有设置 | 不建立 CLI 独立反馈体系 |
| 语音符号词转换 | 开启 | 转换结果始终先进入草稿 |
| 记住当前 App 的 CLI 模式 | 关闭 | 开启后仅记住模式，不保存命令 |

「保存 CLI 历史」「允许直接执行」「连接终端上下文」不进入 P0 默认设置。

CLI 热词使用独立管理页，至少分为：

- 内置 Agent 包：只读查看、按 Agent 启用或禁用。
- 用户 CLI 热词：新增、删除、排序和固定优先级。
- 语音别名：P0 查看系统转换；用户自定义别名后置到 P1。
- 目录信息：官方来源、目录版本和最近核对日期后置到 P1 的目录更新页。

不把这些控件继续堆到主设置页，也不与普通语音、IELTS 或产品品牌热词混成一个可编辑文本框。

建议使用独立配置键：

```kotlin
const val KEY_CLI_ENABLED_AGENT_PACKS = "cli_enabled_agent_packs"
const val KEY_CLI_CUSTOM_HOTWORDS = "cli_custom_hotwords"
const val KEY_CLI_PRIORITY_HOTWORDS = "cli_priority_hotwords"
const val KEY_CLI_DEFAULT_AGENT = "cli_default_agent"
const val KEY_CLI_VOICE_INTENT = "cli_voice_intent"
```

内置 Agent 目录由代码或只读资源提供，不写进 `KEY_CLI_CUSTOM_HOTWORDS`。升级目录时仅迁移 schema 与启用状态，不能用新版内置列表覆盖用户 CLI 热词和固定顺序。

## 13. 分阶段实现

### P0：可安全使用的命令闭环

- 主语音页顶部增加常驻 `CLI` 一键场景入口。
- CLI 的「命令 / 交互」双子模式。
- 增加保密直输和终端输入类型歧义处理。
- 增加 Shell / Codex / Claude / Copilot / Cursor / Grok 配置选择。
- 本地 `CommandBuffer`、等宽预览、光标移动和清空；本次语音规范化可整体撤销。
- QWERTY、CLI 高频符号、`Esc`、`Tab`、`Ctrl`、`Alt` 和方向键。
- 独立 CLI 热词层、五套 Agent 词包和按上下文动态选择的 80-token 预算。
- 命令 / Agent 提示两种语音意图，以及 CLI 专用 PUNC、DDC、ITN 请求策略。
- 口述 `/`、`--`、短参数、引号、管道和重定向的确定性归一化。
- 本地 Agent 命令目录和常用命令候选；危险命令可识别但不主动推荐。
- POSIX 单行词法分析、括号/引号完整性提示和保守风险分类。
- 「送入终端 → 用户核对 → 执行 Enter」两步流程。
- 所有 CLI 语音只写入草稿，并显示可撤销的归一化修订。
- CLI 内容默认不进入普通输入历史，也不自动生成热词候选；只有用户明确保存的词进入 CLI 自定义热词层。
- 敏感字段关闭联网能力和持久化。

### P1：语义生成与目录增强

- 自然语言生成结构化命令草稿。
- 基于当前 token 的动态操作符候选。
- 用户自定义 CLI 热词、语音别名和命令片段管理。
- 签名且可回滚的 Agent 命令目录更新机制。
- 经过真机验证的 Termux、ConnectBot 和主要 SSH 客户端能力档案。
- 可选的按 App 记住 CLI 模式。

### P2：显式终端集成

- 与支持方共同定义受权限保护的 `TerminalContextProvider`。
- 由终端 App 明确提供 cwd、Shell 类型、可执行命令和受限历史候选。
- 使用签名权限或显式配对令牌，按会话授权和撤销。
- 终端拥有执行权；InkTalk 只提交草稿或按键，不获得通用命令执行权限。
- 增加多行脚本编辑，但默认只允许送入，不提供一键执行。

## 14. 验收标准

### 14.1 自动测试

1. 单引号、双引号、反斜杠、操作符和未闭合结构的分词结果稳定。
2. 不支持的语法返回 `UNKNOWN`，不被误判为「未发现已知风险」。
3. 风险规则覆盖代表性危险模式及其引号、空格和组合形式。
4. AI 或 ASR 的迟到回调不能修改新草稿或新输入目标。
5. `sendText()` 失败或结果未知后不发送 Enter，也不自动使用另一通道重试。
6. 「送入终端」和「执行 Enter」在调用轨迹中是两个独立用户动作。
7. 普通敏感字段强制保密直输，不回显字符，也不会调用 ASR、AI、剪贴板候选或历史写入。
8. CLI 命令不会进入普通输入历史、编辑纠错证据、每日整理和热词候选。
9. 切换字段、App、输入法或销毁服务会清空修饰键与待执行状态。
10. Unicode 光标移动和删除不会拆开代理对。
11. 通用语音会话不加载 Agent 命令词包；CLI 会话不会被 301 个通用默认词耗尽预算。
12. Codex、Claude、Copilot、Cursor 和 Grok 配置都能在 80-token 估算预算内保留规范名称、可执行文件和当前前缀所需词。
13. `code x`、`cusor` 和 `gork` 只在正确 Agent 与 token 位置中归一化；路径、引号和自由提示内不改写。
14. 「斜杠 model」「双横线 model」「短横线 p」分别生成 `/model`、`--model` 和 `-p`，且所有转换可撤销。
15. CLI 命令意图关闭 PUNC 和 DDC；Agent 提示意图继续遵循通用语音设置。
16. Agent 或语音意图在录音期间变化时，旧 ASR 回调不能按新热词包写入草稿。
17. `--force`、`--yolo`、always-approve、权限绕过和直接 Shell 命令不会进入普通推荐首屏。
18. 内置 Agent 包、用户 CLI 热词和通用热词保持三层分离；编辑用户层不会隐藏内置包。

### 14.2 真机兼容性

至少覆盖以下场景：

- Termux 中输入并执行 `printf 'inktalk-cli-test\n'`，人工确认输出。
- SSH 客户端中发送普通文本、Enter、`Ctrl+C`、`Ctrl+D`、Tab 和方向键。
- 分别口述并核对 `codex resume --last`、`claude -p "review current changes"`、`copilot init`、`agent resume` 和 `grok inspect`。
- 在五个 Agent 配置中分别口述 `/model`，确认热词和命令候选切换，但不把命令自动送入终端。
- 对 `Codex`、`Claude Code`、`GitHub Copilot`、`Cursor Agent`、`Grok Build`、`MCP`、`sandbox` 和 `worktree` 做真实供应商 ASR 识别验收。
- 验证 `gork → grok` 与 `cusor → Cursor` 的修订在界面可见、可撤销，且不会误改同名路径或引号内容。
- 对 CLI 命令意图的 PUNC、DDC、ITN 组合做真实识别对比，再决定 ITN 发布默认值。
- `vim`、`nano`、`tmux` 或其他 TUI 中切换交互模式并验证控制键。
- 发送结果未知时，InkTalk 保留草稿且不发送 Enter。
- 手机窄屏、横屏、折叠屏展开态和现有宽屏左右位置切换。
- TalkBack 读取输入层、子模式、修饰键状态、风险状态和执行动作。
- 连接硬件键盘后，CLI 软键盘状态与硬件修饰键不互相锁死。
- 普通密码字段自动进入保密直输；Termux 等终端中的密码提示通过盾牌入口手动切换，并验证不回显、不暂存、不联网。

自动测试、构建或单个终端中的成功输入不能替代这些宿主兼容、视觉、无障碍和真实执行验收。

## 15. 成功指标

首版记录不含命令正文的本地计数即可：

- CLI 模式进入次数。
- 各 Agent 配置被选择的次数。
- CLI 命令语音与 Agent 提示语音的使用比例。
- 规范 Agent 名称、子命令和 Slash Command 的词级识别通过率。
- 语音别名修订的接受、撤销和误触发比例。
- 动态热词请求中被预算舍弃的词数和所属优先级。
- 草稿完成后使用候选的比例。
- 「送入终端」被拒绝或结果未知的比例。
- 送入后返回编辑的比例。
- 风险状态分布，包含 `UNKNOWN`，不能强制归类。
- 命令模式与交互模式的使用比例。
- 每个经过验证的终端 App 的按键通过情况。

不收集命令文本、原始转写、路径、主机名、令牌、剪贴板或终端输出。词级识别验收使用离线固定测试语料或用户主动参与的测试页，不从真实终端输入中回传内容。指标只用于判断交互是否顺畅，不能证明命令执行正确。

## 16. 建议先确认的产品决策

以下默认答案已经写入本规格，进入实现前可按产品方向调整：

1. **执行是否始终两步**：建议是。P0 不提供「送入并执行」。
2. **CLI 是否默认记录历史**：建议否。只保留内存草稿。
3. **首版 Shell 范围**：建议 POSIX 单行命令；PowerShell、CMD 和多行脚本后置。
4. **入口位置**：主语音页顶部常驻 `CLI`，一键进入；不修改现有 terminal 快捷键图标。
5. **语音范围**：P0 包含 CLI 专用 ASR 参数、动态热词、五套 Agent 命令目录和口述归一化；自然语言生成命令放入 P1。
6. **Agent 选择方式**：建议显式选择为主，草稿首 token 推断为辅；不声称能识别终端前台进程。
7. **产品规范名称**：用户原文中的 `cusor` 按 Cursor 处理，`gork` 按 Grok Build 处理；最终可执行文件分别遵循当前官方的 `agent` 和 `grok`。
8. **热词目录范围**：完整目录本地保存，单次 ASR 仅发送动态子集；不为了「全覆盖」突破当前 80-token 保守预算。
9. **自动识别终端 App**：只用于提示，不自动切换；是否按 App 记住由用户显式开启。

## 17. 推荐实现顺序

1. 先固化 `AgentCliCommandCatalog` 数据模型、五套初始目录和官方来源元数据。
2. 实现 `CliHotwordPackResolver`，证明 CLI 与通用热词分层，并持续满足 80-token 保守预算。
3. 实现纯本地 `CommandBuffer`、CLI 键位、Agent 选择和「命令 / 交互」状态。
4. 用 fake `InputConnection` 验证文本、特殊键和 Enter 的发送顺序。
5. 接入 POSIX tokenizer、Agent 权限风险标签与 `UNKNOWN` 兜底。
6. 扩展 `AsrSession.start()` 和 `AsrRequestPayload.build()`，显式传入 CLI 语音配置，不读取隐式全局状态。
7. 实现 `CliTranscriptNormalizer`，覆盖口述符号、五个 Agent 的规范名称和受限纠错别名。
8. 在真实 ASR 中验证动态热词、PUNC、DDC 和 ITN，再确定发布默认值。
9. 在至少两个真实终端 App 和五个 Agent CLI 中校准文本、Slash Command、按键和执行确认。
10. 完成窄屏、宽屏、TalkBack 和敏感字段验收后，再增加 AI 自然语言命令生成。

这样可以先证明「热词选择、转写归一化、输入传输和执行边界」正确，再增加更高不确定性的模型生成能力。

## 18. 变更记录

- 2026-09-04：初版，定义命令编写器、终端控制键盘、保密直输和两步执行流程。
- 2026-09-04：根据用户补充，将 CLI 语音提升为核心能力；新增动态 CLI 热词、Codex CLI、Claude Code、GitHub Copilot CLI、Cursor CLI、Grok Build 命令目录，以及口述符号与别名归一化设计。
- 2026-09-04：完成 P0 源码实现与自动验证；真实终端、ASR、视觉和无障碍验收待连接设备后执行。
