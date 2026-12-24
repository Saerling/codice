package com.saerling.codice

import com.saerling.codice.datos.*
import java.time.LocalDate

/** Un proyecto inventado con algo de todo, para que las capturas enseñen cada pieza. */
object Muestra {
    private fun dias(): Map<String, Int> {
        val hoy = LocalDate.now()
        val azar = java.util.Random(4)
        return (0..120).filter { it < 9 || azar.nextInt(3) > 0 }.associate { hoy.minusDays(it.toLong()).toString() to if (it == 0) 412 else 120 + azar.nextInt(1100) }
    }

    fun llenar(app: CodiceApp) {
        app.almacen.cifrador = null
        app.preferencias.cambiar { it.copy(bienvenidaVista = true, cifrado = false) }
        val r = app.repo
        r.actualizar { p ->
            val h = p.historia?.id.orEmpty()
            val ilse = Entidad("ilse", "Ilse", TipoEntidad.PERSONAJE, "Herrera y maestra de runas. Habla poco y mira mucho.", listOf("la herrera"), rol = "Mentor", estatura = 171.0)
            val maren = Entidad("maren", "Maren", TipoEntidad.PERSONAJE, "Madre de Kaelen. Sabe más de lo que dice.", rol = "Secundario", estatura = 165.0)
            val tobias = Entidad("tobias", "Tobías", TipoEntidad.PERSONAJE, "Hijo del molinero. Colecciona rumores.", rol = "Rival", estatura = 128.0)
            val aldea = Entidad("aldea", "Valdehierro", TipoEntidad.LUGAR, "Aldea de herreros al borde del bosque.")
            val yunque = Entidad("yunque", "El yunque frío", TipoEntidad.OBJETO, "Nunca se calienta.", propuesta = true, origen = "e32")
            val gremio = Entidad("gremio", "Gremio de trazadores", TipoEntidad.FACCION, "Guardan los Círculos antiguos.")
            p.copy(
                genero = "Fantasía", autor = "Juan", palabrasPorDia = dias(), ultimaEscenaId = "e32",
                historias = p.historias + Historia("au1", "Kaelen en la ciudad", true),
                entidades = p.entidades.map {
                    if (it.id == "kaelen") it.copy(rol = "Protagonista", estatura = 118.0, secciones = listOf(
                        Seccion("Apariencia", listOf(CampoFicha("Ojos", "Grises"), CampoFicha("Cabello", "Negro, siempre largo"))),
                        Seccion("Carácter", listOf(CampoFicha("Quiere", "Entender las reglas del maná"), CampoFicha("Teme", "Olvidar quién fue"))),
                    )) else it
                } + listOf(ilse, maren, tobias, aldea, gremio, yunque),
                relaciones = listOf(
                    Relacion("r1", "ilse", "kaelen", "Mentor de"), Relacion("r2", "maren", "kaelen", "Padre o madre de"),
                    Relacion("r3", "kaelen", "tobias", "Rivales"), Relacion("r4", "ilse", "maren", "Pareja"),
                ),
                avisos = listOf(
                    Aviso("a1", TipoAviso.DUDA, "e32", "Dice que lleva una década estudiando runas, pero tiene 6 años.", "¿Habla de su vida anterior?", listOf("E1.1"), "Tiene 6 años cuando prueba la magia por primera vez"),
                    Aviso("a2", TipoAviso.LECTOR, "e32", "La reacción de Ilse llega rápido; quizá falte un silencio antes."),
                ),
                retos = listOf(Reto("t1", "20 000 palabras en diciembre", LocalDate.now().withDayOfMonth(1).toString(), LocalDate.now().withDayOfMonth(1).plusMonths(1).minusDays(1).toString(), 20000, true)),
                hechos = p.hechos + Hecho("h9", "kaelen", "Cuenta cosas cuando no sabe qué hacer", "Siempre había contado cosas", "e11"),
                papelera = listOf(ElementoPapelera("b1", "escena", "El sueño del río", emptyMap(), System.currentTimeMillis() - 3 * 86_400_000L)),
                historiaActual = h,
            )
        }
        r.guardarVersion("e32", "antes de reescribir el final")
        r.guardarAhora()
    }
}
