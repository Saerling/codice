# Códice — hoja de ruta

## Hecho en la v0.2 (6 dic 2026): Minou alcanzada y superada

El detalle y la comparación están en [`COMPARATIVA-MINOU.md`](COMPARATIVA-MINOU.md).

**Base**
- [x] Varios proyectos (biblioteca con portadas) y, dentro de cada uno, historias y AU que comparten el mundo
- [x] Mover o copiar una historia a otro proyecto (con sus fichas e imágenes)
- [x] Papelera de 30 días para escenas, capítulos, historias, fichas, eventos y proyectos
- [x] Versiones de cada escena (automáticas cada 30 min y a mano) con comparación y restaurar
- [x] Cifrado AES-256-GCM con clave del Android Keystore (se puede apagar)
- [x] Migración automática de los proyectos de la v0.1

**Escribir**
- [x] Negrita y cursiva que se ven, cortes de escena centrados, imágenes en capítulos, pegado con formato
- [x] Corrector ortográfico con su propio diccionario de español (700 000 formas, sin conexión), que sugiere, reconoce los nombres del mundo y aprende tus palabras
- [x] Diálogos: quién habla (inciso, turnos o a mano), color por personaje, la Musa resuelve los dudosos
- [x] POV por escena, escaleta, tablero, orden de capítulos y escenas arrastrando
- [x] Escritura a mano con lápiz (ML Kit Digital Ink, sin Google Play Services)
- [x] 12 temas, 22 fuentes, tamaño, interlineado, sangría, ancho y fuente de la interfaz

**Importar, exportar y respaldos**
- [x] Importar Word, HTML de AO3, Markdown y texto, varios archivos a la vez y en segundo plano
- [x] Copiar capítulo o escena en HTML para AO3; exportar DOCX, PDF (A5 o carta), EPUB, HTML, Markdown y texto
- [x] Portada y páginas de parte en PDF, Word, EPUB y HTML
- [x] Certificado de autoría con huella SHA-256, que cuenta también lo importado y lo pegado
- [x] Copia de todos los proyectos en un archivo de tu Google Drive, que se actualiza sola
- [x] Respaldo `.codice` con un toque y restaurar; respaldo automático diario en una carpeta
- [x] Sincronización sin cuenta entre dispositivos por carpeta compartida, con fusión por escena

**Worldbuilding**
- [x] Fichas con foto, galería, rol, color, secciones y campos que se ordenan arrastrando
- [x] Plantillas que conservan el orden; tipos de ficha propios (cultura, idiomas…)
- [x] Especies (bestiario y herbario, subespecies), poderes, grupos, documentos, notas, lugares anidados, objetos con dueño
- [x] Relaciones con tipos propios y dirección, mapa con fotos, árbol familiar con líneas y romance
- [x] Cómo se reparte la historia: quién habla, desde qué ojos, quién sale en cada escena y quiénes coinciden
- [x] Comparador de estaturas, canciones con portada, frases sacadas del manuscrito
- [x] Cronología en lista, horizontal, vertical y calendario, filtrable por personaje

**Leer, practicar y más**
- [x] Lectura como libro, tarjetas, novela visual y página (el mismo PDF que se exporta)
- [x] Fecha límite con días de descanso y ritmo; retos a la medida con palabra del día; sprints, racha y mapa de calor
- [x] Bienvenida, modo sin IA en todo el proyecto, tablet de tres paneles
- [x] Interfaz en español, inglés y portugués

## Siguiente

1. Probar la 0.2 en el A57 y la tablet Huawei (corrector del sistema, lápiz, sincronización).
2. Entrenar la Musa v1 en Kaggle y compararla con el modelo base.
3. EmbeddingGemma detrás de `Recuperador` para buscar por significado.
4. Dictado por voz local.
5. Versión web o de escritorio que abra los `.codice` (la pidieron en las reseñas de Minou).
6. Comunidad (cuentas, retos, lectores beta) sobre Render + Neon.

## Preguntas abiertas

1. Nombre definitivo («Códice» y «Musa» son provisionales).
2. ¿Licencia? Si va a tiendas como ArsNova, conviene decidirlo pronto.
3. ¿E2B o E4B como modelo por defecto? Medido el 27 de diciembre de 2026 (rama `comparacion-musa`): E4B en el PC, E2B en el celular, y los dos se pueden bajar.
