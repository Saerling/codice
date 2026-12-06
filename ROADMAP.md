# Códice — hoja de ruta

## Ya en el código (v0.1)

- [x] Proyecto Android completo con Compose, tema Nord oscuro/claro, Inter y Literata, dock flotante
- [x] Manuscrito: partes, capítulos, escenas, estados, mover, renombrar, tablero, exportar a Markdown
- [x] Editor: marcas de estilo en vivo, contador, meta diaria, modo foco, teclas de raya y comillas, autoguardado
- [x] Mundo: fichas por tipo, sistemas con reglas, búsqueda, propuestas de la Musa, hechos canónicos
- [x] Línea de tiempo con eventos propios y de la Musa
- [x] Musa: revisar escena (sinopsis, entidades, hechos, continuidad), lector beta, lógica y ciencia, chat con citas
- [x] Herramientas: viaje, calculadora y Wikipedia
- [x] Modelo: descargar Gemma 4 E2B o importar `.litertlm` propio; GPU con vuelta a CPU
- [x] Segundo plano con WorkManager (cargando)
- [x] Progreso: racha, mapa de calor, sprints con fijación de pantalla, metas
- [x] Pipeline de entrenamiento con datos legales, sintéticos y destilación
- [x] GitHub Actions: pruebas y APK

## Siguiente

> **Nuevo (6 dic 2026):** la revisión de Minou: Fanfic Editor está en [`COMPARATIVA-MINOU.md`](COMPARATIVA-MINOU.md), con un plan en tres oleadas para alcanzarla y superarla. La Oleada 1 (varios proyectos, editor enriquecido, importar y exportar, respaldos, papelera y cifrado) va antes que los puntos 3 a 9 de esta lista.

1. **Primera compilación en GitHub Actions** y probar en el A57 y la tablet.
2. **Entrenar la Musa v1** en Kaggle con unas 300 escenas y tu novela; comparar con el modelo base.
3. **EmbeddingGemma** detrás de `Recuperador` para buscar por significado.
4. **Vista tablet de tres paneles** (el diseño ya está en el mockup).
5. **Exportar** a EPUB, DOCX y PDF con maquetación.
6. **Mapa de relaciones** y **comparador de alturas**.
7. **Instantáneas** de escenas y comparación de versiones.
8. **Dictado por voz** local.
9. **Lápiz** en tablet reutilizando el motor de ArsNova.
10. **Comunidad** (cuentas, retos, lectores beta, «donar escenas» con consentimiento) sobre Render + Neon.

## Preguntas abiertas

1. Nombre definitivo («Códice» y «Musa» son provisionales).
2. ¿Licencia? Si va a tiendas como ArsNova, conviene decidirlo pronto.
3. ¿El modo Taller (generativo) se queda, apagado por defecto, o se quita?
4. ¿E2B o E4B como modelo por defecto? Depende de lo que salga en la evaluación.
