"""Paso 6 · Mezclar todo y separar entrenamiento / validación.

Proporciones en config.PROPORCION (por defecto 70 % tareas de la Musa,
15 % herramientas y lógica, 15 % repaso). La validación guarda un 6 % de
cada tipo de tarea para medir en el paso 8.

Salida: datos/entrenamiento.jsonl y datos/validacion.jsonl
"""
from __future__ import annotations

import random
from collections import defaultdict

import config
from comun import barajar, escribir_jsonl, leer_jsonl


def main():
    grupos = {
        "musa": leer_jsonl(config.DATOS / "ej_musa.jsonl") + leer_jsonl(config.DATOS / "ej_continuidad.jsonl") + leer_jsonl(config.DATOS / "ej_organizar.jsonl"),
        "herramientas": leer_jsonl(config.DATOS / "ej_herramientas.jsonl"),
        "repaso": leer_jsonl(config.DATOS / "ej_repaso.jsonl"),
    }
    for k, v in grupos.items():
        print(f"{k:13s} {len(v):6d} ejemplos")
    if not grupos["musa"]:
        raise SystemExit("No hay ejemplos de la Musa: corre los pasos 2 y 3 primero.")

    # Validación estratificada por tarea.
    rnd = random.Random(config.SEMILLA)
    por_tarea = defaultdict(list)
    for g in grupos.values():
        for e in g:
            por_tarea[e["tarea"]].append(e)
    valid_ids = set()
    validacion = []
    for tarea, lista in por_tarea.items():
        lista = barajar(lista)
        k = max(1, int(len(lista) * 0.06)) if len(lista) >= 10 else 0
        for e in lista[:k]:
            validacion.append(e)
            valid_ids.add(id(e))

    # Entrenamiento con las proporciones pedidas (se repite el grupo pequeño si hace falta).
    base = len([e for e in grupos["musa"] if id(e) not in valid_ids])
    total = int(base / config.PROPORCION["musa"])
    entrenamiento = []
    for nombre, fraccion in config.PROPORCION.items():
        disponibles = [e for e in grupos[nombre] if id(e) not in valid_ids]
        if not disponibles:
            continue
        objetivo = int(total * fraccion)
        tomados = []
        while len(tomados) < objetivo:
            tomados += barajar(disponibles, rnd.randint(0, 10**6))
        entrenamiento += tomados[:objetivo] if nombre != "musa" else disponibles
    entrenamiento = barajar(entrenamiento)

    n1 = escribir_jsonl(config.DATOS / "entrenamiento.jsonl", entrenamiento)
    n2 = escribir_jsonl(config.DATOS / "validacion.jsonl", validacion)
    conteo = defaultdict(int)
    for e in entrenamiento:
        conteo[e["tarea"]] += 1
    print(f"\nentrenamiento: {n1}   validación: {n2}")
    for t, c in sorted(conteo.items(), key=lambda x: -x[1]):
        print(f"  {t:28s} {c}")


if __name__ == "__main__":
    main()
