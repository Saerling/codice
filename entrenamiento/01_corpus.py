"""Paso 1 · Reunir textos y trocearlos en escenas.

Fuentes permitidas (ver FUENTES.md):
  --gutenberg N   libros en español de dominio público (Proyecto Gutenberg, vía Gutendex)
  --propios DIR   tus textos (.txt / .md): tu novela, o los de amigos que den permiso

Salida: datos/escenas.jsonl  {id, libro, titulo, autor, capitulo, orden, texto}

Ejemplo:
  python 01_corpus.py --gutenberg 40 --propios ~/mi-novela
  python 01_corpus.py --propios datos/muestra          # prueba rápida, sin internet
"""
from __future__ import annotations

import argparse
import re
import time
from pathlib import Path

import config
from comun import escribir_jsonl

CAPITULO = re.compile(r"^\s*(cap[ií]tulo|cap\.|parte|libro|chapter)\s+([\divxlcdm]+|[a-záéíóú]+)\b.*$", re.I | re.M)


def limpiar_gutenberg(texto: str) -> str:
    """Quita la cabecera y la licencia de Project Gutenberg."""
    ini = re.search(r"\*\*\*\s*START OF (THE|THIS) PROJECT GUTENBERG.*?\*\*\*", texto, re.I | re.S)
    if ini:
        texto = texto[ini.end():]
    fin = re.search(r"\*\*\*\s*END OF (THE|THIS) PROJECT GUTENBERG", texto, re.I)
    if fin:
        texto = texto[: fin.start()]
    return texto.replace("\r\n", "\n").strip()


def parrafos(texto: str) -> list[str]:
    bloques = re.split(r"\n\s*\n", texto)
    res = []
    for b in bloques:
        b = " ".join(l.strip() for l in b.splitlines()).strip()
        if b:
            res.append(b)
    return res


def trocear(texto: str) -> list[tuple[str, str]]:
    """Devuelve [(nombre_capitulo, texto_escena)] respetando capítulos y párrafos."""
    partes: list[tuple[str, str]] = []
    marcas = list(CAPITULO.finditer(texto))
    if not marcas:
        secciones = [("Capítulo 1", texto)]
    else:
        secciones = []
        for i, m in enumerate(marcas):
            fin = marcas[i + 1].start() if i + 1 < len(marcas) else len(texto)
            secciones.append((m.group(0).strip()[:60], texto[m.end():fin]))
    for nombre, cuerpo in secciones:
        actual: list[str] = []
        palabras = 0
        for p in parrafos(cuerpo):
            n = len(p.split())
            separador = p.strip() in ("* * *", "***", "*", "—", "* *")
            if actual and (separador or palabras + n > config.ESCENA_MAX) and palabras >= config.ESCENA_MIN:
                partes.append((nombre, "\n".join(actual)))
                actual, palabras = [], 0
            if not separador:
                actual.append(p)
                palabras += n
        if palabras >= 80:
            partes.append((nombre, "\n".join(actual)))
    return partes


def de_gutenberg(n: int) -> list[dict]:
    import requests
    from tqdm import tqdm

    libros = []
    url = "https://gutendex.com/books/?languages=es&copyright=false&mime_type=text%2Fplain"
    while url and len(libros) < n:
        r = requests.get(url, timeout=60)
        r.raise_for_status()
        datos = r.json()
        libros.extend(datos["results"])
        url = datos.get("next")
    filas = []
    for libro in tqdm(libros[:n], desc="Gutenberg"):
        formatos = libro.get("formats", {})
        enlace = next((v for k, v in formatos.items() if k.startswith("text/plain") and not v.endswith(".zip")), None)
        if not enlace:
            continue
        try:
            texto = requests.get(enlace, timeout=120).text
        except Exception as e:  # noqa: BLE001
            print("  saltado:", libro["title"], e)
            continue
        autor = ", ".join(a["name"] for a in libro.get("authors", [])) or "Anónimo"
        filas.append({"libro": f"pg{libro['id']}", "titulo": libro["title"], "autor": autor, "texto": limpiar_gutenberg(texto)})
        time.sleep(1.0)  # amable con el servidor
    return filas


def de_carpeta(carpeta: Path) -> list[dict]:
    filas = []
    for f in sorted(list(carpeta.rglob("*.txt")) + list(carpeta.rglob("*.md"))):
        texto = f.read_text(encoding="utf-8", errors="ignore")
        filas.append({"libro": f"propio-{f.stem}", "titulo": f.stem.replace("_", " ").replace("-", " ").title(), "autor": "propio", "texto": texto})
    return filas


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--gutenberg", type=int, default=0, help="cuántos libros en español de dominio público bajar")
    ap.add_argument("--propios", type=Path, action="append", default=[], help="carpeta con tus textos (puede repetirse)")
    ap.add_argument("--salida", type=Path, default=config.DATOS / "escenas.jsonl")
    a = ap.parse_args()

    libros = []
    if a.gutenberg:
        libros += de_gutenberg(a.gutenberg)
    for c in a.propios:
        libros += de_carpeta(c.expanduser())
    if not libros:
        ap.error("No hay textos: usa --gutenberg N y/o --propios CARPETA")

    filas = []
    for lib in libros:
        for orden, (cap, texto) in enumerate(trocear(lib["texto"])):
            filas.append({"id": f"{lib['libro']}-{orden:04d}", "libro": lib["libro"], "titulo": lib["titulo"],
                          "autor": lib["autor"], "capitulo": cap, "orden": orden, "texto": texto})
    n = escribir_jsonl(a.salida, filas)
    print(f"{len(libros)} libros → {n} escenas en {a.salida}")


if __name__ == "__main__":
    main()
