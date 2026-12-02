import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.saerling.codice"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.saerling.codice"
        minSdk = 29 // Android 10: cubre la tablet Huawei y el A57
        targetSdk = 36
        // En GitHub Actions el número de compilación sube solo (CODICE_BUILD).
        val build = System.getenv("CODICE_BUILD")?.toIntOrNull() ?: 1
        versionCode = build
        versionName = "0.1.$build"
    }

    // Firma fija: así cada APK nuevo se instala encima del anterior
    // (también desde el actualizador de la app).
    signingConfigs {
        create("codice") {
            storeFile = rootProject.file("firma/codice.jks")
            storePassword = "codice-firma"
            keyAlias = "codice"
            keyPassword = "codice-firma"
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("codice")
        }
        release {
            signingConfig = signingConfigs.getByName("codice")
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }

    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2025.08.00")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui-tooling-preview")
    debugImplementation("androidx.compose.ui:ui-tooling")

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.work:work-runtime-ktx:2.10.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    // Motor del modelo local (Gemma 4 en formato .litertlm).
    // 0.17+ requiere Kotlin 2.3. Para la última versión: "latest.release".
    implementation("com.google.ai.edge.litertlm:litertlm-android:0.18.1")

    testImplementation("junit:junit:4.13.2")
}
