# InkTalk 全键盘拼音升级说明

日期：2026-09-04

## 实现范围

- 轻量 TSV 引擎新增硬分隔、自动分段组合、部分选词、稳定分页和重复词条合并。
- 增加可替换 `PinyinEngine` 接口；Rime 1.17.0 作为默认关闭的实验引擎，初始化或查询失败时回退轻量引擎。
- Rime 使用项目自有 JNI，从固定源码构建四个 Android ABI；不包含 Lua、Predict、Octagram 或外部插件。
- 自定义热词优先使用词典读音；缺少整词时根据最高权重单字读音生成本地拼音，可覆盖人名和专有名词。
- 候选查询在 latest-only 单线程队列中执行。快速输入只应用最新结果；候选未就绪时的空格、标点等安全动作按顺序回放，发送类动作不会越过未确认组合文本。
- 本地学习只保存「拼音、候选、次数、时间」，最多保留 5,000 组；可以关闭或清除。密码字段和带 `IME_FLAG_NO_PERSONALIZED_LEARNING` 的输入框不会记录。
- 候选区支持分页和可滚动网格展开；增加 48dp 候选触控区、长按符号、连续删除、空格滑动光标、一次大写、大写锁定及编辑器动作键。
- 密码、数字、邮箱、URL、`IME_FLAG_FORCE_ASCII` 和 `IME_FLAG_NO_ENTER_ACTION` 按宿主 `EditorInfo` 处理。
- `IME_FLAG_FORCE_ASCII` 会隐藏非 ASCII 长按字符；密码字段的语言锁和数字密码的页锁会直接反映为禁用键，不保留伪可用入口。
- 600–899dp 的辅助键盘保持全宽；900dp 以上才使用左右分栏，并为语音控制列保留 344dp，避免模式胶囊与麦克风重叠。紧凑布局隐藏重复的大麦克风区，通过键盘内「语音」键返回。
- 大屏极简语音态只镜像底部单手控制区，顶部工具栏始终保持全宽；辅助键盘的换侧按钮贴近两列内缘，视图重建与密度变化会强制重新计算布局。

## 构建与许可证

- 固定 NDK `28.0.13004108`、CMake `3.31.6`、librime commit `33e78140250125871856cdc5b42ddc6a5fcd3cd4`、Boost `1.89.0`。
- `scripts/prepare_librime_sources.sh` 使用内核 advisory lock、commit、归档 SHA-256 和本地源树状态校验；下载目录位于 `app/src/main/cpp/vendor/`，已从 Git 排除。
- AOSP 65,105 行拼音词典生成器校验固定源 SHA-256；生成结果可重复。
- Rime 运行时资源会核对精确文件集合与逐文件 SHA-256，缺失、损坏或 APK 已删除的旧资源会在初始化前修复。
- APK 内包含 `assets/third_party_licenses/THIRD_PARTY_LICENSES.txt`，设置页可离线打开「拼音引擎开源许可」；RapidJSON 包含完整 MIT 正文。

## 验证边界

已完成 JVM 单元测试、Lint、四 ABI Debug 原生构建、JNI 符号检查、16 KB LOAD 对齐、APK `zipalign -P 16`、生成器确定性检查和 host librime 行为验证。Host 验证的首选结果包括：

- `woxiangchifan` → `我想吃饭`
- `xi'an` → `西安`
- `xian` → `先`
- 自定义短语 `liuyuhang` → `刘宇航`
- 自定义短语 `inktalk` → `InkTalk`

最终自动验证结果：

- JVM：186 项测试，0 failure、0 error。
- Android Lint：0 error、90 warning。
- Debug APK：75,070,136 bytes，SHA-256 `eb30d83edd6678fe53932294aaec2f8ba83f8ed570f3b934aa9e5e9e4a90d0d8`。
- 签名 Release APK：45,912,183 bytes，SHA-256 `f0a4c59b4cfa3a19dd4b8de6ae4c9528ce4d657ebecbe11e844918814098f135`；版本为 `0.5.7` / versionCode `14`，通过 v2、v3、v4 签名校验，签名证书与旧版一致。
- APK 已包含 `arm64-v8a`、`armeabi-v7a`、`x86`、`x86_64` 四份 `libinktalk_rime.so`；每份 ELF 的 `PT_LOAD` 均为 `0x4000` 对齐，且 APK 通过 `zipalign -P 16`。
- APK 内许可包与源码一致，SHA-256 `933c5555dc720d8ad77649cf6313f969387ab25c9f4b49c5af57dbd1bff63742`。

当前没有连接 Android 设备或可用 AVD。以下项目仍未验收：真实宿主输入框、首次设备词典部署耗时、触控手感、候选弹层、TalkBack、折叠过程和宽屏左右布局。本次已在本地生成新的签名 `0.5.7` Release，但没有提升 versionCode，因此它是同版本替换包，不会被已安装的 `0.5.7` 识别为更新。本次没有安装、上传、部署或提交 Git。
