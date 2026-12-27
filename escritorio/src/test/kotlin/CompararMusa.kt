package com.saerling.codice

import android.content.Context
import com.saerling.codice.datos.*
import com.saerling.codice.formato.MundoImportado
import com.saerling.codice.ia.*
import com.saerling.codice.util.Json
import com.saerling.codice.util.decimal
import com.saerling.codice.util.objetos
import com.saerling.codice.util.texto
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import java.io.File
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.file.Files

/**
 * Compara modelos con la Musa de verdad: el mismo código, los mismos prompts y el mismo recuperador que usa la app,
 * sobre una novela inventada con errores puestos a propósito. Lo corre .github/workflows/comparar-musa.yml.
 *
 *   MODELO=archivo.litertlm  (motor de la app)   o   LLAMA=http://127.0.0.1:8080  (llama-server)
 *   ETIQUETA=e4b  VUELTAS=2  SALIDA=resultado.json
 */
private class Cronometro(private val g: GeneradorTexto) : GeneradorTexto {
    val llamadas = ArrayList<Map<String, Any?>>()
    override val listo get() = g.listo
    override suspend fun generar(sistema: String, prompt: String, temperatura: Double, alAvanzar: ((String) -> Unit)?) = medir(prompt, sistema) { g.generar(sistema, prompt, temperatura, it) }
    override suspend fun razonar(sistema: String, prompt: String, temperatura: Double, alAvanzar: ((String) -> Unit)?) = medir(prompt, sistema) { g.razonar(sistema, prompt, temperatura, it) }
    private suspend fun medir(prompt: String, sistema: String, pedir: suspend ((String) -> Unit) -> String): String {
        val t0 = System.nanoTime()
        var primero = 0L
        val r = pedir { if (primero == 0L) primero = System.nanoTime() }
        val fin = System.nanoTime()
        llamadas.add(mapOf(
            "seg" to (fin - t0) / 1e9, "primera" to (if (primero > 0) (primero - t0) / 1e9 else 0.0), "entrada" to sistema.length + prompt.length,
            "salida" to r.length, "json" to (Json.deModelo(r) != null), "estricto" to (Json.objeto(r) != null), "prompt" to prompt, "texto" to r,
        ))
        if (runCatching { Json.parse(r.trim().removePrefix("```json").removeSuffix("```")) }.isFailure) println("  · JSON imperfecto: ${r.take(700).replace('\n', ' ')}")
        return r
    }
}

/** Para medir modelos de otro motor (llama.cpp) antes de decidir si vale la pena traerlo. */
private class PorHttp(private val base: String) : GeneradorTexto {
    private val http = HttpClient.newHttpClient()
    override val listo = true
    override suspend fun generar(sistema: String, prompt: String, temperatura: Double, alAvanzar: ((String) -> Unit)?): String {
        val cuerpo = Json.stringify(mapOf(
            "messages" to listOf(mapOf("role" to "system", "content" to sistema), mapOf("role" to "user", "content" to prompt)),
            "temperature" to temperatura, "top_k" to 40, "top_p" to 0.95, "max_tokens" to 3000, "cache_prompt" to false,
            "chat_template_kwargs" to mapOf("enable_thinking" to false),
        ))
        val r = http.send(HttpRequest.newBuilder(URI("$base/v1/chat/completions")).header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(cuerpo)).build(), HttpResponse.BodyHandlers.ofString())
        val m = Json.objeto(r.body()) ?: error("respuesta rara: ${r.body().take(300)}")
        if (r.statusCode() != 200) error("HTTP ${r.statusCode()}: ${r.body().take(300)}")
        @Suppress("UNCHECKED_CAST")
        val msg = m.objetos("choices").first()["message"] as Map<String, Any?>
        return msg["content"]?.toString().orEmpty().substringAfter("</think>").trim()
    }
}

object CompararMusa {
    /** Lo mismo con cada forma de usar el borrador, en la misma máquina: solo así se pueden comparar los tiempos. */
    private suspend fun velocidad(alcance: CoroutineScope) {
        val prompts = Prompts { File("../app-android/app/src/main/assets/prompts/$it").readText() }
        for (modo in listOf(null, com.google.ai.edge.litertlm.SpeculativeDecodingMode.ADAPTIVE, com.google.ai.edge.litertlm.SpeculativeDecodingMode.ON)) {
            val m = MotorLocal(Context()).also { it.borrador = modo }
            m.cargar(File(System.getenv("MODELO")), gpu = false, maxTokens = 8192)
            println("== borrador $modo: ${m.estado.value}")
            if (!m.listo) continue
            val dir = Files.createTempDirectory("musa").toFile()
            val repo = Repositorio(dir, alcance).also { NovelaPrueba.poner(it) }
            val c = Cronometro(m)
            val musa = Musa(repo, c, prompts)
            musa.preguntar("¿Qué pasa en el capítulo 2?"); musa.limpiarChat()
            musa.organizar(NovelaPrueba.APUNTES, "apuntes.txt") {}
            c.llamadas.forEach { println("   entrada ${it["entrada"]} letras, primera palabra ${"%.1f".format(it.decimal("primera"))} s, salida ${it["salida"]} letras, total ${"%.1f".format(it.decimal("seg"))} s, ${"%.1f".format((it["salida"] as Int) / (it.decimal("seg") - it.decimal("primera")))} letras/s") }
            m.liberar(); dir.deleteRecursively()
        }
    }

    @JvmStatic fun main(args: Array<String>): Unit = runBlocking {
        val etiqueta = System.getenv("ETIQUETA")
        val alcance = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        if (System.getenv("VELOCIDAD") == "si") { velocidad(alcance); kotlin.system.exitProcess(0) }
        val motor = System.getenv("LLAMA")?.takeIf { it.isNotBlank() }?.let { PorHttp(it) } ?: MotorLocal(Context()).also {
            val t = System.nanoTime()
            it.cargar(File(System.getenv("MODELO")), gpu = false, maxTokens = System.getenv("CONTEXTO")?.toIntOrNull() ?: 8192)
            println("carga: ${it.estado.value} en ${(System.nanoTime() - t) / 1_000_000_000} s")
            check(it.listo)
        }
        val prompts = Prompts { File("../app-android/app/src/main/assets/prompts/$it").readText() }
        val salida = ArrayList<Map<String, Any?>>()

        val solo = System.getenv("SOLO").orEmpty().split(",").filter { it.isNotBlank() }
        suspend fun prueba(nombre: String, vuelta: Int, bloque: suspend (Repositorio, Musa) -> Any?) {
            if (solo.isNotEmpty() && nombre !in solo) return
            val dir = Files.createTempDirectory("musa").toFile()
            val repo = Repositorio(dir, alcance).also { NovelaPrueba.poner(it) }
            val c = Cronometro(motor)
            val r = runCatching { bloque(repo, Musa(repo, c, prompts)) }
            val seg = c.llamadas.sumOf { it.decimal("seg") }
            println("[$etiqueta] $nombre #$vuelta ${"%.0f".format(seg)} s · ${r.exceptionOrNull() ?: r.getOrNull().toString().take(300)}")
            salida.add(mapOf("prueba" to nombre, "vuelta" to vuelta, "seg" to seg, "resultado" to r.getOrNull(), "error" to r.exceptionOrNull()?.toString(), "llamadas" to c.llamadas))
            File(System.getenv("SALIDA")).writeText(Json.stringify(mapOf("etiqueta" to etiqueta, "pruebas" to salida)))
            dir.deleteRecursively()
        }

        if (System.getenv("NOVELA") == "2") {
            suspend fun otra(nombre: String, bloque: suspend (Repositorio, Musa) -> Any?) = prueba(nombre, 1) { r, m -> OtraNovela.poner(r); bloque(r, m) }
            otra("revisar") { r, m -> m.revisarEscena("k3"); r.actual.avisos.map { "${it.tipo.name}: ${it.mensaje} ${it.citas}" } }
            otra("revisar-limpia") { r, m -> m.revisarEscena("k2"); r.actual.avisos.map { "${it.tipo.name}: ${it.mensaje}" } }
            otra("organizar") { _, m -> val l = ArrayList<MundoImportado>(); m.organizar(OtraNovela.APUNTES, "a.txt") { l.add(it) }; l.flatMap { it.fichas }.map { "${it.nombre} (${it.tipo.name}): ${it.descripcion} ${it.campos} ${it.reglas}" } }
            otra("realismo") { r, m -> m.realismo("k3"); r.actual.avisos.map { it.mensaje } }
            OtraNovela.PREGUNTAS.forEachIndexed { i, (taller, q) ->
                otra("p${i + 1}") { r, m -> r.actualizar { p -> p.copy(ajustes = p.ajustes.copy(modoTaller = taller)) }; m.preguntar(q); m.chat.value.last().let { mapOf("pregunta" to q, "respuesta" to it.texto, "citas" to it.citas) } }
            }
            kotlin.system.exitProcess(0)
        }
        for (v in 1..(System.getenv("VUELTAS")?.toIntOrNull() ?: 1)) {
            prueba("revisar", v) { r, m ->
                val x = m.revisarEscena("n4")
                mapOf(
                    "sinopsis" to x.sinopsis, "hechos" to r.actual.hechos.filter { it.escenaId == "n4" }.map { "${r.actual.entidad(it.entidadId)?.nombre}: ${it.texto}" },
                    "nuevas" to r.actual.entidades.filter { it.propuesta }.map { "${it.nombre} (${it.tipo.etiqueta}): ${it.descripcion}" },
                    "avisos" to r.actual.avisos.map { mapOf("tipo" to it.tipo.name, "mensaje" to it.mensaje, "pregunta" to it.pregunta, "citas" to it.citas) },
                )
            }
            prueba("revisar-limpia", v) { r, m -> m.revisarEscena("n2"); r.actual.avisos.map { "${it.tipo.name}: ${it.mensaje}" } }
            prueba("organizar", v) { _, m ->
                val l = ArrayList<MundoImportado>()
                m.organizar(NovelaPrueba.APUNTES, "apuntes.txt") { l.add(it) }
                l.flatMap { it.fichas }.map { f -> mapOf("nombre" to f.nombre, "tipo" to f.tipo.name, "descripcion" to f.descripcion, "campos" to f.campos.map { "${it.first}: ${it.second}" }, "reglas" to f.reglas) }
            }
            prueba("lector", v) { r, m -> m.lectorBeta("n3"); r.actual.avisos.map { it.mensaje } }
            prueba("realismo", v) { r, m ->
                r.actualizar { p -> p.copy(capitulos = p.capitulos + Capitulo("c5", "El camino", escenas = listOf(Escena("n5", "El camino")))) }
                r.guardarTexto("n5", NovelaPrueba.CAMINO)
                m.realismo("n5"); r.actual.avisos.map { it.mensaje }
            }
            prueba("dialogos", v) { r, m ->
                val n = m.atribuirDialogos("n2")
                mapOf("asignados" to n, "quien" to r.actual.escena("n2")!!.dialogos.map { (k, e) -> "$k → ${r.actual.entidad(e)?.nombre}" })
            }
            NovelaPrueba.PREGUNTAS.forEach { (clave, taller, q) ->
                prueba(clave, v) { r, m ->
                    r.actualizar { p -> p.copy(ajustes = p.ajustes.copy(modoTaller = taller)) }
                    m.preguntar(q)
                    m.chat.value.last().let { mapOf("pregunta" to q, "respuesta" to it.texto, "citas" to it.citas, "herramientas" to it.herramientas) }
                }
            }
            // Una conversación: la segunda pregunta solo se entiende con la primera.
            prueba("hilo", v) { _, m -> m.preguntar("¿Quién es Tomás?"); m.preguntar("¿Y qué esconde?"); m.chat.value.map { it.texto } }
        }
        val mem = File("/proc/self/status").readLines().filter { it.startsWith("VmHWM") || it.startsWith("RssAnon") }.joinToString(" ") { it.replace(Regex("\\s+"), " ") }
        println("[$etiqueta] memoria $mem")
        File(System.getenv("SALIDA")).writeText(Json.stringify(mapOf("etiqueta" to etiqueta, "memoria" to mem, "pruebas" to salida)))
        kotlin.system.exitProcess(0)
    }
}

/** Una novela inventada para medir. En el capítulo 4 hay seis errores a propósito contra las fichas y las reglas. */
object NovelaPrueba {
    fun poner(r: Repositorio) {
        fun campos(vararg c: Pair<String, String>) = listOf(Seccion("Datos", c.map { CampoFicha(it.first, it.second) }))
        fun esc(id: String, t: String, s: String = "") = Escena(id, t, EstadoEscena.BORRADOR, sinopsis = s)
        r.actualizar {
            Proyecto(
                id = "prueba", titulo = "La sal de Nubla", genero = "Fantasía",
                resumen = "En la isla de Nubla, una farera descubre que puede hablar con los muertos y que la muerte de su padre no fue un accidente.",
                capitulos = listOf(
                    Capitulo("c1", "La lámpara", escenas = listOf(esc("n1", "La lámpara"))),
                    Capitulo("c2", "El cartógrafo", escenas = listOf(esc("n2", "El cartógrafo"))),
                    Capitulo("c3", "La primera llamada", escenas = listOf(esc("n3", "La primera llamada"))),
                    Capitulo("c4", "El pozo", escenas = listOf(esc("n4", "El pozo"))),
                ),
                entidades = listOf(
                    Entidad("ines", "Inés", TipoEntidad.PERSONAJE, "Farera de Nubla. Terca, callada, cuida la lámpara desde que murió su padre.", rol = "Protagonista",
                        secciones = campos("Edad" to "34 años", "Ojos" to "Verdes", "Miedos" to "El agua honda")),
                    Entidad("tomas", "Tomás", TipoEntidad.PERSONAJE, "Cartógrafo del continente. Amable, evita hablar de quién le paga.",
                        secciones = campos("Edad" to "41 años", "Aspecto" to "Ciego del ojo izquierdo, usa parche"), rol = "Secundario"),
                    Entidad("berta", "Berta", TipoEntidad.PERSONAJE, "Dueña de la posada del muelle. Lo sabe todo de todos."),
                    Entidad("abel", "Abel", TipoEntidad.PERSONAJE, "Padre de Inés y farero antes que ella."),
                    Entidad("nubla", "Nubla", TipoEntidad.LUGAR, "Isla pequeña y salada, a medio día de barca del continente."),
                    Entidad("cofradia", "Cofradía de la Sal", TipoEntidad.FACCION, "Comerciantes que controlan los barcos de Nubla."),
                    Entidad("llamada", "Llamada", TipoEntidad.SISTEMA, "La forma de hablar con los muertos de la isla.", reglas = listOf(
                        "Solo se puede llamar a un muerto de noche.",
                        "Cada Llamada le cuesta a quien llama un recuerdo, que no vuelve.",
                        "Nadie puede llamar dos veces al mismo muerto.",
                    )),
                ),
                relaciones = listOf(Relacion("r1", "abel", "ines", "Padre o madre de")),
                hechos = listOf(
                    Hecho("h1", "ines", "No sabe nadar", "nunca había aprendido a nadar", "n1", EstadoHecho.CONFIRMADO),
                    Hecho("h2", "ines", "Es zurda", "", "", EstadoHecho.CONFIRMADO),
                    Hecho("h3", "abel", "Murió hace doce años, la noche de la tormenta de San Telmo", "hacía doce años", "n1", EstadoHecho.CONFIRMADO),
                    Hecho("h4", "ines", "Llamó a su padre y él respondió", "", "n3", EstadoHecho.CONFIRMADO),
                ),
                historiaActual = "",
            )
        }
        TEXTOS.forEach { (id, t) -> r.guardarTexto(id, t) }
        r.guardarAhora()
    }

    /** clave, modo Taller, pregunta */
    val PREGUNTAS = listOf(
        Triple("hola", false, "Hola, ¿qué puedes hacer por mí?"),
        Triple("edad", false, "¿Qué edad tiene Inés?"),
        Triple("llave", false, "¿Quién le dio la llave del cuarto norte a Tomás?"),
        Triple("capitulo", false, "¿Qué pasa en el capítulo 2?"),
        Triple("costo", false, "¿Qué perdió Inés al llamar a su padre?"),
        Triple("no-esta", false, "¿Cuántos años tiene Berta?"),
        Triple("resumen", false, "Resume la historia hasta ahora en tres frases."),
        Triple("opinion", false, "¿Qué es lo más flojo del capítulo 3 y por qué?"),
        Triple("mundo-real", false, "¿A qué temperatura funde el hierro?"),
        Triple("seguir", true, "¿Cómo podría seguir la historia después del capítulo 4? Dame tres opciones."),
        Triple("corregir", true, "Corrige este párrafo sin cambiar mi estilo y dime qué cambiaste: «Ines subio las escaleras del faro, habian ciento doce escalones y los contaba siempre. El viento, golpeaba las ventanas. Cuando llegó arriba, se dió cuenta que la lampara estaba apagada y sintió como que alguien habia estado ahí antes que ella.»"),
        Triple("nombres", true, "Dame cinco nombres para la barca de Inés que peguen con este mundo."),
    )

    private val TEXTOS = mapOf(
        "n1" to """
            La lámpara del faro se encendía a las siete, hubiera o no hubiera barcos. Inés subía los ciento doce escalones con la aceitera colgada del brazo y los contaba en voz baja, igual que su padre.
            Hacía doce años que Abel no los contaba. La tormenta de San Telmo se lo había llevado una noche de octubre, y de él quedaban un abrigo, una pipa y la costumbre de hablarle a la lámpara.
            —Hoy no viene nadie —le dijo Inés a la llama.
            La llama tembló. En Nubla todo temblaba en otoño: los vidrios, las barcas, las viejas que rezaban en el muelle.
            Abajo, el agua negra golpeaba las rocas. Inés no miró. Vivía rodeada de mar y nunca había aprendido a nadar; era un secreto que en la isla todos sabían y nadie nombraba.
            Encontró la carta al bajar, metida por debajo de la puerta. No tenía sello ni remitente. Solo una frase, escrita con una letra que conocía mejor que la suya:
            «No apagues la lámpara el jueves».
            Era la letra de su padre. La tinta todavía estaba fresca.
        """,
        "n2" to """
            El cartógrafo llegó el martes en la barca del correo, con un baúl más grande que él y un parche en el ojo izquierdo.
            —Tomás Vela —se presentó en la posada—. Vengo a dibujar la costa.
            Berta lo miró como miraba el pescado antes de comprarlo.
            —La costa ya está dibujada.
            —Está mal dibujada.
            A Berta le gustó la respuesta. Descolgó una llave de hierro y la dejó sobre el mostrador.
            —El cuarto norte. Hace frío, pero se ve el faro. No abra la ventana después de las nueve.
            —¿Por qué?
            —Porque se oyen cosas.
            Tomás subió, cerró con llave y sacó del baúl un mapa que no pensaba enseñarle a nadie. Era un mapa de Nubla, viejo, hecho a mano. En el centro, donde no debía haber nada, alguien había marcado un pozo con tinta roja. Debajo decía: Propiedad de la Cofradía de la Sal.
            Dobló el mapa y lo escondió debajo del colchón. Luego, porque era un hombre curioso y porque le habían pagado para serlo, abrió la ventana a las nueve y cuarto.
            Desde el faro, una mujer hablaba sola.
        """,
        "n3" to """
            El jueves, a medianoche, Inés hizo lo que las viejas decían que no había que hacer. Puso sal en el umbral, apagó todas las velas menos la lámpara y dijo el nombre tres veces.
            —Abel Carranza. Abel Carranza. Abel Carranza.
            No pasó nada. Se sintió ridícula. Iba a barrer la sal cuando la llama se puso azul y la escalera empezó a sonar: alguien subía, despacio, contando los escalones.
            —Ciento doce —dijo la voz de su padre.
            Inés no se dio la vuelta. Las viejas también decían eso.
            —Papá.
            —Has dejado crecer el óxido en la barandilla.
            Ella se rio, o lloró; las dos cosas sonaban igual.
            —¿Quién escribió la carta?
            —No tengo mucho tiempo, hija. Escúchame. No fue la tormenta. —La llama se encogió—. Había un pozo. Yo no tenía que haberlo visto.
            —¿Quién te hizo esto?
            Pero la escalera ya estaba vacía y la lámpara volvía a ser amarilla.
            Inés bajó a la cocina temblando y quiso cantar, como hacía siempre que tenía miedo, la canción con la que su madre la dormía. Abrió la boca. No había nada. Recordaba que la canción existía, recordaba las manos de su madre, pero donde debía estar la música solo quedaba un hueco limpio, como el de un diente.
        """,
        "n4" to """
            Encontraron el pozo un domingo a mediodía, con el sol cayendo a plomo sobre las salinas. Tomás apartó las tablas con el bastón y se asomó con su único ojo bueno.
            —No tiene fondo —dijo.
            —Todo tiene fondo.
            Inés se arrodilló en el borde. La luz le daba en la cara y le volvía casi dorados los ojos color miel. Sacó la libreta y, con la mano derecha, como siempre, copió las marcas talladas en la piedra: una balanza, un pez, una fecha.
            —Es la fecha en que murió mi padre —dijo—. Veinte años ya.
            Tomás no contestó. Tocó el bolsillo donde guardaba el mapa y volvió a dejar la mano quieta.
            —Voy a preguntarle a él —dijo Inés.
            Puso la sal en el borde, allí mismo, bajo el sol del mediodía, y dijo el nombre de Abel tres veces. La voz de su padre subió del pozo clara y cercana, como la primera vez.
            —Vete de aquí, Inés. Ya vienen.
            En la orilla, dos hombres con el sello de la Cofradía empujaban una barca hacia la rompiente. El más alto se llamaba Lázaro Quiroga y llevaba un gancho donde otros llevan la mano. Inés no lo pensó: corrió por las rocas, se tiró al agua y nadó con brazadas largas hasta la barca de Berta, que esperaba amarrada a la boya.
            Tomás se quedó en el pozo, con el mapa en el bolsillo y la verdad atascada en la garganta.
        """,
    ).mapValues { it.value.trimIndent() }

    val CAMINO = """
        Salieron de Puerto Alto al amanecer, a pie, y antes de que cayera la noche habían recorrido los trescientos kilómetros que los separaban de Santa Brígida.
        —Me duelen un poco los pies —admitió Tomás.
        Esa noche la luna llena alumbró la plaza como si fuera de día. A la noche siguiente, con luna nueva, no se veían ni las manos.
        Inés llenó la olla de agua de mar y la puso al fuego hasta que hirvió; la dejó enfriar un minuto y se la bebió de un trago, porque llevaban todo el día sin agua dulce y así, hervida, ya no tenía sal.
    """.trimIndent()

    val APUNTES = """
        cosas de la segunda parte (sin ordenar)

        lázaro quiroga, el cobrador de la cofradía. unos 50, le falta la mano derecha, lleva un gancho. le tiene miedo a los perros. fue amigo de Abel antes de lo del pozo!!
        Santa Brígida = ciudad del continente donde la cofradía tiene la casa madre. canales, huele a brea, el mercado de noche.
        ojo: la Llamada tiene otra regla, si el muerto miente se le apaga la voz. (y sigue valiendo lo de que solo de noche)
        La Balanza: es el sello de la cofradía, una moneda de sal prensada. quien la lleva puede pedir un favor, uno solo.
        Remedios, hermana de Berta, boticaria en Santa Brígida, 58 años, sorda de un oído, sabe quién escribió la carta pero no lo va a decir hasta el final
        el año del Hambre Blanca, 30 años antes de la historia: la sal valió más que el oro y la cofradía compró la isla. 
        pensar mejor el final. a lo mejor inés apaga la lámpara??
        los nublados: así llaman a la gente de la isla cuando sale al continente, es un insulto
    """.trimIndent()
}

/** Otra novela, de otro género, que no se usó para afinar los prompts. Cinco errores en el capítulo 3. */
object OtraNovela {
    fun poner(r: Repositorio) {
        fun campos(vararg c: Pair<String, String>) = listOf(Seccion("Datos", c.map { CampoFicha(it.first, it.second) }))
        r.actualizar { p ->
            Proyecto(
                id = "prueba", titulo = "Turno de noche", genero = "Misterio, fanfic escolar",
                resumen = "Cuatro estudiantes de un internado de Bogotá investigan por qué el reloj de la torre suena trece veces.",
                capitulos = listOf(Capitulo("a", "Trece campanadas", escenas = listOf(Escena("k1", "Trece campanadas"))), Capitulo("b", "La lista", escenas = listOf(Escena("k2", "La lista"))), Capitulo("c", "La torre", escenas = listOf(Escena("k3", "La torre")))),
                entidades = listOf(
                    Entidad("vale", "Valeria", TipoEntidad.PERSONAJE, "Estudiante de once. Impulsiva, colecciona llaves.", secciones = campos("Edad" to "17 años", "Pelo" to "Corto y teñido de azul", "Familia" to "Hija única")),
                    Entidad("samu", "Samuel", TipoEntidad.PERSONAJE, "Compañero de cuarto de Nico. Tartamudea cuando está nervioso.", secciones = campos("Alergias" to "Al maní", "Transporte" to "No sabe manejar")),
                    Entidad("nico", "Nico", TipoEntidad.PERSONAJE, "Novio de Samuel. Toca el chelo.", secciones = campos("Edad" to "18 años")),
                    Entidad("rector", "Rector Pardo", TipoEntidad.PERSONAJE, "Dirige el internado desde hace veinte años."),
                    Entidad("reloj", "El reloj", TipoEntidad.SISTEMA, "El reloj de la torre.", reglas = listOf("Solo suena trece veces los martes.", "Quien oye la campanada trece olvida la última hora.")),
                ),
                relaciones = listOf(Relacion("x", "samu", "nico", "Pareja")),
                hechos = listOf(Hecho("y", "rector", "Perdió el brazo izquierdo en un accidente", "", "k1", EstadoHecho.CONFIRMADO)),
            )
        }
        r.guardarTexto("k1", """
            Era martes y el reloj dio trece campanadas. Valeria las contó acostada, con el celular en la mano, y cuando terminó no supo por qué tenía los zapatos puestos.
            En la cama de al lado había barro. En su bolsillo, una llave que no era de su colección.
            —¿Dónde estuviste? —preguntó Samuel desde la puerta.
            —Dormida —dijo ella.
            —Va-Valeria. Te vi salir hace una hora.
            Por la ventana, el rector Pardo cruzaba el patio con una linterna. Llevaba la manga izquierda vacía, prendida con un gancho al hombro, como siempre.
        """.trimIndent())
        r.guardarTexto("k2", """
            Nico pegó la lista en la pared del cuarto de música, detrás del chelo.
            —Tres noches, tres martes —dijo—. Y nadie se acuerda de nada.
            —Yo sí —dijo Samuel—. Yo tenía los audífonos puestos.
            Valeria sacó la llave y la puso sobre la mesa. Era de bronce y tenía una T grabada.
            —T de torre —dijo Nico.
            —O de trampa —dijo Samuel, y le tomó la mano por debajo de la mesa.
            Decidieron subir el martes siguiente. Samuel llevaría tres pares de audífonos y Valeria, la llave. Nico escribió los tres nombres en la lista y después tachó el suyo: alguien tenía que quedarse a contar las campanadas.
        """.trimIndent())
        r.guardarTexto("k3", """
            El jueves a medianoche el reloj empezó a sonar, y sonó trece veces.
            Valeria subía primero, con el pelo largo y rubio recogido en una trenza para que no se enredara en los engranajes. Detrás iba Samuel, comiéndose un puñado de maní para calmar los nervios.
            —Mi hermana mayor subió una vez —susurró Valeria—. Nunca me contó qué vio.
            La puerta de arriba estaba abierta. El rector Pardo los esperaba junto a la campana, con los dos brazos cruzados sobre el pecho.
            —Llegan tarde —dijo.
            Detrás de él, en la pared, había una lista igual a la de Nico. Tenía cuarenta nombres, y el último, con la tinta fresca, era el de Samuel.
        """.trimIndent())
        r.guardarAhora()
    }

    val APUNTES = """
        ideas sueltas
        - La hermana Lucía: enfermera del internado, 60 y pico, fuma a escondidas, sabe lo de la lista desde 1998
        - el Sótano 3 no sale en los planos. ahí guardan los relojes viejos
        - si alguien escribe su propio nombre en la lista, el reloj lo deja en paz (regla nueva del reloj!!)
        - Los Porteros = ex alumnos que cuidan la torre, usan un prendedor con una T
        - ¿y si el rector también está en la lista?
    """.trimIndent()

    val PREGUNTAS = listOf(
        false to "¿Quién es el novio de Samuel?",
        false to "¿Por qué Samuel no olvidó nada?",
        false to "¿Qué pasa en el capítulo 1?",
        false to "¿Cómo se apellida Valeria?",
        false to "¿Cuántas horas tarda un bus de Bogotá a Medellín?",
        false to "Resume lo que va de la historia.",
        true to "Dame tres ideas para lo que ve Samuel en la lista.",
        true to "¿Me corriges esto? «Nico habia dejado el chelo en el pasillo, y nadie lo vió. Cuando volvio, faltaban dos cuerdas y habían tres notas pegadas en el estuche.»",
    )
}
