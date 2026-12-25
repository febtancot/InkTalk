---
title: InkTalk Agent CLI 语音热词与命令目录
created: 2026-09-04
source_type: official-documentation-and-product-design
content_type: reference-catalog
status: implemented
tags:
  - source/official-documentation
  - source/product-design
  - content/reference-catalog
  - domain/voice-asr
  - domain/agent-cli
  - component/cli-hotword-pack
  - component/voice-normalizer
  - artifact/command-catalog
  - status/implemented
related_spec:
  - ./2026-09-04-cli-input-mode-product-spec.md
related_raw_inputs:
  - ../raw/2026-09-04-cli-voice-agent-hotword-expansion.md
---

# InkTalk Agent CLI 语音热词与命令目录

## 结论

InkTalk 需要为 Agent CLI 建立独立于通用热词的动态语音目录。目录首批覆盖：

| 产品 | 规范名称 | 当前官方可执行文件 | 输入纠错别名 |
| --- | --- | --- | --- |
| Codex CLI | Codex CLI | `codex` | `code x`、`code X` |
| Claude Code | Claude Code | `claude` | `cloud code`、`克劳德 code` |
| GitHub Copilot CLI | GitHub Copilot CLI | `copilot` | `github co-pilot` |
| Cursor CLI | Cursor CLI / Cursor Agent | `agent` | `cursor agent`、`cusor`、旧版 `cursor-agent` |
| Grok Build | Grok Build / Grok CLI | `grok` | `gork`、`grok build` |

`cusor` 和 `gork` 按用户原始表达保留为识别纠错别名，但绝不作为最终命令输出。根据当前官方文档，Cursor CLI 的规范入口是 `agent`，xAI 的规范产品名是 Grok Build、可执行文件是 `grok`。

本目录不是把所有字符串同时提交给 ASR。当前 InkTalk 对热词使用保守的 80-token 请求预算，因此需要：

1. 完整命令保存在本地目录中，用于候选、校验和口述归一化。
2. 每次 ASR 会话只选择 CLI 核心词、当前 Agent 和当前命令位置最相关的热词。
3. Slash、短横线、双横线和引号由本地口述语法生成，不依赖 ASR 直接输出符号。
4. 命令目录随 InkTalk 版本更新，并记录官方来源和核对日期。

本文中的官方命令核对日期为 2026-09-04。Agent CLI 会持续更新，设备上当前版本的 `--help` 或会话内 `/` 菜单仍是最终依据。

当前目录已实现于 `app/src/main/java/com/inktalk/ime/cli/AgentCliCatalog.kt`。ASR 会通过 `CliHotwordResolver` 选择动态子集；关闭某个 Agent 词包后，该 Agent 不再进入自动热词与自动别名归一化。真实供应商识别率和设备上具体 CLI 版本的命令可用性仍待真机验收。

## 1. 目录的数据层

### 1.1 识别热词

识别热词用于 ASR 偏置，只包含适合语音识别的自然词组，例如：

```text
Codex
Codex CLI
Claude Code
GitHub Copilot
Cursor Agent
Grok Build
MCP
sandbox
worktree
resume
review
permissions
```

识别热词不直接决定最终字符，也不包含 API Key、主机名、路径或用户命令历史。

### 1.2 口述归一化

归一化规则把明确的口述符号和受限别名转换为命令 token：

| 口述 | 规范输出 | 生效条件 |
| --- | --- | --- |
| 「斜杠 model」 | `/model` | Agent 会话目标；位于命令起始位置 |
| 「双横线 model」 | `--model` | 命令模式；不在自由文本或引号中 |
| 「短横线 p」 | `-p` | 命令模式；字母参数明确 |
| 「艾特 src」 | `@src` | 用户明确说「艾特」，不把普通英文 `at` 自动转换 |
| 「感叹号 npm test」 | `! npm test` | Agent 支持 `!` Shell 入口且位于行首 |
| 「管道」 | `|` | 命令模式；前后存在 token |
| 「双与」 | `&&` | 命令模式 |
| 「双竖线」 | `||` | 命令模式 |
| 「重定向」 | `>` | 命令模式 |
| 「追加重定向」 | `>>` | 命令模式 |
| 「单引号包住 X」 | `'X'` | X 的识别边界明确 |
| 「双引号包住 X」 | `"X"` | X 的识别边界明确 |
| 「gork」 | `grok` | 已选择 Grok，且 token 位于可执行文件位置 |
| 「cusor agent」 | `agent` | 已选择 Cursor，且 token 位于可执行文件位置 |

普通自然语言中的「斜杠」「管道」「at」「and」不得自动转换。转换前必须同时满足 CLI 语音意图、token 位置和当前 Agent 约束。

### 1.3 命令候选

命令候选是本地结构化目录，负责：

- 在键盘候选条中补全。
- 在语音识别结束后匹配最接近的规范命令。
- 标记命令属于 Shell 入口、启动参数或会话内 Slash Command。
- 标记版本相关、上下文相关、权限放宽或破坏性命令。

识别到近似词时，InkTalk 显示显式修订，例如：

```text
识别：gork 斜杠 plan
修订：Grok → grok；斜杠 plan → /plan
草稿：/plan
```

用户可以逐项撤销修订。InkTalk 不能在后台静默改变路径、引号内文本或自由提示词。

## 2. 数据模型

```kotlin
enum class AgentCliId {
    GENERIC_SHELL,
    CODEX,
    CLAUDE_CODE,
    GITHUB_COPILOT,
    CURSOR,
    GROK_BUILD,
}

enum class AgentCommandSurface {
    SHELL_ENTRY,
    SESSION_SLASH_COMMAND,
    SESSION_PROMPT,
}

enum class CatalogMaturity {
    STABLE,
    EXPERIMENTAL,
    CONTEXTUAL,
    LEGACY_ALIAS,
}

data class AgentCliVoicePack(
    val id: AgentCliId,
    val displayName: String,
    val executable: String,
    val recognitionPhrases: List<String>,
    val correctionAliases: Map<String, String>,
    val shellCommands: List<AgentCommand>,
    val slashCommands: List<AgentCommand>,
    val sourceUrls: List<String>,
    val verifiedAt: String,
)

data class AgentCommand(
    val canonical: String,
    val surface: AgentCommandSurface,
    val maturity: CatalogMaturity,
    val riskTags: Set<String> = emptySet(),
)
```

命令的说明文案、热词和规范 token 分开保存。更新翻译或语音别名时，不能修改机器可读的 `canonical`。

## 3. 公共 CLI 核心包

所有 Agent 共用的低成本热词：

```text
CLI
Agent
TUI
MCP
ACP
sandbox
worktree
model
plan
ask
review
resume
status
context
compact
permissions
plugin
skills
usage
login
logout
```

以下词只有在命令目录中使用，不默认成为高优先级通用热词：

```text
force
yolo
always approve
dangerously skip permissions
danger full access
allow all
delete
purge
```

这些词需要被准确识别，但不应作为普通推荐候选。

## 4. Codex CLI 包

### 4.1 识别热词

```text
Codex
Codex CLI
OpenAI Codex
exec
resume
review
sandbox
app server
exec policy
MCP
plugin marketplace
remote control
permissions
```

### 4.2 Shell 命令目录

P0 收录当前官方稳定入口：

```text
codex
codex app
codex apply
codex archive
codex completion
codex delete
codex doctor
codex exec
codex features
codex fork
codex login
codex logout
codex mcp
codex plugin
codex plugin marketplace
codex resume
codex review
codex sandbox
codex unarchive
codex update
```

实验性入口可以保存在完整目录中，但不进入默认候选，例如 `codex app-server`、`codex cloud`、`codex execpolicy` 和 `codex remote-control`。已弃用命令不得进入默认候选。

高频启动参数候选：

```text
--model
--sandbox
--ask-for-approval
--cd
--add-dir
--search
--profile
--json
--output-last-message
--last
--all
```

### 4.3 Slash Commands

```text
/permissions
/agent
/plugins
/clear
/compact
/copy
/diff
/exit
/approve
/skills
/init
/mcp
/model
/fast
/plan
/goal
/fork
/resume
/review
/status
/usage
/quit
```

`/delete`、权限放宽选项和 `--dangerously-bypass-approvals-and-sandbox` 只进入识别与风险目录，不作为普通补全候选。

官方来源：[Codex CLI command reference](https://developers.openai.com/codex/cli/reference)。

## 5. Claude Code 包

### 5.1 识别热词

```text
Claude
Claude Code
Anthropic
Sonnet
Opus
MCP
permissions
compact
code review
remote control
subtask
```

### 5.2 Shell 命令目录

```text
claude
claude -p
claude -c
claude -r
claude update
claude doctor
claude import
claude logs
claude mcp
claude plugin
claude remote-control
claude stop
```

`claude setup-token` 需要准确识别，但它会产生敏感令牌，不进入普通候选或语音快捷模板。

### 5.3 Slash Commands

```text
/add-dir
/clear
/compact
/context
/code-review
/review
/doctor
/exit
/fast
/fork
/goal
/help
/init
/login
/logout
/mcp
/memory
/model
/permissions
/plan
/plugin
/resume
/skills
/status
/subtask
/tasks
/usage
/verify
/voice
```

命令是否出现可能受版本、平台、计划、连接方式和功能开关影响。InkTalk 只能标注「目录中存在」，不能显示「当前会话一定可用」。

官方来源：[Claude Code CLI reference](https://code.claude.com/docs/en/cli-usage) 与 [Claude Code commands](https://code.claude.com/docs/en/commands)。

## 6. GitHub Copilot CLI 包

### 6.1 识别热词

```text
GitHub
GitHub Copilot
Copilot CLI
Copilot
autopilot
delegate
chronicle
sidekick
MCP
skills
permissions
```

### 6.2 Shell 命令目录

```text
copilot
copilot app
copilot completion
copilot help
copilot init
copilot login
copilot mcp
copilot plugin
copilot plugins list
copilot skill
copilot update
copilot version
```

### 6.3 Slash Commands

```text
/add-dir
/agent
/ask
/autopilot
/goal
/clear
/new
/compact
/context
/copy
/cwd
/cd
/delegate
/diagnose
/diff
/help
/init
/login
/logout
/mcp
/model
/models
/permissions
/plan
/refine
/remote
/review
/sandbox
/skills
/tasks
/terminal
/usage
```

`/allow-all`、`/yolo`、`! COMMAND` 和单独的 `$` Shell 入口属于权限或执行敏感项。它们进入识别目录和风险规则，但不进入默认推荐首屏。

官方来源：[GitHub Copilot CLI command reference](https://docs.github.com/en/copilot/reference/copilot-cli-reference/cli-command-reference)。

## 7. Cursor CLI 包

### 7.1 规范入口与兼容别名

当前 Cursor 官方文档使用 `agent` 作为 CLI 可执行文件：

```text
agent
```

`cursor-agent` 可以保留为旧版本识别别名，但 InkTalk 不能在未确认用户版本时把它静默改写成 `agent`。由于 `agent` 是通用英文单词，只有用户明确选择 Cursor 包时才把它提升为可执行文件热词。

### 7.2 识别热词

```text
Cursor
Cursor CLI
Cursor Agent
agent
worktree
sandbox
Run Everything
Cloud Agent
ACP
MCP
```

### 7.3 Shell 命令目录

```text
agent
agent login
agent logout
agent status
agent whoami
agent about
agent models
agent mcp
agent sandbox
agent worker
agent acp
agent update
agent ls
agent resume
agent create-chat
agent generate-rule
agent install-shell-integration
agent uninstall-shell-integration
agent help
```

高频启动参数候选：

```text
--print
--output-format
--resume
--continue
--model
--mode
--plan
--list-models
--sandbox
--workspace
--worktree
```

### 7.4 Slash Commands

```text
/model
/run-everything
/plan
/ask
/debug
/goal
/logs
/update
/rename
/clear
/resume
/fork
/summarize
/compress
/rewind
/shell
/help
/open
/logout
/quit
/exit
/mcp
/plugin
/config
/sandbox
```

`--force`、`--yolo`、`--trust` 和 `/run-everything` 会放宽执行约束，应触发复核提示，不进入普通推荐首屏。

官方来源：[Cursor CLI overview](https://cursor.com/docs/cli/overview)、[Cursor CLI parameters](https://cursor.com/docs/cli/reference/parameters) 与 [Cursor CLI slash commands](https://cursor.com/docs/cli/reference/slash-commands)。

## 8. Grok Build 包

### 8.1 规范名称与纠错

xAI 官方产品名是 Grok Build，可执行文件是 `grok`。用户输入中的 `gork` 作为 ASR 常见转写错误处理：

```text
gork -> grok
```

该规则仅在 Grok 包已选中且词位于命令头时生效。文件名、路径、引号内容和自由提示中的 `gork` 不自动改写。

### 8.2 识别热词

```text
Grok
Grok Build
Grok CLI
xAI
inspect
always approve
deep research
workflow
personas
marketplace
```

### 8.3 Shell 命令目录

```text
grok
grok -p
grok login
grok logout
grok inspect
grok models
grok mcp
grok plugin
grok plugin marketplace
grok sessions
grok export
grok import
grok memory clear
grok worktree
grok dashboard
grok agent stdio
grok wrap
grok update
grok version
grok completions
grok setup
grok --version
```

高频参数 `--model`、`--resume`、`--continue`、`--session-id`、`--cwd`、`--worktree` 和 `--output-format` 进入本地目录。`--always-approve` 与别名 `--yolo` 需要准确识别，但不进入默认候选。

### 8.4 Slash Commands

```text
/quit
/exit
/help
/home
/new
/clear
/resume
/sessions
/fork
/rename
/context
/compact
/model
/effort
/plan
/view-plan
/btw
/tasks
/settings
/config
/usage
/privacy
/plugins
/marketplace
/skills
/mcps
/deep-research
/workflow
/workflows
```

`/always-approve` 和 `/auto` 属于权限模式切换；前者必须触发明显复核。功能相关命令可能只在对应能力可用时出现。

官方来源：[Grok Build overview](https://docs.x.ai/build/overview)、[Grok Build CLI reference](https://docs.x.ai/build/cli/reference) 与 [Grok Build modes and commands](https://docs.x.ai/build/modes-and-commands)。

## 9. 动态热词选择

### 9.1 选择上下文

```kotlin
data class CliAsrContext(
    val agent: AgentCliId,
    val surface: AgentCommandSurface,
    val draftPrefix: String,
    val userPinnedCliHotwords: List<String>,
)
```

热词解析顺序：

1. 保证当前 Agent 的规范名称和可执行文件进入请求。
2. 加入用户固定的 CLI 热词，按最新固定优先。
3. 根据当前草稿前缀加入下一层可能命令，例如 `codex plugin` 后优先 `marketplace`。
4. 加入当前 Agent 的高频命令词。
5. 加入公共 CLI 核心词。
6. 预算仍有剩余时，加入其他 Agent 的规范名称和通用用户热词。

若强制词集合超过预算，保留规范名称、可执行文件和当前前缀所需词，舍弃低优先级候选。不能让通用 301 个内置词抢占 CLI 会话的全部预算。

### 9.2 不应直接进入 ASR 的内容

- 带 `/`、`--`、引号或变量符号的完整机器命令。
- 文件路径、主机名、仓库名和用户历史命令。
- API Key、令牌和环境变量值。
- 已弃用或只在旧版本存在的命令。
- 插件、技能或 MCP 动态生成的自定义命令，除非用户明确固定。

这些内容由本地目录、用户显式片段或未来终端桥接处理。

## 10. 风险标签

Agent CLI 命令需要新增风险标签：

| 标签 | 例子 | 默认行为 |
| --- | --- | --- |
| `permission_relaxing` | `--yolo`、`--force`、`--always-approve`、`/allow-all` | 识别但不主动推荐；送入前复核 |
| `sandbox_bypass` | `--dangerously-bypass-approvals-and-sandbox`、`--dangerously-skip-permissions` | 高风险提示；不提供语音一键执行 |
| `destructive_session` | `/delete`、项目状态清除或 purge | 展示影响范围；要求确认 |
| `credential_output` | `claude setup-token` | 不进入语音快捷候选；提醒终端会显示敏感值 |
| `direct_shell` | `! COMMAND`、`/terminal COMMAND`、`/shell COMMAND` | 按嵌套 Shell 命令重新扫描 |
| `contextual` | 依赖版本、计划、平台或插件的命令 | 标注「当前版本可能不可用」 |

风险标签不阻止 ASR 识别。准确识别危险命令是安全能力的一部分，但识别和推荐必须分开。

## 11. 目录更新与验证

每个 InkTalk 版本更新 Agent CLI 目录时：

1. 从对应厂商官方命令参考页核对规范名称、可执行文件和命令。
2. 标记新增、稳定、实验性、上下文相关、旧别名和已弃用项。
3. 保留用户自定义 CLI 热词，不用新内置目录覆盖。
4. 运行重复项、别名冲突、危险命令首屏泄漏和热词预算测试。
5. 在真机 ASR 中逐项口述代表性品牌、子命令、Slash Command 和短横线参数。
6. 将识别结果与最终规范草稿分别记录；自动测试不能代替真实供应商 ASR 验收。

不建议在输入法启动时实时抓取厂商文档。实时抓取会增加网络、内容真实性和回滚风险。首版随 APK 发布已审核目录；后续若需要远程更新，应使用签名目录、版本约束和本地回滚。
