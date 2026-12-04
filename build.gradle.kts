// 「xixiの待办清单」安卓原生版
// 工具链与徒步小记原生版保持一致（液态玻璃库要求 Kotlin 2.2 编译）：
//   Kotlin 2.2.21 / AGP 8.9.3 / Gradle 8.11.1 / Compose BOM 2025.11.01
plugins {
    id("com.android.application") version "8.9.3" apply false
    id("org.jetbrains.kotlin.android") version "2.2.21" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.2.21" apply false
}
