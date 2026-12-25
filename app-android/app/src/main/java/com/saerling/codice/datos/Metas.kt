package com.saerling.codice.datos

import java.time.LocalDate

/** Cuánto toca al día para llegar a una fecha, y cuándo se termina al ritmo de ahora. */
data class PlanMeta(
    val faltan: Int,
    /** Días de escritura que quedan, hoy incluido. */
    val dias: Int,
    val porDia: Int,
    /** Palabras al día de las últimas dos semanas. */
    val ritmo: Int,
    /** Cuándo acabas a ese ritmo; null si no hay ritmo todavía o faltan más de diez años. */
    val fin: LocalDate?,
) {
    companion object {
        /** [descanso]: días de la semana en que no se escribe (1 = lunes … 7 = domingo). */
        fun de(p: Proyecto, hoy: LocalDate = LocalDate.now()): PlanMeta? {
            val limite = runCatching { LocalDate.parse(p.ajustes.fechaLimite) }.getOrNull() ?: return null
            val descanso = p.ajustes.descanso
            fun escribe(d: LocalDate) = d.dayOfWeek.value !in descanso || descanso.size >= 7
            // Lo de hoy ya cuenta en el total: la cuota se calcula sobre lo que faltaba al empezar el día.
            val faltan = (p.ajustes.metaProyecto - p.palabrasTotales).coerceAtLeast(0)
            var dias = 0
            var d = hoy
            while (!d.isAfter(limite) && dias < 5000) { if (escribe(d)) dias++; d = d.plusDays(1) }
            val deHoy = if (escribe(hoy)) p.palabrasHoy(hoy).coerceAtLeast(0) else 0
            val porDia = if (dias == 0 || faltan == 0) 0 else (faltan + deHoy + dias - 1) / dias
            val primero = p.palabrasPorDia.filterValues { it > 0 }.keys.minOrNull()?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            val ventana = if (primero == null) 0 else minOf(14L, java.time.temporal.ChronoUnit.DAYS.between(primero, hoy) + 1).coerceAtLeast(1).toInt()
            val ritmo = if (ventana == 0) 0 else (0 until ventana).sumOf { p.palabrasPorDia[hoy.minusDays(it.toLong()).toString()] ?: 0 }.coerceAtLeast(0) / ventana
            val fin = if (faltan == 0) hoy else if (ritmo <= 0) null else ((faltan + ritmo - 1) / ritmo).takeIf { it < 3650 }?.let { hoy.plusDays(it.toLong()) }
            return PlanMeta(faltan, dias, porDia, ritmo, fin)
        }
    }
}
