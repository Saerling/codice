"""Paso 3 · Ejemplos de continuidad con respuesta conocida (sin maestro).

Los libros publicados casi no tienen errores, así que los errores se fabrican:
  · contradicción: se altera un dato (número, color, parentesco, día, estación)
    de un hecho real y se presenta como escena posterior
  · duda: el dato alterado llega como rumor o mentira de un personaje
  · ok: el mismo hecho repetido, o un cambio explicado por el paso del tiempo
  · reglas de magia: sistemas inventados con reglas numeradas y hechos que
    las respetan (ok), las rompen (contradicción) o caen fuera de ellas (hueco)

Salida: datos/ej_continuidad.jsonl
"""
from __future__ import annotations

import argparse
import random
import re

import config
from comun import ejemplo, escribir_jsonl, leer_jsonl, llenar

NUMEROS = ["dos", "tres", "cuatro", "cinco", "seis", "siete", "ocho", "nueve", "diez", "once", "doce", "veinte", "treinta", "cuarenta", "cincuenta", "cien"]
COLORES = [("azules", "verdes", "grises", "negros", "castaños"), ("azul", "verde", "gris", "negro", "castaño", "rubio", "blanco", "rojo"),
           ("azulada", "verdosa", "grisácea"), ("negra", "castaña", "rubia", "blanca", "roja", "dorada")]
PARES = [("hermano", "primo"), ("hermana", "prima"), ("padre", "tío"), ("madre", "tía"), ("hijo", "sobrino"), ("hija", "sobrina"),
         ("lunes", "jueves"), ("martes", "sábado"), ("invierno", "verano"), ("primavera", "otoño"), ("mañana", "noche"),
         ("izquierda", "derecha"), ("norte", "sur"), ("este", "oeste"), ("mayor", "menor")]

MENSAJES = [
    "En {a} {h1}, pero en {b} {h2}.",
    "{h2} ({b}) no encaja con {a}: allí {h1}.",
    "Contradicción con {a}: {h1}. Aquí, en cambio, {h2}.",
]

NOMBRES = ["Aldric", "Maren", "Tobías", "Iria", "Corvin", "Sela", "Daren", "Mirel", "Oswin", "Lyra", "Bastian", "Nerea", "Hal", "Yara", "Edran", "Liss"]

# Sistemas de magia inventados: (nombre, [reglas], [(hecho, veredicto, regla_citada o "")])
SISTEMAS = [
    ("Sangre de Hierro", ["Solo funciona tocando metal.", "Cada uso cuesta una gota de sangre.", "No afecta al oro."], [
        ("{P} dobla una barra de oro con el poder", "contradiccion", 3),
        ("{P} mueve una espada sin tocarla", "contradiccion", 1),
        ("{P} usa el poder sobre hierro fundido", "hueco", 0),
        ("{P} se corta el dedo y luego toca la cerradura de acero", "ok", 0)]),
    ("Canto de Mareas", ["Solo se canta junto al mar o un río.", "El agua obedece mientras dura la canción.", "Nadie puede cantar dos mareas a la vez."], [
        ("{P} levanta una ola en medio del desierto", "contradiccion", 1),
        ("{P} detiene la lluvia con su canto", "hueco", 0),
        ("{P} calla y el río vuelve a su cauce", "ok", 0),
        ("{P} dirige dos corrientes opuestas con un mismo canto", "contradiccion", 3)]),
    ("Pacto de Sombras", ["La sombra solo actúa de noche o en la oscuridad.", "Quien la usa pierde un recuerdo.", "La sombra no puede cruzar el fuego."], [
        ("{P} envía su sombra a través de una hoguera", "contradiccion", 3),
        ("{P} usa la sombra a mediodía en plena plaza", "contradiccion", 1),
        ("{P} usa la sombra durante un eclipse", "hueco", 0),
        ("{P} olvida el nombre de su hermana tras invocar la sombra", "ok", 0)]),
    ("Runas de Ceniza", ["La runa debe trazarse con ceniza de algo que el mago quiso.", "Una runa dura un día.", "Las runas no funcionan sobre seres vivos."], [
        ("{P} graba una runa en el brazo de un soldado para endurecerlo", "contradiccion", 3),
        ("{P} usa una runa trazada hace una semana", "contradiccion", 2),
        ("{P} traza una runa con ceniza de una carta de su madre", "ok", 0),
        ("{P} traza una runa sobre un árbol muerto", "hueco", 0)]),
    ("Núcleo Estelar", ["El núcleo se carga con luz de estrellas.", "Gastarlo por completo deja al mago inconsciente.", "Solo los nacidos bajo luna nueva lo tienen."], [
        ("{P}, nacido en luna llena, despierta su núcleo", "contradiccion", 3),
        ("{P} vacía su núcleo y sigue luchando sin pausa", "contradiccion", 2),
        ("{P} recarga el núcleo bajo un cielo nublado", "hueco", 0),
        ("{P} pasa la noche al raso para recargar el núcleo", "ok", 0)]),
]


def mutar(texto: str, rnd: random.Random) -> tuple[str, str, str] | None:
    """Cambia un dato concreto. Devuelve (palabra_vieja, palabra_nueva, texto_cambiado) o None."""
    candidatos = []
    for m in re.finditer(r"\b\d{1,4}\b", texto):
        n = int(m.group())
        delta = rnd.choice([2, 3, 5, 10, -2, -3])
        nuevo = n + delta if n + delta > 0 else n + abs(delta) + 1
        candidatos.append((m.start(), m.end(), str(nuevo)))
    for m in re.finditer(r"\b(" + "|".join(NUMEROS) + r")\b", texto, re.I):
        candidatos.append((m.start(), m.end(), rnd.choice([n for n in NUMEROS if n != m.group().lower()])))
    for grupo in COLORES:
        for m in re.finditer(r"\b(" + "|".join(grupo) + r")\b", texto, re.I):
            candidatos.append((m.start(), m.end(), rnd.choice([c for c in grupo if c != m.group().lower()])))
    for a, b in PARES:
        for x, y in ((a, b), (b, a)):
            for m in re.finditer(rf"\b{x}\b", texto, re.I):
                candidatos.append((m.start(), m.end(), y))
    if not candidatos:
        return None
    ini, fin, nuevo = rnd.choice(candidatos)
    viejo = texto[ini:fin]
    if viejo[:1].isupper():
        nuevo = nuevo.capitalize()
    return viejo, nuevo, texto[:ini] + nuevo + texto[fin:]


def mutar_hecho(h: dict, rnd: random.Random) -> tuple[str, str] | None:
    """Aplica el MISMO cambio a la cita y al texto del hecho: (texto_nuevo, cita_nueva)."""
    m = mutar(h["cita"], rnd) or mutar(h["texto"], rnd)
    if m is None:
        return None
    viejo, nuevo, _ = m
    patron = re.compile(rf"\b{re.escape(viejo)}\b", re.I)
    cita = patron.sub(nuevo, h["cita"], count=1)
    texto = patron.sub(nuevo, h["texto"], count=1)
    if texto == h["texto"]:
        texto = cita[:140]
    if cita == h["cita"]:
        cita = texto
    return texto, cita


def minus(s: str) -> str:
    return s[:1].lower() + s[1:] if s else s


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--por-escena", type=int, default=2, help="ejemplos sintéticos por escena con hechos")
    ap.add_argument("--magia", type=int, default=300, help="ejemplos de reglas de magia")
    a = ap.parse_args()
    rnd = random.Random(config.SEMILLA)

    etiquetas = leer_jsonl(config.DATOS / "etiquetas.jsonl")
    por_libro: dict[str, list[dict]] = {}
    for e in etiquetas:
        por_libro.setdefault(e["libro"], []).append(e)

    ejemplos = []
    for libro, lista in por_libro.items():
        hechos = [(e["codigo"], h) for e in lista for h in e["hechos"]]
        if not hechos:
            continue
        ultimo = max(int(e["codigo"][1:].split(".")[0]) for e in lista)
        for _ in range(a.por_escena * len(lista)):
            cod_a, h = rnd.choice(hechos)
            cod_b = f"E{ultimo + rnd.randint(1, 6)}.{rnd.randint(1, 4)}"
            cambio = mutar_hecho(h, rnd)
            if cambio is None:
                continue
            texto_mut, cita_mut_final = cambio
            distractores = rnd.sample(hechos, k=min(3, len(hechos)))
            canon = [f"- [F:{h['entidad']}] {h['texto']} ({cod_a})"] + [
                f"- [F:{d['entidad']}] {d['texto']} ({c})" for c, d in distractores if d is not h]
            rnd.shuffle(canon)
            tipo = rnd.random()
            if tipo < 0.55:          # contradicción
                nuevos = f"- [F:{h['entidad']}] {texto_mut} — «{cita_mut_final}»"
                en_escena = cita_mut_final
                aviso = {"antes": h["texto"], "ahora": en_escena, "veredicto": "contradiccion",
                         "mensaje": rnd.choice(MENSAJES).format(a=cod_a, b=cod_b, h1=minus(h["texto"]), h2=minus(texto_mut)),
                         "pregunta": "", "hecho": texto_mut, "citas": [cod_a, cod_b]}
                salida = {"avisos": [aviso]}
            elif tipo < 0.75:        # duda: rumor o mentira
                marco = rnd.choice(["Decían en el mercado que", "Según los rumores,", "{P} mintió al decir que", "Alguien aseguró que"])
                marco = marco.replace("{P}", rnd.choice(NOMBRES))
                frase = f"{marco} {minus(cita_mut_final)}"
                nuevos = f"- [F:{h['entidad']}] {texto_mut} (lo dice otro personaje) — «{frase}»"
                en_escena = frase
                aviso = {"antes": h["texto"], "ahora": en_escena, "veredicto": "duda",
                         "mensaje": f"En {cod_a} {minus(h['texto'])}; en {cod_b} se dice que {minus(texto_mut)}.",
                         "pregunta": "¿Es un rumor o una mentira a propósito, o hay que corregir uno de los dos?",
                         "hecho": texto_mut, "citas": [cod_a, cod_b]}
                salida = {"avisos": [aviso]}
            else:                    # ok: se repite el mismo hecho
                en_escena = h["cita"]
                nuevos = f"- [F:{h['entidad']}] {h['texto']} — «{h['cita']}»"
                salida = {"avisos": []}
            prompt = llenar("continuidad", canon="\n".join(canon), reglas="(sin reglas)", id=cod_b, escena=en_escena, nuevos=nuevos)
            ejemplos.append(ejemplo(prompt, salida, "continuidad_sintetica", libro=libro))

    # Reglas de magia
    for _ in range(a.magia):
        nombre, reglas, casos = rnd.choice(SISTEMAS)
        texto_hecho, veredicto, regla = rnd.choice(casos)
        p = rnd.choice(NOMBRES)
        hecho = texto_hecho.format(P=p)
        cod = f"E{rnd.randint(2, 30)}.{rnd.randint(1, 4)}"
        reglas_txt = "\n".join(f"[R:{nombre}#{i + 1}] {r}" for i, r in enumerate(reglas))
        canon = f"- [F:{p}] Practica {nombre} ({cod[:-2]}.1)"
        nuevos = f"- [F:{p}] {hecho[0].upper() + hecho[1:]} — «{hecho[0].upper() + hecho[1:]}.»"
        if veredicto == "ok":
            salida = {"avisos": []}
        elif veredicto == "contradiccion":
            salida = {"avisos": [{"antes": reglas[regla - 1], "ahora": hecho[0].upper() + hecho[1:] + ".", "veredicto": "contradiccion", "mensaje": f"{hecho[0].upper() + hecho[1:]}, pero la regla {regla} de {nombre} dice: «{reglas[regla - 1]}»",
                                  "pregunta": "", "hecho": hecho[0].upper() + hecho[1:], "citas": [f"R:{nombre}#{regla}", cod]}]}
        else:
            salida = {"avisos": [{"antes": "", "ahora": hecho[0].upper() + hecho[1:] + ".", "veredicto": "hueco", "mensaje": f"{hecho[0].upper() + hecho[1:]}: ninguna regla de {nombre} dice si eso es posible.",
                                  "pregunta": "¿Quieres añadir una regla para este caso?", "hecho": hecho[0].upper() + hecho[1:], "citas": [cod]}]}
        prompt = llenar("continuidad", canon=canon, reglas=reglas_txt, id=cod, escena=f"{hecho[0].upper() + hecho[1:]}.", nuevos=nuevos)
        ejemplos.append(ejemplo(prompt, salida, "reglas_magia"))

    n = escribir_jsonl(config.DATOS / "ej_continuidad.jsonl", ejemplos)
    tipos = {}
    for e in ejemplos:
        v = e["messages"][-1]["content"]
        k = "ok" if '"avisos":[]' in v else ("duda" if '"duda"' in v else "hueco" if '"hueco"' in v else "contradiccion")
        tipos[k] = tipos.get(k, 0) + 1
    print(f"{n} ejemplos de continuidad: {tipos}")


if __name__ == "__main__":
    main()
