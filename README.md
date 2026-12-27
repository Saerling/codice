# Códice — app para escritores con un modelo local

**v0.2 · 6 de diciembre de 2026**

App Android para escribir novela, fanfic y AU con todo el mundo al lado: varios proyectos, fichas ricas, relaciones, cronologías, importar de Word/AO3 y exportar a AO3, Word, PDF y EPUB, respaldos y sincronización sin cuenta, cifrado y lectura como novela visual. Además trae **la Musa**, un modelo que corre en el celular (Gemma 4 E2B, o la versión que entrenes) y trabaja dentro de cada función. Lee todo tu proyecto, propone fichas, recuerda los hechos de tu mundo, detecta contradicciones y huecos en tus reglas de magia, razona con lógica y ciencia, y consulta Wikipedia cuando hace falta. **No escribe tu prosa por ti**: el modo Taller, que sí genera ideas, está apagado por defecto.

## Qué hay aquí

```
codice/
├── .github/workflows/build.yml   compila el APK en GitHub Actions
├── app-android/                  el proyecto Android completo (Kotlin + Compose)
├── escritorio/                   la misma app para Fedora (ventana, teclado y ratón; paquete .rpm)
├── entrenamiento/                pipeline para entrenar la Musa (Kaggle/Colab)
├── diseno/                       mockup HTML y capturas
├── FUNCIONES.md                  todas las funciones y qué hace la Musa en cada una
├── COMPARATIVA-MINOU.md          Códice frente a Minou y plan para superarla
├── ARQUITECTURA.md               cómo está hecho por dentro
└── ROADMAP.md                    qué está hecho y qué sigue
```

## Compilar la app (sin Android Studio)

1. Crea un repositorio en GitHub (por ejemplo `Saerling/codice`) y sube **todo el contenido de esta carpeta**, con `.github` incluido.
2. En cada `push` a `main`, GitHub Actions corre las pruebas, compila el APK firmado y lo publica en **Releases** (`v0.1.<número de build>`).
3. Instala la primera vez desde [Releases](https://github.com/Saerling/codice/releases/latest). Después la app se actualiza sola: *Ajustes › Actualizaciones › Buscar actualizaciones*.

El APK se firma con `app-android/firma/codice.jks` (clave fija), así cada versión se instala encima de la anterior sin perder datos.

Versiones: AGP 9.2.1 (Kotlin integrado 2.3.10), Gradle 9.4.1, JDK 17, Compose BOM 2025.08.00, LiteRT-LM 0.20.1, minSdk 29.

Compilado y probado también fuera de Actions (Android SDK 36, Gradle 9.4.1): 29 pruebas unitarias en verde. El APK es solo para ARM de 64 bits (A57 y tablet Huawei), unos 65 MB.

## En el PC (Fedora)

Es la misma app, con las mismas pantallas y los mismos proyectos (`.codice`), en una ventana con teclado y ratón.

1. Descarga el archivo `.rpm` desde [Releases](https://github.com/Saerling/codice/releases) y ábrelo con doble clic, o instálalo en la terminal: `sudo dnf install ./codice-*.x86_64.rpm`
2. Abre **Códice** desde tus aplicaciones. Con **F1** ves todos los atajos.
3. Las siguientes versiones se instalan desde *Ajustes › Actualizaciones*; Fedora te pide tu contraseña.

Para llevar un proyecto de un equipo a otro: *Exportar › Respaldo .codice* y ábrelo con doble clic, o usa la misma carpeta de sincronización en los dos.

| En el celular | En el PC |
|---|---|
| Clave guardada en el sistema seguro de Android | Clave guardada en el llavero de GNOME |
| Corrector con su propio diccionario de español | Hunspell en español |
| Escritura a mano reconocida por Google | La lee la Musa (necesita el modelo; no ofrece otras lecturas) |
| Fijar la pantalla | Pantalla completa siempre al frente |
| Revisiones y respaldos en segundo plano | Mientras Códice está abierto |
| Compartir con otra app | Copia el texto, o guarda el archivo |

## Usar la Musa

1. Abre **Musa › Modelo**.
2. Descarga **Gemma 4 E4B** (3,7 GB; el recomendado en el PC: entiende y escribe mejor) o **Gemma 4 E2B** (2,6 GB; más rápido, el recomendado en el celular), mejor con Wi-Fi. Puedes tener los dos y cambiar con *Usar*. También puedes usar *Importar mi modelo* con un `.litertlm` entrenado.
3. En el editor, toca el libro de arriba a la derecha: *Revisar escena*, *Lector beta* o *Lógica y ciencia*. En la pestaña Musa puedes preguntarle a tu mundo.
4. Con el celular cargando, la Musa revisa sola las escenas que cambiaste.

La primera vez se abre un **proyecto de ejemplo** con Kaelen y el sistema Círculos / Núcleo / Miasma. Al revisar la escena «Círculo y Núcleo», la Musa debería preguntar si «una década estudiando runas» se refiere a su vida anterior. Para empezar tu propio proyecto: *Ajustes › Empezar mi propio proyecto*.

## Entrenar la Musa

Todo está en `entrenamiento/`: abre `kaggle_musa.ipynb` en Kaggle (GPU gratuita) y córrelo. El pipeline:

- usa **libros en español de dominio público** y **tus textos**;
- un modelo maestro (Gemma 4 más grande) etiqueta las escenas;
- **fabrica contradicciones** con respuesta conocida, y casos de reglas de magia;
- añade **lógica y ciencia** con herramientas (viajes, cálculos, física, Wikipedia);
- hace **repaso** para que no olvide lo que ya sabe;
- entrena con **LoRA** y exporta a `.litertlm` para importarlo en la app.

No usa Wattpad, Inkitt ni AO3: los textos son de sus autores y esas plataformas no permiten raspar. Las razones y las alternativas están en `entrenamiento/FUENTES.md`.

## Créditos y licencias

- Inter y Literata: SIL Open Font License 1.1 (`app-android/licencias/`).
- Gemma 4: Apache 2.0.
- Contenido de Wikipedia: CC BY-SA, citado en las respuestas.
