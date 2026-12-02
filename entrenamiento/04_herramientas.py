"""Paso 4 · Lógica, ciencia y uso de herramientas.

Enseña a la Musa CUÁNDO pedir una herramienta y cómo leer su resultado,
con el mismo protocolo JSON que usa la app:
  · viaje      tiempos y distancias en un mundo preindustrial (respuesta exacta)
  · calcular   edades, fechas, monedas inventadas, física sencilla (respuesta exacta)
  · wikipedia  datos del mundo real (opcional: --wikipedia, necesita internet y maestro)
  · sin herramienta: preguntas que se responden con los pasajes del libro

Salida: datos/ej_herramientas.jsonl
"""
from __future__ import annotations

import argparse
import random

import config
from comun import (Maestro, calcular, continuar_con_resultado, ejemplo, escribir_jsonl, extraer_json, formatear,
                   json_compacto, leer_jsonl, llenar, medio, r1, viaje)

NOMBRES = ["Aldric", "Maren", "Tobías", "Iria", "Corvin", "Sela", "Daren", "Mirel", "Oswin", "Lyra", "Bastian", "Nerea"]
LUGARES = ["Valdeniebla", "Puerto Ceniza", "la Torre de Varn", "Altamira del Norte", "el monasterio", "la capital", "Roca Gris", "el paso de Ulm"]
MEDIOS_TXT = {"a pie": ["a pie", "caminando"], "caballo": ["a caballo", "montado a caballo"], "galope": ["al galope"],
              "relevos": ["con caballos de posta", "como mensajero real cambiando de caballo"], "carreta": ["en carreta", "en un carro de bueyes"],
              "carruaje": ["en carruaje", "en diligencia"], "barco de vela": ["en barco de vela", "en un galeón"], "remo": ["en barca río abajo"],
              "ejercito": ["con todo el ejército", "con las tropas"]}

MODO_LECTOR = "Modo Lector: no propongas texto para el libro."


def prompt_pregunta(pregunta: str, fichas: str = "(sin fichas relacionadas)", pasajes: str = "(no encontré pasajes relacionados)") -> str:
    return llenar("preguntar", proyecto="Novela de fantasía · Fantasía.", fichas=fichas, pasajes=pasajes,
                  historial="", pregunta=pregunta, modo=MODO_LECTOR)


def respuesta(texto: str, citas=None) -> dict:
    return {"respuesta": texto, "citas": citas or [], "solo_en_fichas": []}


def traza(pregunta: str, llamada: dict, resultado: str, final: dict, tarea: str) -> list[dict]:
    p1 = prompt_pregunta(pregunta)
    p2 = continuar_con_resultado(p1, llamada, resultado)
    return [ejemplo(p1, json_compacto(llamada), tarea + "_llamada"), ejemplo(p2, final, tarea + "_respuesta")]


def trazas_viaje(n: int, rnd: random.Random) -> list[dict]:
    res = []
    for _ in range(n):
        clave = rnd.choice(list(MEDIOS_TXT))
        km = rnd.choice([rnd.randint(15, 120), rnd.randint(120, 600), rnd.randint(600, 2000)])
        dias = rnd.choice([1, 2, 3, 4, 5, 7, 10, 14, 20, 30])
        p, a, b = rnd.choice(NOMBRES), *rnd.sample(LUGARES, 2)
        forma = rnd.choice(MEDIOS_TXT[clave])
        pregunta = rnd.choice([
            f"¿Es creíble que {p} vaya de {a} a {b} ({km} km) {forma} en {dias} días?",
            f"En mi historia {p} recorre {km} km {forma} y llega en {dias} días. ¿Tiene sentido?",
            f"¿Cuánto tardaría alguien en recorrer {km} km {forma}? En el borrador puse {dias} días.",
        ])
        llamada = {"herramienta": "viaje", "km": km, "dias": dias, "medio": forma}
        r = viaje(km, dias, forma)
        _, nombre, kmin, kmax, _ = medio(forma)
        ritmo = formatear(r1(km / dias))
        rango = f"entre {formatear(r1(km / kmax))} y {formatear(r1(km / kmin))} días"
        if r.startswith("INVEROSÍMIL"):
            txt = f"No mucho: serían {ritmo} km por día {nombre}, y lo normal son {formatear(kmin)}–{formatear(kmax)}. Para {km} km calcula {rango}, o usa algo más rápido (relevos, magia, un atajo)."
        elif r.startswith("DUDOSO"):
            txt = f"Es forzado: {ritmo} km/día {nombre} está por encima de lo habitual ({formatear(kmin)}–{formatear(kmax)}). Funciona si es una huida desesperada o si pagan un precio; si no, {rango}."
        elif r.startswith("LENTO"):
            txt = f"Es más lento de lo normal ({ritmo} km/día). Tiene sentido si hay mal tiempo, heridos, montaña o paradas; sin eso, bastarían {rango}."
        else:
            txt = f"Sí: {ritmo} km por día {nombre} está dentro de lo normal ({formatear(kmin)}–{formatear(kmax)} km/día)."
        res += traza(pregunta, llamada, r, respuesta(txt), "viaje")
    return res


def trazas_calculo(n: int, rnd: random.Random) -> list[dict]:
    res = []
    for _ in range(n):
        p = rnd.choice(NOMBRES)
        tipo = rnd.randrange(5)
        if tipo == 0:
            y1, y2 = rnd.randint(300, 900), 0
            y2 = y1 + rnd.randint(5, 70)
            pregunta, expr = f"{p} nació en el año {y1} y la guerra empezó en el {y2}. ¿Qué edad tenía?", f"{y2} - {y1}"
            fin = lambda v: f"Tenía {v} años (o {int(v) - 1} si aún no había cumplido ese año)."  # noqa: E731
        elif tipo == 1:
            c, s, t = rnd.randint(2, 40), rnd.choice([12, 20, 16]), rnd.randint(1, 11)
            pregunta, expr = f"Si una corona vale {s} sueldos, ¿cuántos sueldos son {c} coronas y {t} sueldos?", f"{c} * {s} + {t}"
            fin = lambda v: f"Son {v} sueldos."  # noqa: E731
        elif tipo == 2:
            h = rnd.choice([5, 12, 20, 45, 80, 120])
            pregunta, expr = f"¿Cuánto tarda en caer una piedra desde una torre de {h} metros?", f"sqrt(2 * {h} / 9.81)"
            fin = lambda v: f"Unos {v} segundos sin contar el aire (con caída libre, g = 9,81 m/s²)."  # noqa: E731
        elif tipo == 3:
            v, horas = rnd.choice([4, 6, 8, 10]), rnd.choice([6, 10, 24, 36])
            pregunta, expr = f"Un barco navega a {v} km/h durante {horas} horas. ¿Cuánto avanza?", f"{v} * {horas}"
            fin = lambda r: f"Unos {r} km, si el viento acompaña todo el tiempo."  # noqa: E731
        else:
            ciclo, dias = rnd.choice([28, 30, 40, 13]), rnd.choice([90, 120, 365, 400])
            pregunta, expr = f"Si la luna de mi mundo tarda {ciclo} días en completar su ciclo, ¿cuántas lunas llenas hay en {dias} días?", f"{dias} / {ciclo}"
            fin = lambda r: f"Unas {r} lunas llenas; o sea, {int(float(r))} completas."  # noqa: E731
        r = calcular(expr)
        valor = r.split(" = ")[-1]
        res += traza(pregunta, {"herramienta": "calcular", "expresion": expr}, r, respuesta(fin(valor)), "calcular")
    return res


def directas(etiquetas: list[dict], n: int, rnd: random.Random) -> list[dict]:
    """Preguntas sobre el libro: se responden con los pasajes, sin herramientas."""
    con_hechos = [e for e in etiquetas if e["hechos"]]
    res = []
    for _ in range(min(n, len(con_hechos) * 2)):
        e = rnd.choice(con_hechos)
        h = rnd.choice(e["hechos"])
        otros = rnd.sample(etiquetas, k=min(3, len(etiquetas)))
        pasajes = [f"[{e['codigo']} ¶1] {h['cita']}"] + [f"[{o['codigo']} ¶1] {o['analisis'].get('resumen', '')}" for o in otros if o is not e]
        rnd.shuffle(pasajes)
        pregunta = rnd.choice([f"¿Qué sabemos de {h['entidad']}?", f"Recuérdame qué dije sobre {h['entidad']}.", f"¿Dónde aparece lo de {h['entidad']}?"])
        p = prompt_pregunta(pregunta, pasajes="\n".join(pasajes))
        res.append(ejemplo(p, respuesta(f"En {e['codigo']}: {h['texto']}.", [e["codigo"]]), "pregunta_directa"))
    return res


TEMAS_WIKI = ["temperatura de fusión del hierro", "cuánto vive un caballo", "fases de la luna", "eclipse solar", "pólvora historia",
              "forja de espadas medieval", "velocidad de una flecha", "hipotermia", "mareas", "aurora boreal", "arco largo inglés",
              "peste negra", "acero de Damasco", "veneno de cicuta", "navegación con astrolabio", "catapulta trebuchet"]


def trazas_wikipedia(maestro: Maestro, rnd: random.Random) -> list[dict]:
    import sys
    sys.path.insert(0, str(config.RAIZ))
    import requests
    res = []
    for tema in TEMAS_WIKI:
        try:
            b = requests.get("https://es.wikipedia.org/w/api.php", params={"action": "query", "list": "search", "format": "json",
                             "utf8": 1, "srlimit": 3, "srsearch": tema}, headers={"User-Agent": "Codice-entrenamiento/0.1"}, timeout=20).json()
            titulos = [r["title"] for r in b["query"]["search"]]
            if not titulos:
                continue
            s = requests.get("https://es.wikipedia.org/api/rest_v1/page/summary/" + titulos[0].replace(" ", "_"),
                             headers={"User-Agent": "Codice-entrenamiento/0.1"}, timeout=20).json()
            texto = f"Wikipedia — {titulos[0]}: {s.get('extract', '(sin resumen)')[:1200]}"
            if len(titulos) > 1:
                texto += "\nOtros artículos: " + ", ".join(titulos[1:])
        except Exception as e:  # noqa: BLE001
            print("  wikipedia falló:", tema, e)
            continue
        pregunta = f"Para una escena necesito saber: {tema}. ¿Qué dice la ciencia o la historia?"
        llamada = {"herramienta": "wikipedia", "consulta": tema}
        p2 = continuar_con_resultado(prompt_pregunta(pregunta), llamada, texto)
        final = extraer_json(maestro(p2))
        if final and "respuesta" in final:
            res += [ejemplo(prompt_pregunta(pregunta), json_compacto(llamada), "wikipedia_llamada"), ejemplo(p2, final, "wikipedia_respuesta")]
    return res


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--viajes", type=int, default=400)
    ap.add_argument("--calculos", type=int, default=400)
    ap.add_argument("--directas", type=int, default=400)
    ap.add_argument("--wikipedia", action="store_true", help="trazas con Wikipedia real (necesita internet y maestro)")
    ap.add_argument("--simular", action="store_true")
    a = ap.parse_args()
    rnd = random.Random(config.SEMILLA)
    ejemplos = trazas_viaje(a.viajes, rnd) + trazas_calculo(a.calculos, rnd)
    ejemplos += directas(leer_jsonl(config.DATOS / "etiquetas.jsonl"), a.directas, rnd)
    if a.wikipedia:
        ejemplos += trazas_wikipedia(Maestro(simular=a.simular), rnd)
    n = escribir_jsonl(config.DATOS / "ej_herramientas.jsonl", ejemplos)
    print(f"{n} ejemplos de herramientas y lógica")


if __name__ == "__main__":
    main()
