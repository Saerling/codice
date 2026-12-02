// AGP 9 trae Kotlin integrado: ya no se aplica org.jetbrains.kotlin.android.
// El plugin de Compose debe ir con la misma versión de Kotlin que usa AGP 9.2 (2.3.10).
plugins {
    id("com.android.application") version "9.2.1" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.3.10" apply false
}
