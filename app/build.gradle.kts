plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.waseem.juzamma"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.waseem.juzamma"
        minSdk = 24
        targetSdk = 34
        versionCode = 33
        versionName = "5.0"
        // نموذج القرآن يشتغل على الجوالات (arm) والمحاكي (x86_64)
        // فحص المحاكي يحتاج x86_64، والجوالات تحتاج arm بس (عشان حجم التطبيق)
        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a")
            if (project.hasProperty("emulator")) abiFilters += "x86_64"
        }
    }
    androidResources { noCompress += listOf("onnx") }
    // نضغط مكتبات النموذج داخل الملف عشان يصغر حجم التطبيق
    packaging { jniLibs { useLegacyPackaging = true } }

    // مفتاح توقيع ثابت عشان التحديثات تنزل فوق النسخة القديمة
    signingConfigs {
        getByName("debug") {
            storeFile = file("juzamma-debug.jks")
            storePassword = "android"
            keyAlias = "juzamma"
            keyPassword = "android"
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("debug")
        }
        release {
            isMinifyEnabled = false
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.09.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.6")
    implementation("androidx.media3:media3-exoplayer:1.4.1")
    // التعرّف على تلاوة القرآن داخل الجوال (بدون إنترنت)
    implementation(files("libs/sherpa-onnx.aar"))
    testImplementation("junit:junit:4.13.2")
}
