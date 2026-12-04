# XiXiの待办清单 · 安卓版

独立 Android App，与电脑版（xixi-todo-desktop）彻底分开。

- 技术栈：Kotlin + Compose + Kyant0/backdrop（Liquid Glass）
- 版本：四段式，版本号由 `app/build.gradle.kts` 的 `vc` 推导（vc÷11 进位）
- 数据：本地 JSON + 坚果云 WebDAV 同步（与电脑版同格式）
- 更新：每次启动自动检查，从 GitHub Releases 拉取

## 版本历史

见 `app/src/main/java/com/xixi/todo/nativeapp/ui/Changelog.kt`（内置完整更新日志），
以及本仓库的 Releases（每个版本一条）。

## 构建

```
gradle assembleDebug
```

需要 Android SDK 34 + JDK 21。产物在 `app/build/outputs/apk/debug/`。
