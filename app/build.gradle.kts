plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.xixi.todo.nativeapp"
    compileSdk = 36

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
        val vc = 34
        versionCode = vc
        versionName = "1.${(vc / 121) % 11}.${(vc / 11) % 11}.${vc % 11}"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            isShrinkResources = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }

    buildFeatures {
        compose = true
        buildConfig = true
    }
    packaging { resources.excludes += "/META-INF/{AL2.0,LGPL2.1}" }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2025.11.01")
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

    // ★液态玻璃：Kyant0/backdrop（AGSL RuntimeShader + lens/blur/highlight）
    implementation("io.github.kyant0:backdrop:1.0.1")

    // WebDAV 同步（坚果云）
    implementation("com.squareup.okhttp3:okhttp:4.12.0")

    debugImplementation("androidx.compose.ui:ui-tooling")
}
