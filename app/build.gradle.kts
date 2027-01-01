plugins {
    id("com.android.application")
    // ★AGP 9 内置 Kotlin，不再 apply kotlin-android（AGP 9.0 起强制移除）
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.xixi.todo.nativeapp"
    // ★backdrop 2.0.2 / Compose 1.13 的 AAR 要求 compileSdk ≥ 37.2（37.0 不够）
    //   AGP 9 用 compileSdkMinor 单独指定 minor 版本，不再是 "37.2" 字符串
    compileSdk = 37
    compileSdkMinor = 2

    defaultConfig {
        applicationId = "com.xixi.todo.nativeapp"
        minSdk = 24
        targetSdk = 36
        // ★★四段式版本号（与徒步小记原生版同一套规则）
        //   只看 versionCode 推版本名，以后发版只改 vc 这一行，不用手抄。
        //   索引   = vc - 1
        //   ★版本名末位直接 = versionCode（不再 vc-1），两者永远一致：
        //     vc=3 → 1.0.0.3，不会再看懂一个数字、搞混另一个。
        //   第四段 = vc % 11
        //   第三段 = (vc / 11) % 11
        //   第二段 = (vc / 121) % 11
        //   每段 0~10 共 11 个值，满 10 进位 ⇒ 1.0.0.3 → 1.0.0.4 … 1.0.10.10 → 1.1.0.0
        val vc = 79
        versionCode = vc
        versionName = "1.${(vc / 121) % 11}.${(vc / 11) % 11}.${vc % 11}"
    }

    signingConfigs {
        create("release") {
            // ★正式版签名：密码读本机 ~/.gradle/gradle.properties（或 CI Secrets），
            //   不写进仓库；debug 签名只用于本地调试，不再发布
            val ksFile = rootProject.file("xixi-todo-release.jks")
            if (ksFile.exists()) {
                storeFile = ksFile
                storePassword = (project.findProperty("XIXI_RELEASE_STORE_PASSWORD") as String?) ?: ""
                keyAlias = "xixi-todo"
                keyPassword = (project.findProperty("XIXI_RELEASE_KEY_PASSWORD") as String?) ?: ""
            }
        }
    }

    buildTypes {
        release {
            // ★2026-12-07 开 R8 代码压缩 + 资源缩减：
            //   项目无 Gson/Moshi/Room/序列化框架，::class.java 全是系统 API，
            //   R8 无可误伤点。字体资源早已不用（Theme.kt 用 FontFamily.Default），
            //   一并删掉，包体从 18MB 砍下来。
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    // ★AGP 9 内置 Kotlin：旧的 kotlinOptions DSL 已移除，改用 compilerOptions
    kotlin {
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
    packaging { resources.excludes += "/META-INF/{AL2.0,LGPL2.1}" }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2026.11.01")
    implementation(composeBom)

    implementation("androidx.core:core-ktx:1.12.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.6")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.6")
    implementation("androidx.activity:activity-compose:1.9.2")

    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    // ★液态玻璃底座：Miuix blur + material（prism_ui / FlSpeak 同款渲染管线）
    implementation("top.yukonga.miuix.kmp:miuix-blur:0.9.5-rc06")
    implementation("top.yukonga.miuix.kmp:miuix-material:0.9.5-rc06")
    // ★旧底座暂留，待全部玻璃组件迁移完成后移除
    implementation("io.github.kyant0:backdrop:2.0.2")
    // ★鸿蒙式粒子消散（备选库：Vanish-Composable 0.0.2 在 JitPack 不可用且 Compose 版本过旧）
    implementation("com.github.hoomanmmd.FadeOutParticle:core:2.0.6")
    implementation("com.github.hoomanmmd.FadeOutParticle:compose:2.0.6")

    // WebDAV 同步（坚果云）
    implementation("com.squareup.okhttp3:okhttp:4.12.0")

    debugImplementation("androidx.compose.ui:ui-tooling")
}
