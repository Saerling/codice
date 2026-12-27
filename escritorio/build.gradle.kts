import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// Códice para Linux. No hay copia del código: compila las mismas fuentes de app-android/ con Compose
// Multiplatform. Lo que en Android es del sistema se resuelve aquí de dos formas:
//   compat/      las pocas clases de Android que usan las pantallas (Context, Uri, Bitmap…), hechas para Linux
//   reemplazos/  las piezas que en Linux funcionan distinto (PDF, cifrado, corrector, lápiz, modelo, actualizador)
plugins {
    kotlin("jvm") version "2.3.10"
    id("org.jetbrains.kotlin.plugin.compose") version "2.3.10"
    id("org.jetbrains.compose") version "1.10.3"
}

val build = System.getenv("CODICE_BUILD")?.toIntOrNull() ?: 1
version = "0.2.$build"

val android = file("../app-android/app/src")

// R.font.x, R.drawable.x… con los mismos nombres que en Android.
val generarR by tasks.registering {
    val res = android.resolve("main/res")
    val salida = layout.buildDirectory.dir("generado/r")
    inputs.dir(res)
    outputs.dir(salida)
    doLast {
        var id = 1
        val rutas = StringBuilder()
        val cuerpo = StringBuilder()
        listOf("font", "drawable", "raw").forEach { tipo ->
            cuerpo.append("    object $tipo {\n")
            res.resolve(tipo).listFiles()?.filter { it.isFile }?.sortedBy { it.name }?.forEach { f ->
                cuerpo.append("        const val ${f.nameWithoutExtension} = $id\n")
                rutas.append("        $id to \"$tipo/${f.name}\",\n")
                id++
            }
            cuerpo.append("    }\n")
        }
        salida.get().file("R.kt").asFile.apply { parentFile.mkdirs() }.writeText(
            "package com.saerling.codice\n\n@Suppress(\"ClassName\", \"ConstPropertyName\")\nobject R {\n$cuerpo\n    val rutas: Map<Int, String> = mapOf(\n$rutas    )\n}\n",
        )
    }
}

kotlin {
    compilerOptions { jvmTarget.set(JvmTarget.JVM_25) }
    sourceSets.main {
        kotlin.srcDir(android.resolve("main/java"))
        kotlin.srcDir(generarR)
        // Piezas propias de Android: su versión de Linux está en src/main/kotlin/reemplazos.
        kotlin.exclude(
            "com/saerling/codice/MainActivity.kt",
            "com/saerling/codice/datos/CifradorKeystore.kt",
            "com/saerling/codice/formato/Pdf.kt",
            "com/saerling/codice/formato/LectorPdf.kt",
            "com/saerling/codice/ia/GestorModelo.kt",
            "com/saerling/codice/ia/MotorLocal.kt",
            "com/saerling/codice/trabajo/CuentaGoogle.kt",
            "com/saerling/codice/ui/Lapiz.kt",
            "com/saerling/codice/ui/Plataforma.kt",
            "com/saerling/codice/util/Actualizador.kt",
            "com/saerling/codice/util/Corrector.kt",
            "com/saerling/codice/util/Voz.kt",
        )
    }
    sourceSets.test {
        // Las mismas pruebas de la app Android corren también aquí (menos las que necesitan Android).
        kotlin.srcDir(android.resolve("test/java"))
        // El proyecto inventado de las capturas del teléfono, para que las del PC se puedan comparar.
        kotlin.srcDir(android.resolve("capturas/java"))
        kotlin.exclude("**/CapturasTest.kt", "**/EditorSeguroTest.kt")
    }
}

java {
    sourceCompatibility = JavaVersion.VERSION_25
    targetCompatibility = JavaVersion.VERSION_25
}

// Las pruebas compartidas leen los prompts con rutas relativas a app-android/app.
tasks.test {
    workingDir = file("../app-android/app")
    environment("CODICE_DATOS", layout.buildDirectory.dir("datos-prueba").get().asFile.path)
    systemProperty("salida", layout.buildDirectory.dir("capturas").get().asFile.path)
    maxHeapSize = "3g"
    jvmArgs("--enable-native-access=ALL-UNNAMED")
    testLogging { showStandardStreams = true; exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL }
}

// El proyecto de ejemplo con el que se toman las capturas (pruebas/capturas.sh).
tasks.register<JavaExec>("muestra") {
    classpath = sourceSets.test.get().runtimeClasspath
    mainClass = "com.saerling.codice.HacerMuestraKt"
    environment("CODICE_DATOS", layout.buildDirectory.dir("muestra").get().asFile.path)
    jvmArgs("--enable-native-access=ALL-UNNAMED")
}

sourceSets.main { resources.srcDir(android.resolve("main/assets")) }
tasks.processResources {
    listOf("font", "drawable", "drawable-nodpi", "raw").forEach { t -> from(android.resolve("main/res/$t")) { into(t) } }
    // Pesos fijos para el PDF; los hace paquete/fuentes-pdf.py antes de compilar.
    from(file("build/fuentes-pdf")) { into("pdf") }
}

dependencies {
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.10.2")
    // El motor de la Musa, en su versión para PC. El Gemma 4 E2B que publica Hugging Face pide 0.20 o más nuevo.
    implementation("com.google.ai.edge.litertlm:litertlm-jvm:0.20.1")
    implementation("org.jsoup:jsoup:1.18.3")
    // Modo página: pinta en pantalla el PDF exportado.
    implementation("org.apache.pdfbox:pdfbox:3.0.5")

    testImplementation("junit:junit:4.13.2")
}

compose.desktop {
    application {
        mainClass = "com.saerling.codice.escritorio.PrincipalKt"
        jvmArgs += listOf("-Dcodice.version=$version", "-Xmx2g", "--enable-native-access=ALL-UNNAMED", "-Dfile.encoding=UTF-8", "-Dawt.useSystemAAFontSettings=on")
        nativeDistributions {
            packageName = "codice"
            packageVersion = "1.0.0"
            modules("java.instrument", "java.management", "java.naming", "java.sql", "java.net.http", "jdk.unsupported", "jdk.crypto.ec", "jdk.localedata", "jdk.charsets", "jdk.accessibility", "jdk.zipfs")
        }
    }
}

// Mide modelos con la Musa de verdad (src/test/kotlin/CompararMusa.kt). Lo usa el flujo «Comparar modelos de la Musa».
tasks.register<JavaExec>("compararMusa") {
    classpath = sourceSets.test.get().runtimeClasspath
    mainClass = "com.saerling.codice.CompararMusaKt"
    environment("CODICE_DATOS", layout.buildDirectory.dir("comparar").get().asFile.path)
    jvmArgs("--enable-native-access=ALL-UNNAMED", "-Xmx1g")
}
