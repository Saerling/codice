import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

val capturas = project.hasProperty("capturas")
// -Pmotor=…: prueba de la Musa en un Android emulado con esa versión del motor (musa-android.yml). La app publicada no lo usa.
val motorPrueba = findProperty("motor") as String?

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
        versionName = "0.2.$build"
        // El A57 y la tablet son ARM de 64 bits: sin x86 ni 32 bits el APK pesa la mitad.
        ndk { abiFilters += listOf(if (motorPrueba != null) "x86_64" else "arm64-v8a") }
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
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

    // Capturas de las pantallas reales con Robolectric (sin emulador): solo entran con -Pcapturas,
    // así las pruebas y la publicación normales no dependen de ellas.
    if (capturas) {
        sourceSets.getByName("test").kotlin.directories.add("src/capturas/java")
        testOptions {
            unitTests {
                isIncludeAndroidResources = true
                all {
                    it.maxHeapSize = "3g"
                    it.systemProperty("robolectric.graphicsMode", "NATIVE")
                    it.systemProperty("robolectric.pixelCopyRenderMode", "hardware")
                    it.systemProperty("roborazzi.test.record", "true")
                    it.testLogging { exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL }
                }
            }
        }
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
    // El modelo que publica Hugging Face desde el 14 de diciembre de 2026 pide 0.20 o más nuevo; el anterior también abre.
    // Antes de cambiarlo, correr musa-android.yml. 0.17+ requiere Kotlin 2.3. Para la última versión: "latest.release".
    implementation("com.google.ai.edge.litertlm:litertlm-android:${motorPrueba ?: "0.20.1"}")

    // Carpetas elegidas por el usuario (respaldo automático y sincronización).
    implementation("androidx.documentfile:documentfile:1.1.0")
    // Leer HTML de AO3 y el pegado con formato.
    implementation("org.jsoup:jsoup:1.18.3")
    // Texto de los PDF que se suben.
    implementation("com.tom-roush:pdfbox-android:2.0.27.0")
    // Permiso para guardar copias en tu Google Drive (ver trabajo/CuentaGoogle.kt).
    implementation("com.google.android.gms:play-services-auth:21.3.0")
    // Escritura a mano con lápiz (reconocimiento en el dispositivo, sin Google Play Services).
    implementation("com.google.mlkit:digital-ink-recognition:19.0.0")

    testImplementation("junit:junit:4.13.2")
    if (motorPrueba != null) {
        androidTestImplementation("androidx.test:runner:1.6.2")
        androidTestImplementation("androidx.test.ext:junit:1.2.1")
    }
    if (capturas) {
        testImplementation("org.robolectric:robolectric:4.14.1")
        testImplementation(composeBom)
        testImplementation("androidx.compose.ui:ui-test-junit4")
        debugImplementation("androidx.compose.ui:ui-test-manifest")
        testImplementation("io.github.takahirom.roborazzi:roborazzi:1.43.1")
        testImplementation("io.github.takahirom.roborazzi:roborazzi-compose:1.43.1")
    }
}
