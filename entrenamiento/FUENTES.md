# De dónde salen los datos (y de dónde no)

## Qué necesita aprender la Musa

La Musa no tiene que escribir como nadie: tiene que **leer bien** (resumir, sacar personajes y hechos), **detectar contradicciones**, **razonar** (lógica, cuentas, ciencia básica) y **usar herramientas**. Para eso sirven tareas con la respuesta correcta, no millones de historias para imitar. El pipeline arma esas tareas así:

| Fuente | Para qué | Licencia |
|---|---|---|
| Proyecto Gutenberg (libros en español) | Escenas reales para resumir y extraer hechos | Dominio público (en EE. UU.; revisa tu país si vas a publicar el modelo) |
| Wikisource en español (opcional, a mano) | Igual que el anterior | Dominio público |
| Tus textos (tu novela, borradores) | Que la Musa conozca tu estilo y tu mundo | Tuyos |
| Textos de amigos | Más variedad | Solo con su permiso por escrito |
| Modelo maestro (Gemma 4 más grande) | Escribe las etiquetas (destilación) | Gemma 4: Apache 2.0 |
| Contradicciones fabricadas (paso 3) | Ejemplos de error con respuesta segura | Generadas por el pipeline |
| Viajes, cálculos, física (paso 4) | Lógica y ciencia con resultado exacto | Generadas por el pipeline |
| Wikipedia (paso 4, opcional) | Aprender a usar la herramienta de consulta | CC BY-SA: hay que citarla |
| Repaso (paso 5) | Que no olvide lo que ya sabe | Respuestas del propio modelo base |

## Por qué no Wattpad, Inkitt, AO3 y similares

- **Los textos son de sus autores**, no de la plataforma ni de quien los descarga. Publicar gratis no es dar permiso para entrenar.
- Estas plataformas **prohíben o bloquean el raspado** en sus condiciones y con medidas técnicas. AO3, en concreto, bloqueó a los rastreadores de entrenamiento.
- En 2025 se subió a Hugging Face un conjunto con unos 12,6 millones de obras raspadas de AO3 y **se retiró tras avisos DMCA**. La comunidad de fanfic reaccionó muy en contra.
- Para la Musa **no aportan**: no tiene que imitar estilos, y una app para escritores que se entrena con textos ajenos sin permiso pierde la confianza de sus usuarios.

### Lo que sí se puede hacer con esas comunidades

- **Usarlas como referencia de producto** (géneros, etiquetas, cómo leen los lectores), sin copiar textos.
- **Pedir textos con consentimiento**: una opción en Códice tipo «Donar mis escenas para mejorar la Musa», apagada por defecto, con la que cada autor decide.
- **Invitar a lectores beta humanos** (comunidad, fase 4) y usar sus comentarios, si dan permiso.

## Cómo "aprende de internet" la Musa

- **En el celular no se entrena sola.** Lo que sí hace es *recordar tu libro*: los hechos canónicos y las fichas son su memoria de tu mundo.
- **Conocimiento actualizado**: consulta Wikipedia en vivo con la herramienta `wikipedia` (si la activas), en vez de memorizarla.
- **Mejorar con el tiempo**: vuelve a correr este pipeline cada cierto tiempo, con más capítulos tuyos y más etiquetas, e importa el nuevo `.litertlm`.
