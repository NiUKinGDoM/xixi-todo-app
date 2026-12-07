// 「xixiの待办清单」安卓原生版
// ★2026-12-07 升级 backdrop 1.0.1 → 2.0.2，连带整套工具链升级：
//   backdrop 2.0.2 的 AAR 要求 minCompileSdk=37、依赖 Compose 1.13 / Kotlin stdlib 2.4.21，
//   API 37 最低要 AGP 9.1.1，AGP 9.5 要 Gradle 9.6.0。
//   Kotlin 2.4.21 / AGP 9.5.3 / Gradle 9.6.0 / Compose BOM 2026.11.01
//
// ★AGP 9 起内置 Kotlin（builtInKotlin=true 默认），不再 apply kotlin-android；
//   根里仍声明 KGP/Compose 插件版本是为了把版本抬到 2.4.21（AGP 内置默认 2.4.20）。
plugins {
    id("com.android.application") version "9.5.3" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.4.21" apply false
}
