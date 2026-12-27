# Códice — funciones

> Nombre provisional. "Códice" es la app; **Musa** es el modelo que corre dentro.

App para escritores de novela (sobre todo fantasía y ciencia ficción, donde el mundo pesa tanto como la trama). Toma lo mejor de las dos apps de tus videos (la app de escritura con comunidad y Cosmia Studio) y añade lo que ninguna de las dos tiene: **un modelo local que lee todo tu proyecto y trabaja en cada módulo**.

Etiquetas de fase: **[MVP]** primera versión usable · **[v1]** segunda ola · **[v2]** más adelante. Lo que ya está programado en la v0.1 aparece en `ROADMAP.md`.

---

## Principio de diseño: la Musa lee, tú escribes

En los videos se nota una tensión real: Cosmia se vende literalmente como "sin IA generativa", porque muchos escritores rechazan que una IA les escriba el libro. Por eso la Musa tiene tres niveles, configurables por proyecto:

| Nivel | Qué hace | IA |
|---|---|---|
| **0 · Herramientas** | Contadores, marcas de estilo, estadísticas, exportación | No (código normal, instantáneo) |
| **1 · Lector** (por defecto) | Lee, resume, detecta contradicciones, responde preguntas sobre tu mundo, da reacciones de lector beta. **Nunca inserta prosa.** | Sí, solo análisis |
| **2 · Taller** (opcional) | Lluvia de ideas, nombres, alternativas de frase, sinopsis y cartas a editoriales | Sí, generativa y siempre marcada |

Extra que se vuelve argumento de venta: **registro de autoría**. Como nada entra al texto sin que lo aceptes, la app puede certificar al exportar qué porcentaje del manuscrito es 100 % tuyo.

---

## 1. Escritorio (inicio)

- **[MVP]** Proyecto actual con portada, progreso total (palabras / meta) y botón "Continuar donde quedaste".
- **[MVP]** Meta del día con anillo de progreso y racha de días.
- **[v1]** Tarjeta "Mientras no escribías": lo que la Musa analizó en segundo plano (avisos de continuidad, entidades nuevas, resúmenes listos).
- **[v1]** Varios proyectos, con portadas y estado.

## 2. Manuscrito (estructura)

- **[MVP]** Partes › capítulos › escenas, con conteo de palabras en cada nivel.
- **[MVP]** Reordenar arrastrando (escenas entre capítulos también).
- **[MVP]** Estado por escena: idea · borrador · revisión · final.
- **[v1]** Vista tablero (tarjetas de corcho) y vista esquema.
- **[v1]** POV por escena (color) y filtro por personaje.
- **[v1]** Instantáneas: guardar versiones de una escena y compararlas.
- 🤖 **Musa:** sinopsis automática de cada escena para el tablero; detección de hilos abiertos (promesas y subtramas sin cerrar); mapa de POV y de ritmo por capítulo.

## 3. Editor

- **[MVP]** Escritura sin distracciones: modo foco, modo máquina de escribir, tipografía serif, temas Nord oscuro / claro / papel.
- **[MVP]** Contador en vivo (escena, capítulo, hoy) y barra de meta diaria arriba.
- **[MVP]** Marcas de estilo (sin IA, instantáneas): repeticiones cercanas, adverbios en *-mente*, muletillas (lista editable), frases muy largas, rayas de diálogo mal puestas.
- **[MVP]** Enlaces al mundo: escribes `@Kaelen` y queda vinculado a su ficha.
- **[v1]** Notas al margen y comentarios.
- **[v1]** Dictado por voz local (Gemma 4 entiende audio).
- **[v2]** Escritura a mano en tablet con lápiz, reutilizando el motor de tinta y reconocimiento de ArsNova.
- 🤖 **Musa:** avisos de continuidad en línea ("aquí Kaelen tiene 6 años, pero…"); "¿por qué?" sobre una marca de estilo; lector beta por escena (dónde se aburriría un lector, qué no quedó claro, qué preguntas se haría); análisis de "mostrar vs. contar"; **lógica y ciencia** (tiempos de viaje, física, cuentas) con herramientas.

## 4. Mundo (la biblia de tu historia)

- **[MVP]** Fichas: personajes, lugares, facciones, objetos, glosario.
- **[MVP]** **Sistemas** (de magia, tecnología, política) con reglas numeradas. Pensado para cosas como Círculos / Núcleo / Miasma.
- **[v1]** Línea de tiempo con eventos enlazados a escenas y saltos temporales ("seis años después").
- **[v1]** Mapa de relaciones (grafo de personajes, como el de Cosmia).
- **[v1]** Comparador de alturas (siluetas a escala, también de Cosmia).
- **[v2]** Mapas: imagen con pines enlazados a lugares.
- 🤖 **Musa:** detecta personajes, lugares y objetos nuevos al escribir y te propone el borrador de la ficha; mantiene **hechos canónicos** por entidad (edad, color de ojos, quién sabe qué) citando la escena de origen; revisa que las escenas respeten las reglas de tus sistemas de magia; arma la línea de tiempo a partir del texto; búsqueda semántica ("la escena donde alguien huele a hierro").

## 5. Musa (pantalla propia)

- **[MVP]** Preguntar al mundo: respuestas con citas a escenas y fichas ("¿Qué sabe Kaelen del Miasma hasta el cap. 3?").
- **[MVP]** Resumir escena / capítulo / libro.
- **[v1]** Revisión de continuidad completa del manuscrito.
- **[v1]** Lector beta, ritmo del capítulo, hilos abiertos, voz de personajes (detecta diálogos que no suenan a ese personaje).
- **[v1]** Modo Taller (opcional): ideas, nombres con la fonética de tu mundo, alternativas de frase.
- **[v2]** Sinopsis, contraportada y carta a editoriales a partir del manuscrito.
- Indicador siempre visible: qué modelo corre, que está en el dispositivo y que funciona sin conexión.
- **[MVP]** Herramientas: `viaje` (verosimilitud de desplazamientos), `calcular` (cuentas exactas) y `wikipedia` (datos del mundo real, opcional).
- **[MVP]** Modelo propio: importar un `.litertlm` entrenado con la carpeta `entrenamiento/`.

## 6. Metas y hábitos

- **[MVP]** Metas: diaria, por proyecto y con fecha límite (calcula cuánto escribir por día).
- **[MVP]** Racha, mapa de calor de días escritos, estadísticas semanales.
- **[v1]** Sprints (tipo pomodoro) con **bloqueo de distracciones**: en Android se hace con fijación de pantalla o con un servicio de accesibilidad que tapa las apps de la lista negra.
- **[v1]** Retos personales ("20 000 palabras en diciembre").
- **[v1]** Patrones: a qué hora y en qué días escribes más (estadística, no IA).

## 7. Revisión y exportación

- **[v1]** Exportar a EPUB, PDF, DOCX y Markdown.
- **[v1]** Maquetación: formato estándar de manuscrito, encabezados, numeración, inicio de capítulo, portada (como la pantalla de opciones de Cosmia).
- **[v1]** Proyecto portable: un archivo `.codice` (zip con Markdown + JSON) que se puede respaldar o abrir en otro dispositivo.
- **[hecho]** Certificado de autoría en la exportación: cuenta lo importado y lo pegado, y dice lo que no puede saber.

## 8. Comunidad y lectura **[v2]**

Lo del primer video (perfil, retos, publicar y leer a otros). Requiere servidor, así que va al final:

- Perfil de escritor con proyecto actual y progreso.
- Retos colectivos tipo NaNoWriMo.
- Publicar capítulos y leer a otros, por géneros.
- Lectores beta humanos con comentarios por párrafo.
- Backend posible: tu servidor en Render con la base de datos en Neon.

## En el PC (ventana ancha)

- El capítulo es una sola hoja. Uno que ya tenga varias partes se une con «Unir en un solo texto» (las partes quedan 30 días en la papelera).
- Se selecciona un fragmento, «Relación», y la flecha queda ligada a ese texto.
- En el mapa se escoge la clase de flecha y se arrastra de un personaje a otro.
- Estante de novelas, botón «Crear», carpetas en Mundo y Musa como esfera de puntos.
- En el editor, el botón del libro muestra u oculta la lista de capítulos; sale sola en ventanas muy anchas, para que la hoja quede grande.
- Clic en el título de la hoja para cambiarlo. Al seleccionar texto, sus opciones salen encima; el clic derecho abre las de cada cosa.
- El nombre de un personaje se subraya en la hoja: con el ratón encima sale su tarjeta, y con un clic su ficha.
- Leer es un libro abierto de dos páginas, con las flechas del teclado o la rueda.
- Ajustes va por secciones, con buscador, y guarda solo.

## Subir archivos

- «Crear → Subir archivos» (PC), el menú del Manuscrito o el botón en Mundo; en el PC también se pueden soltar sobre la ventana.
- Admite Word, PDF, texto, Markdown, ODT, RTF, AO3 (HTML), CSV, imágenes y proyectos .codice.
- Cada archivo se marca como capítulos, ficha o contexto del mundo, y se elige la novela. Las fotos van a la ficha que diga su nombre.
- Lo que sale del contexto queda propuesto en Mundo para aprobarlo, y el texto entero se guarda en Documentos. Con la Musa cargada lo ordena mejor.
