package com.saerling.codice.ia

/** Un modelo que Códice sabe bajar. Todos corren sin internet y con licencia Apache 2.0. */
data class ModeloSugerido(
    val nombre: String,
    val archivo: String,
    val url: String,
    val peso: String,
    /** Qué gana y qué cuesta frente a los otros, en una línea. */
    val nota: String,
)

/** Medidos con las tareas reales de la Musa en español: flujo «Comparar modelos de la Musa», rama comparacion-musa. */
object Catalogo {
    val E4B = ModeloSugerido(
        "Gemma 4 E4B", "gemma-4-E4B-it.litertlm",
        "https://huggingface.co/litert-community/gemma-4-E4B-it-litert-lm/resolve/b36a48015f01c40eb6f973fc4dd3b7e67d1f734e/gemma-4-E4B-it.litertlm",
        "3,7 GB", "Entiende y escribe mejor. Tarda más en responder.",
    )
    val E2B = ModeloSugerido(
        "Gemma 4 E2B", "gemma-4-E2B-it.litertlm", GestorModelo.URL_GEMMA4_E2B,
        "2,6 GB", "Más rápido y liviano. Se equivoca más.",
    )
}
