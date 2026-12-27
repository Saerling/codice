# Códice — estado real del proyecto

*Actualizado: 24 de diciembre de 2026*

## Resumen en una línea

La **app ya compila y se publica sola** como APK. La **Musa funciona con el modelo base** (Gemma 4 E2B, que la app descarga). El **modelo especializado todavía no existe**: el pipeline para entrenarlo está escrito y probado en modo simulado, pero nadie lo ha corrido en una GPU.

## Línea de tiempo

| Paso | Estado |
|---|---|
| 1. Idea y referencias (dos videos: app de escritura con comunidad y Cosmia) | ✅ |
| 2. Diseño v0.1 (mockup y capturas) | ✅ |
| 3. App Android completa (Kotlin + Compose) | ✅ en `app-android/` |
| 4. Compilación en GitHub Actions | ✅ los builds pasan |
| 5. Releases automáticos + actualizador dentro de la app | ✅ cada push a `main` publica `v0.1.<n>` |
| 6. Diseño v0.2 (tendencias 2026) en el mockup y en el código | ✅ ver `diseno/` |
| 6b. Diseño «una sola luz»: signo, portada y la misma luz en toda la app | ✅ ver abajo |
| 7. Probar la app en el A57 y la tablet | ⏳ te toca: instala el último Release |
| 8. Entrenar la Musa especializada en Kaggle | ⏳ no se ha hecho |
| 9. Importar el modelo entrenado en la app y comparar | ⏳ |

## Qué pasó con los modelos

Hay **dos modelos distintos**. Conviene no confundirlos:

### 1. El modelo base: Gemma 4 E2B (ya usable)

- No viene dentro del APK, porque pesa unos 2,6 GB.
- La app lo descarga desde *Musa › Modelo* y lo corre con LiteRT-LM. Ahí mismo está **Gemma 4 E4B** (3,7 GB), que acierta más y es el recomendado en el PC.
- Con él ya funcionan todas las funciones de la Musa: revisar escena, lector beta, lógica y ciencia, y el chat.
- Es un modelo general: entiende español y razona, pero nadie lo ajustó para tus tareas. Puede fallar el formato JSON o dar avisos flojos. Si el JSON viene mal escrito, la app lo lee igual (`Json.deModelo`); si no hay por dónde, reintenta una vez.

### 2. La Musa especializada (pendiente)

- Es Gemma 4 E2B ajustado con LoRA para las tareas exactas de la app.
- El código para crearla está en `entrenamiento/` y se corrió **solo en modo simulado**, para comprobar que el pipeline funciona de punta a punta.
- **No se entrenó** porque eso necesita una GPU y aquí no hay ninguna. Se hace en Kaggle (gratis) con `entrenamiento/kaggle_musa.ipynb`:
  1. Corpus: libros en español de dominio público + tu novela.
  2. Un modelo maestro más grande etiqueta escenas (3–5 h para 300 escenas).
  3. Se fabrican contradicciones, dudas y huecos de reglas de magia con respuesta conocida.
  4. Se añaden lógica y ciencia (viajes, cuentas, física, Wikipedia) y repaso general.
  5. LoRA (1–2 h), evaluación contra el modelo base y exportación a `.litertlm`.
  6. Lo importas en la app con *Musa › Modelo › Importar mi modelo*.
- **Por qué no Wattpad, Inkitt ni AO3**: ver `entrenamiento/FUENTES.md`.

### ¿Aprende de internet?

No se entrena sola. Hace tres cosas distintas:

- **Recuerda tu libro**: hechos canónicos y fichas.
- **Consulta Wikipedia en vivo** si lo activas.
- **Mejora** cuando vuelves a correr el pipeline con más textos.

## El diseño de hoy: una sola luz (24 de diciembre de 2026)

Códice ya usa la filosofía de diseño de tus demás apps. Reemplaza al diseño v0.2, que queda más abajo como historia.

- **La luz:** «Luz de vela sobre pergamino», quieta detrás de todas las pantallas. Es un solo mapa (`res/drawable-nodpi/luz_mapa.webp`) que cada tema tiñe con sus tonos, así que los 12 temas de antes siguen y también la llevan. El tema por defecto, «Luz de vela», cambia con el modo oscuro del teléfono.
- **La forma:** «Todo sobre la luz». Las tarjetas son papel mate que la deja pasar.
- **El signo:** «Una hoja, cuatro veces». En reposo son cuatro hojas; cuando pasa algo se juntan en un libro y abre los ojos. También es la Musa. Sale en el ícono, la portada y la bienvenida.
- **La portada:** al abrir, el signo y una sola cosa (tus palabras de hoy, tu racha o lo que te dejó la Musa). Se desliza hacia arriba y está el Escritorio de siempre.
- **La letra:** Instrument Serif en títulos y números grandes, Geist en lo demás. El manuscrito sigue en la que escojas.
- **Las piezas:** barra flotante que dice la pestaña elegida, botón aparte para escribir, título que se pliega al bajar, y el menú de la Musa crece desde su botón en vez de subir como hoja.
- **Se lee:** toda letra de todos los temas tiene un contraste de 4,5 o más sobre el punto más difícil de la luz. Lo comprueba una prueba (`CapturasTest.contraste`).

**Ver la app sin instalarla:** un commit con `[capturas]` en el mensaje dibuja todas las pantallas en Actions y las deja en la rama [`capturas`](https://github.com/Saerling/codice/tree/capturas). Con `[sin publicar]`, compila sin sacar una versión.

## Qué cambió en el diseño (v0.2, reemplazado)

Basado en lo que se repite en las publicaciones de tendencias de 2026, filtrado por tus gustos (Nord, macOS, minimal, nada de neón):

| Tendencia | Cómo se aplicó |
|---|---|
| Diseño editorial / tipografía protagonista | Títulos en Literata (serif); antetítulos en versalitas espaciadas; capitular en el mockup del editor |
| Modo oscuro primero, profundidad por tono y no por sombra | Las tarjetas y el dock tienen un filo de luz arriba que se apaga hacia abajo, en lugar de sombras |
| Vidrio solo donde ayuda (dock, hojas), lectura siempre opaca | Dock más translúcido; el texto del editor nunca va sobre vidrio |
| Hojas inferiores y acciones al alcance del pulgar | Las acciones de la Musa ahora suben en una hoja desde abajo, no en un menú arriba |
| Textura natural / materiales (calma) | Grano de papel casi invisible detrás del editor |
| Interfaz adaptativa | El Escritorio muestra una pista que cambia según tu día: racha, palabras que faltan, meta cumplida |
| Movimiento con propósito | El orbe solo late cuando la Musa trabaja; la hoja entra deslizándose |
| Ancho de lectura | En tablet el texto no pasa de ~640 dp (unos 65 caracteres por línea) |

Las imágenes están en `diseno/capturas/` (`00-resumen.png` reúne todo) y el mockup interactivo en `diseno/mockup.html`.

## Qué falta (en orden)

1. **Instalar y probar** el último Release en el A57: descargar el modelo, revisar la escena «Círculo y Núcleo» y ver si aparece la duda sobre «una década».
2. **Entrenar la Musa v1** en Kaggle con tu novela y comparar con el modelo base.
3. Vista **tablet de tres paneles** (diseñada, falta programarla).
4. **EmbeddingGemma** para buscar por significado.
5. Exportar a **EPUB, DOCX y PDF**.
6. **Mapa de relaciones** y **comparador de alturas**.
7. **Comunidad** (fase 4).
