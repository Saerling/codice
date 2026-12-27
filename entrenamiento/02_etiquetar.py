"""Paso 2 · Etiquetar escenas con el modelo maestro (destilación).

Recorre cada libro en orden, como haría la app con tu manuscrito:
  analizar_escena  -> sinopsis, POV, eventos, entidades nuevas
  extraer_hechos   -> hechos con su cita textual
  continuidad      -> compara con los hechos de escenas anteriores
                      (en libros publicados casi siempre sale "sin avisos":
                       son los ejemplos negativos; los positivos los crea el paso 3)
  lector_beta      -> en una parte de las escenas

Salida:
  datos/etiquetas.jsonl   hechos y entidades por escena (los usa el paso 3)
  datos/ej_musa.jsonl     ejemplos de entrenamiento en formato chat

Ejemplo:
  python 02_etiquetar.py                 # con el maestro de config.py
  python 02_etiquetar.py --simular       # sin modelo, para probar el pipeline
"""
from __future__ import annotations

import argparse
import random
from collections import defaultdict

import config
from comun import Maestro, ejemplo, escribir_jsonl, extraer_json, leer_jsonl, llenar, normalizar, recortar

TIPOS = {"personaje": "Personaje", "lugar": "Lugar", "faccion": "Facción", "objeto": "Objeto", "sistema": "Sistema", "termino": "Término"}


def codigo(orden: int) -> str:
    # Los libros troceados no tienen capítulos fiables: E{orden//4+1}.{orden%4+1}
    return f"E{orden // 4 + 1}.{orden % 4 + 1}"


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--simular", action="store_true")
    ap.add_argument("--max-escenas", type=int, default=0, help="limitar (0 = todas)")
    ap.add_argument("--lector", type=float, default=0.25, help="fracción de escenas con lector beta")
    a = ap.parse_args()

    maestro = Maestro(simular=a.simular)
    rnd = random.Random(config.SEMILLA)
    escenas = leer_jsonl(config.DATOS / "escenas.jsonl")
    if a.max_escenas:
        escenas = escenas[: a.max_escenas]
    por_libro = defaultdict(list)
    for e in escenas:
        por_libro[e["libro"]].append(e)

    etiquetas, ejemplos, fallos = [], [], 0
    for libro, lista in por_libro.items():
        lista.sort(key=lambda e: e["orden"])
        entidades: dict[str, dict] = {}        # nombre normalizado -> {nombre, tipo, descripcion}
        canon: list[dict] = []                 # hechos de escenas anteriores
        for e in lista:
            cod = codigo(e["orden"])
            texto = recortar(e["texto"])
            proyecto = f"{e['titulo']} · novela de {e['autor']}."

            # 1) Análisis
            existentes = "; ".join(f"{v['nombre']} ({TIPOS.get(v['tipo'], 'Término')})" for v in entidades.values())
            p1 = llenar("analizar_escena", proyecto=proyecto, existentes=existentes, id=cod, escena=texto)
            r1 = extraer_json(maestro(p1))
            if r1 is None:
                fallos += 1
                continue
            r1["nuevas"] = [n for n in r1.get("nuevas", []) if normalizar(n.get("nombre", "")) not in entidades]
            ejemplos.append(ejemplo(p1, r1, "analizar_escena", escena=e["id"]))
            for n in r1["nuevas"]:
                if n.get("nombre"):
                    entidades[normalizar(n["nombre"])] = {"nombre": n["nombre"], "tipo": normalizar(n.get("tipo", "termino")), "descripcion": n.get("descripcion", "")}

            # 2) Hechos
            mencionadas = [v for v in entidades.values() if normalizar(v["nombre"]) in normalizar(texto)]
            fichas = "\n".join(
                f"[F:{v['nombre']}] ({TIPOS.get(v['tipo'], 'Término')}) {v['descripcion']}"
                + ((" Hechos: " + "; ".join(h["texto"] for h in canon if h["entidad"] == v["nombre"])) if any(h["entidad"] == v["nombre"] for h in canon) else "")
                for v in mencionadas
            ) or "(sin fichas relacionadas)"
            p2 = llenar("extraer_hechos", fichas=fichas, id=cod, escena=texto)
            r2 = extraer_json(maestro(p2))
            if r2 is None:
                fallos += 1
                continue
            # Solo hechos cuya cita aparece de verdad en el texto (evita alucinaciones del maestro).
            r2["hechos"] = [h for h in r2.get("hechos", []) if h.get("cita") and h["cita"] in e["texto"]]
            ejemplos.append(ejemplo(p2, r2, "extraer_hechos", escena=e["id"]))

            # 3) Continuidad contra lo anterior
            nuevos = r2["hechos"]
            relevantes = [h for h in canon if any(normalizar(h["entidad"]) == normalizar(n["entidad"]) for n in nuevos)]
            if nuevos and relevantes:
                p3 = llenar(
                    "continuidad",
                    canon="\n".join(f"- [F:{h['entidad']}] {h['texto']} ({h['codigo']})" for h in relevantes[-12:]),
                    reglas="(sin reglas)",
                    id=cod, escena=texto,
                    nuevos="\n".join(f"- [F:{h['entidad']}] {h['texto']} — «{h['cita']}»" for h in nuevos),
                )
                r3 = extraer_json(maestro(p3))
                if r3 is not None and isinstance(r3.get("avisos"), list):
                    ejemplos.append(ejemplo(p3, r3, "continuidad", escena=e["id"]))

            # 4) Lector beta (en una parte)
            if rnd.random() < a.lector:
                anteriores = " ".join(x.get("tarjeta", "") for x in [r1])
                p4 = llenar("lector_beta", antes=anteriores or "(es la primera escena del capítulo)", id=cod, escena=texto)
                r4 = extraer_json(maestro(p4, temperatura=0.5))
                if r4 is not None:
                    ejemplos.append(ejemplo(p4, r4, "lector_beta", escena=e["id"]))

            for h in nuevos:
                canon.append({**h, "codigo": cod})
            etiquetas.append({"id": e["id"], "libro": libro, "orden": e["orden"], "codigo": cod, "titulo": e["titulo"],
                              "autor": e["autor"], "analisis": r1, "hechos": nuevos})

    escribir_jsonl(config.DATOS / "etiquetas.jsonl", etiquetas)
    n = escribir_jsonl(config.DATOS / "ej_musa.jsonl", ejemplos)
    print(f"{len(etiquetas)} escenas etiquetadas, {n} ejemplos, {fallos} respuestas no válidas del maestro")


if __name__ == "__main__":
    main()
