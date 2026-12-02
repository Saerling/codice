package com.saerling.codice.ia

import com.saerling.codice.util.Texto

/**
 * Herramienta "viaje": comprueba si un desplazamiento es verosímil en un
 * mundo preindustrial. Son aproximaciones generales (no reglas de tu mundo):
 * si en tu historia hay magia o criaturas, la Musa lo debe tener en cuenta.
 */
object Realismo {

    data class Medio(val clave: String, val nombre: String, val kmDiaMin: Double, val kmDiaMax: Double, val nota: String)

    val MEDIOS = listOf(
        Medio("a pie", "a pie", 20.0, 35.0, "persona sana con poca carga, 6–8 horas de marcha"),
        Medio("ejercito", "ejército a pie", 15.0, 25.0, "tropas con bagaje y carros"),
        Medio("caballo", "a caballo", 35.0, 60.0, "varios días seguidos; el caballo necesita descanso y forraje"),
        Medio("galope", "galope sostenido", 60.0, 100.0, "solo uno o dos días; agota o mata al caballo"),
        Medio("relevos", "caballos de posta (relevos)", 100.0, 250.0, "mensajeros cambiando de caballo en postas"),
        Medio("carreta", "carreta o carro de bueyes", 15.0, 30.0, "por camino; mucho menos en barro o montaña"),
        Medio("carruaje", "carruaje", 40.0, 80.0, "camino bueno y cambio de caballos"),
        Medio("barco de vela", "barco de vela", 80.0, 250.0, "muy dependiente del viento y la corriente"),
        Medio("remo", "barca de remos / río abajo", 30.0, 80.0, "río abajo es más rápido que río arriba"),
    )

    fun medio(nombre: String): Medio? {
        val n = Texto.normalizar(nombre)
        // De lo más específico a lo más general ("caballos de posta" no es "caballo").
        return when {
            n.contains("posta") || n.contains("relevo") || n.contains("mensaj") -> MEDIOS[4]
            n.contains("galop") -> MEDIOS[3]
            n.contains("ejerc") || n.contains("tropa") -> MEDIOS[1]
            n.contains("buey") || n.contains("carreta") || n.contains("carro") -> MEDIOS[5]
            n.contains("carruaj") || n.contains("diligencia") || n.contains("coche") -> MEDIOS[6]
            n.contains("remo") || n.contains("barca") || n.contains("rio") -> MEDIOS[8]
            n.contains("vela") || n.contains("barco") || n.contains("nave") || n.contains("galeon") -> MEDIOS[7]
            n.contains("caball") || n.contains("jinete") || n.contains("montad") -> MEDIOS[2]
            n.contains("pie") || n.contains("camin") || n.contains("march") -> MEDIOS[0]
            else -> null
        }
    }

    /** Redondeo a un decimal (el mismo que usa el pipeline de entrenamiento). */
    private fun r1(x: Double): Double = Math.round(x * 10) / 10.0

    /** Devuelve un veredicto en texto para pasarlo al modelo. */
    fun evaluar(km: Double, dias: Double, medio: String): String {
        val m = medio(medio)
            ?: return "Medio desconocido: '$medio'. Medios conocidos: ${MEDIOS.joinToString { it.nombre }}."
        if (km <= 0 || dias <= 0) return "Datos no válidos (km=$km, días=$dias)."
        val ritmo = km / dias
        val minDias = km / m.kmDiaMax
        val maxDias = km / m.kmDiaMin
        val veredicto = when {
            ritmo > m.kmDiaMax * 1.5 -> "INVEROSÍMIL: demasiado rápido"
            ritmo > m.kmDiaMax -> "DUDOSO: más rápido de lo habitual"
            ritmo < m.kmDiaMin * 0.5 -> "LENTO: posible si hay paradas, mal tiempo o terreno difícil"
            else -> "VEROSÍMIL"
        }
        return "$veredicto. ${Calculadora.formatear(km)} km en ${Calculadora.formatear(dias)} días = " +
            "${Calculadora.formatear(r1(ritmo))} km/día ${m.nombre}. Lo habitual: ${Calculadora.formatear(m.kmDiaMin)}–" +
            "${Calculadora.formatear(m.kmDiaMax)} km/día (${m.nota}), o sea entre " +
            "${Calculadora.formatear(r1(minDias))} y ${Calculadora.formatear(r1(maxDias))} días para esa distancia."
    }
}
