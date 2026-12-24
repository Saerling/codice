package androidx.compose.ui.text.font

import com.saerling.codice.R

/** Font(R.font.x, …) como en Android, leyendo la fuente incluida en la app. */
fun Font(
    resId: Int,
    weight: FontWeight = FontWeight.Normal,
    style: FontStyle = FontStyle.Normal,
    loadingStrategy: FontLoadingStrategy = FontLoadingStrategy.Blocking,
    variationSettings: FontVariation.Settings = FontVariation.Settings(weight, style),
): Font = androidx.compose.ui.text.platform.Font(resource = R.rutas.getValue(resId), weight = weight, style = style, variationSettings = variationSettings)
