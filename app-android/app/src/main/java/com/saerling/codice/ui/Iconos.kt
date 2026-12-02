package com.saerling.codice.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** Iconos de línea propios (los mismos trazos del diseño), sin depender de material-icons. */
object Iconos {
    private fun c(cx: Float, cy: Float, r: Float) = "M${cx - r},${cy}a$r,$r 0 1,0 ${2 * r},0a$r,$r 0 1,0 ${-2 * r},0"

    private fun icono(nombre: String, vararg trazos: String): ImageVector =
        ImageVector.Builder(name = nombre, defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
            .apply {
                trazos.forEach { d ->
                    addPath(
                        pathData = addPathNodes(d),
                        fill = null,
                        stroke = SolidColor(Color.Black),
                        strokeLineWidth = 1.7f,
                        strokeLineCap = StrokeCap.Round,
                        strokeLineJoin = StrokeJoin.Round,
                    )
                }
            }.build()

    val inicio = icono("inicio", "M4 11l8-7 8 7v8a1 1 0 0 1-1 1h-4v-6h-6v6H5a1 1 0 0 1-1-1z")
    val libro = icono("libro", "M5 5.5A2.5 2.5 0 0 1 7.5 3H19v14H7.5A2.5 2.5 0 0 0 5 19.5z", "M5 19.5A2.5 2.5 0 0 0 7.5 22H19v-5", "M9 7.5h6")
    val pluma = icono("pluma", "M15.5 4.5l4 4L9 19l-5 1 1-5z", "M13.5 6.5l4 4")
    val mundo = icono("mundo", c(12f, 12f, 8.5f), "M3.5 12h17M12 3.5c2.6 2.3 3.6 5.2 3.6 8.5s-1 6.2-3.6 8.5c-2.6-2.3-3.6-5.2-3.6-8.5s1-6.2 3.6-8.5z")
    val chispa = icono("chispa", "M11 3c.6 4.3 2.7 6.4 7 7-4.3.6-6.4 2.7-7 7-.6-4.3-2.7-6.4-7-7 4.3-.6 6.4-2.7 7-7z", "M18.5 15c.25 1.5.9 2.2 2.5 2.5-1.6.3-2.25 1-2.5 2.5-.25-1.5-.9-2.2-2.5-2.5 1.6-.3 2.25-1 2.5-2.5z")
    val buscar = icono("buscar", c(11f, 11f, 6.5f), "M20 20l-4.3-4.3")
    val atras = icono("atras", "M15 5l-7 7 7 7")
    val derecha = icono("derecha", "M9 5l7 7-7 7")
    val abajo = icono("abajo", "M6 9l6 6 6-6")
    val arriba = icono("arriba", "M6 15l6-6 6 6")
    val mas = icono("mas", "M12 5v14M5 12h14")
    val puntos = icono("puntos", c(5.5f, 12f, 1.1f), c(12f, 12f, 1.1f), c(18.5f, 12f, 1.1f))
    val ok = icono("ok", "M5 12.5l4.5 4.5L19 7.5")
    val alerta = icono("alerta", "M12 4l9 16H3z", "M12 10v4M12 17.2v.1")
    val microfono = icono("micro", "M9 6a3 3 0 0 1 6 0v5a3 3 0 0 1-6 0z", "M5.5 11a6.5 6.5 0 0 0 13 0M12 17.5V21")
    val enviar = icono("enviar", "M12 19V5M6 11l6-6 6 6")
    val llama = icono("llama", "M12 3c.8 3.2 5 5 5 10a5 5 0 0 1-10 0c0-2.3 1.2-3.8 2.4-4.8.1 1.8.9 3 2.1 3.3-.3-3.2-.4-5.6.5-8.5z")
    val reloj = icono("reloj", c(12f, 12f, 8.5f), "M12 7.5V12l3 2")
    val foco = icono("foco", "M4 8.5V5.5A1.5 1.5 0 0 1 5.5 4h3M15.5 4h3A1.5 1.5 0 0 1 20 5.5v3M20 15.5v3a1.5 1.5 0 0 1-1.5 1.5h-3M8.5 20h-3A1.5 1.5 0 0 1 4 18.5v-3", c(12f, 12f, 2.5f))
    val persona = icono("persona", c(12f, 8f, 3.8f), "M4.5 20c1.4-3.7 4.2-5.6 7.5-5.6s6.1 1.9 7.5 5.6")
    val lugar = icono("lugar", "M12 21s-6.5-5.6-6.5-11a6.5 6.5 0 0 1 13 0c0 5.4-6.5 11-6.5 11z", c(12f, 10f, 2.2f))
    val capas = icono("capas", "M12 4l8.5 4.2L12 12.4 3.5 8.2z", "M3.5 12.2l8.5 4.2 8.5-4.2M3.5 16.2l8.5 4.2 8.5-4.2")
    val bandera = icono("bandera", "M6 21V4M6 4.5h11l-2.2 4 2.2 4H6")
    val gema = icono("gema", "M7 4.5h10l3.8 4.6L12 20 3.2 9.1z", "M3.2 9.1h17.6M12 20L8.8 9.1 12 4.5l3.2 4.6z")
    val lineas = icono("lineas", "M5 6.5h14M5 10.5h14M5 14.5h9M5 18.5h6")
    val tiempo = icono("tiempo", "M12 3v18", c(12f, 7.5f, 2f), c(12f, 16f, 2f), "M14 7.5h5.5M4.5 16H10")
    val nota = icono("nota", "M6 3.5h8.5L19 8v12.5H6z", "M14 3.5V8.5h5M9 13h7M9 16.5h5")
    val chip = icono("chip", "M9 7h6a2 2 0 0 1 2 2v6a2 2 0 0 1-2 2H9a2 2 0 0 1-2-2V9a2 2 0 0 1 2-2z", "M10 3.5v3M14 3.5v3M10 17.5v3M14 17.5v3M3.5 10h3M3.5 14h3M17.5 10h3M17.5 14h3")
    val candado = icono("candado", "M7.5 10.5h9a2.5 2.5 0 0 1 2.5 2.5v5a2.5 2.5 0 0 1-2.5 2.5h-9A2.5 2.5 0 0 1 5 18v-5a2.5 2.5 0 0 1 2.5-2.5z", "M8.5 10.5V8a3.5 3.5 0 0 1 7 0v2.5")
    val campana = icono("campana", "M6 16.5V11a6 6 0 0 1 12 0v5.5l1.5 1.5h-15z", "M10 20.5a2 2 0 0 0 4 0")
    val pulso = icono("pulso", "M3 12h4l2.5-6 5 12 2.5-6h4")
    val hilo = icono("hilo", "M6 4v6a4 4 0 0 0 4 4h8", "M15 11l3 3-3 3", c(6f, 19f, 1.6f))
    val ojo = icono("ojo", "M2.5 12S6 5.5 12 5.5 21.5 12 21.5 12 18 18.5 12 18.5 2.5 12 2.5 12z", c(12f, 12f, 2.8f))
    val cita = icono("cita", "M5 18v-4.5C5 9.5 7 7 10 6M14 18v-4.5c0-4 2-6.5 5-7.5", "M5 13.5h4V18H5zM14 13.5h4V18h-4z")
    val ajustes = icono("ajustes", c(12f, 12f, 3f), "M12 2.5v3M12 18.5v3M2.5 12h3M18.5 12h3M5.3 5.3l2.1 2.1M16.6 16.6l2.1 2.1M18.7 5.3l-2.1 2.1M7.4 16.6l-2.1 2.1")
    val nube = icono("nube", "M7 18.5a4.5 4.5 0 0 1-.5-9 6 6 0 0 1 11.5 1.5 3.75 3.75 0 0 1-.5 7.5z")
    val basura = icono("basura", "M4.5 6.5h15M9.5 6.5V4.5h5v2M6.5 6.5l1 13h9l1-13")
    val ciencia = icono("ciencia", "M9.5 3.5h5M10 3.5v6L4.8 18.2A1.5 1.5 0 0 0 6.1 20.5h11.8a1.5 1.5 0 0 0 1.3-2.3L14 9.5v-6", "M7.2 14.5h9.6")
    val exportar = icono("exportar", "M12 15V3.5M7.5 8L12 3.5 16.5 8", "M5 13v5.5A1.5 1.5 0 0 0 6.5 20h11a1.5 1.5 0 0 0 1.5-1.5V13")
}
