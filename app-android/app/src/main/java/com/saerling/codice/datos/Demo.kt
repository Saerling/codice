package com.saerling.codice.datos

/**
 * Proyecto de ejemplo para la primera vez que se abre la app.
 * Usa a Kaelen y el sistema Círculos / Núcleo / Miasma; los textos son de muestra.
 * Ajustes › "Empezar proyecto propio" lo borra.
 */
object Demo {

    fun crear(): Pair<Proyecto, Map<String, String>> {
        val ahora = System.currentTimeMillis()
        val e11 = Escena("e11", "Despertar", EstadoEscena.FINAL, "Kaelen", "Kaelen despierta en un cuerpo de niño y recuerda su vida anterior.", false, 0, ahora)
        val e21 = Escena("e21", "Lo que dicen en la aldea", EstadoEscena.REVISION, "Kaelen", "", false, 0, ahora)
        val e31 = Escena("e31", "El taller", EstadoEscena.BORRADOR, "Kaelen", "", false, 0, ahora)
        val e32 = Escena("e32", "Círculo y Núcleo", EstadoEscena.BORRADOR, "Kaelen", "", false, 0, ahora)
        val e33 = Escena("e33", "Lo que no dijo", EstadoEscena.IDEA, "Kaelen", "Kaelen esconde lo que sintió.", false, 0, ahora)

        val textos = mapOf(
            "e11" to """
                Lo primero que entendió fue que las manos no eran suyas. Eran pequeñas, tibias, con las uñas sucias de tierra.
                Lo segundo fue que recordaba todo: el otro mundo, el otro nombre, la otra muerte.
                Se quedó quieto mucho rato, contando las vigas del techo. Doce. Siempre había contado cosas cuando no sabía qué hacer.
                —Kaelen, a comer —llamó una voz desde la cocina.
                Kaelen. Así que ahora se llamaba así.
            """.trimIndent(),
            "e21" to """
                En la aldea nadie hablaba del Miasma en voz alta. Lo llamaban la niebla que apaga el maná, y bajaban la voz al decirlo, como si pudiera oírlos.
                Kaelen, con cinco años y las orejas siempre atentas, juntaba los rumores igual que otros niños juntaban piedras.
                —Dicen que donde pasa, no vuelve a crecer nada —susurró el hijo del molinero.
                Kaelen no respondió. Pensaba en otra cosa: si existía algo que apagaba el maná, el maná tenía reglas. Y lo que tiene reglas se puede entender.
            """.trimIndent(),
            "e31" to """
                El taller de Ilse olía a hierro y a cera vieja. Ella no quiso enseñarle nada el primer día, ni el segundo.
                Al tercero le dio una tiza y una piedra lisa.
                —Si vas a quedarte, barre. Si barres bien, te enseño un trazo.
                Kaelen barrió como nunca había barrido en ninguna de sus dos vidas.
            """.trimIndent(),
            "e32" to """
                Kaelen trazó el primer círculo con la punta del dedo, como quien copia una letra que todavía no entiende. Entonces la runa se encendió: apenas un hilo de luz azul.
                —No lo empujes —dijo Ilse—. El Círculo no se fuerza. Se ordena.
                Él asintió sin escucharla. Llevaba una década estudiando runas, y algo en el patrón le resultaba extrañamente familiar.
                Entonces sintió el tirón bajo el esternón. Lentamente, la luz se volvió más densa. Ilse dejó de limpiar el yunque y lo miró como se mira algo que no debería estar ahí.
                —¿Qué hiciste? —preguntó.
            """.trimIndent(),
            "e33" to "",
        )

        fun conPalabras(e: Escena) = e.copy(palabras = com.saerling.codice.util.Texto.contarPalabras(textos[e.id].orEmpty()))

        val kaelen = Entidad("kaelen", "Kaelen", TipoEntidad.PERSONAJE, "Protagonista. Reencarnado, de mente analítica y estratégica.", listOf("el niño"))
        val circulos = Entidad(
            "circulos", "Círculos", TipoEntidad.SISTEMA, "Gestión externa del maná.",
            reglas = listOf("Hechizos clásicos que se trazan con runas y sigilos."),
        )
        val nucleo = Entidad(
            "nucleo", "Núcleo", TipoEntidad.SISTEMA, "Gestión interna del maná.",
            reglas = listOf("Se cultiva por dentro, al estilo Murim."),
        )
        val miasma = Entidad(
            "miasma", "Miasma", TipoEntidad.SISTEMA, "Anti-maná.",
            alias = listOf("Anti-maná", "la niebla que apaga el maná"),
            reglas = listOf("Energía con carga inversa."),
        )

        val p = Proyecto(
            id = "ejemplo",
            titulo = "Kaelen",
            genero = "Fantasía medieval",
            resumen = "Un niño reencarnado, de mente analítica, descubre un sistema de magia dual: los Círculos (externos) y el Núcleo (interno), en un mundo marcado por guerras, bestias mágicas y el Miasma.",
            ejemplo = true,
            ultimaEscenaId = "e32",
            capitulos = listOf(
                Capitulo("c1", "Despertar", "Parte I · Infancia", listOf(conPalabras(e11))),
                Capitulo("c2", "Lo que dicen en la aldea", "Parte I · Infancia", listOf(conPalabras(e21))),
                Capitulo("c3", "La primera runa", "Parte I · Infancia", listOf(conPalabras(e31), conPalabras(e32), e33)),
                Capitulo("c4", "Miasma", "Parte I · Infancia"),
            ),
            entidades = listOf(kaelen, circulos, nucleo, miasma),
            hechos = listOf(
                Hecho("h1", "kaelen", "Recuerda su vida anterior", "recordaba todo: el otro mundo, el otro nombre, la otra muerte", "e11", EstadoHecho.CONFIRMADO, false),
                Hecho("h2", "kaelen", "Tiene 6 años cuando prueba la magia por primera vez", "", "e32", EstadoHecho.CONFIRMADO, false),
                Hecho("h3", "miasma", "Tiene carga inversa", "", "", EstadoHecho.CONFIRMADO, false),
            ),
            eventos = listOf(
                Evento("v1", "Muere y renace", "Vida anterior", 1.0, "e11"),
                Evento("v2", "Oye hablar del Miasma", "Año 5", 2.0, "e21"),
                Evento("v3", "Primer Círculo; el Núcleo responde", "Año 6", 3.0, "e32"),
            ),
        )
        return p to textos
    }
}
