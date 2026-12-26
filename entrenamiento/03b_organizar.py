"""Paso 3b · Ejemplos para ordenar apuntes de worldbuilding en fichas (la plantilla «organizar»).

Sin modelo maestro: se arman apuntes inventados de varias formas y se sabe de antemano la respuesta.
Salida: datos/ej_organizar.jsonl
"""
from __future__ import annotations

import random

import config
from comun import ejemplo, escribir_jsonl, llenar

NOMBRES = ["Kaelen", "Ilse", "Maren", "Tobías", "Neria", "Bruno", "Salma", "Orel", "Vania", "Ciro", "Alma", "Dorian"]
OFICIOS = ["herrera", "cartógrafo", "curandera", "guardia", "escribana", "pescador"]
LUGARES = ["Aldea Alta", "Puerto Ceniza", "Valle Hondo", "Torre de Sal", "Bosque Quieto"]
SISTEMAS = [("Círculos", ["Se dibujan con el dedo.", "Gastan calor del cuerpo."]), ("Cantos", ["Solo funcionan en voz alta.", "De noche pesan el doble."])]


def apuntes(rnd: random.Random):
    nombre, oficio, edad, lugar = rnd.choice(NOMBRES), rnd.choice(OFICIOS), rnd.randint(6, 70), rnd.choice(LUGARES)
    sistema, reglas = rnd.choice(SISTEMAS)
    anio = rnd.randint(1, 300)
    texto = rnd.choice([
        f"{nombre} tiene {edad} años y trabaja como {oficio} en {lugar}. La magia se llama {sistema}: {reglas[0].lower()} {reglas[1]} En el año {anio} ardió {lugar}.",
        f"- {nombre}: {oficio}, {edad} años, vive en {lugar}\n- {sistema} (magia). {reglas[0]} {reglas[1]}\n- Año {anio}: arde {lugar}",
        f"Sobre {lugar}: allí vive {nombre}, {oficio} de {edad} años.\n{sistema}\n{reglas[0]}\n{reglas[1]}\n{lugar} ardió en el año {anio}.",
    ])
    salida = {
        "fichas": [
            {"nombre": nombre, "tipo": "personaje", "descripcion": f"{oficio.capitalize()} de {lugar}.", "campos": [{"campo": "Edad", "valor": str(edad)}], "reglas": []},
            {"nombre": lugar, "tipo": "lugar", "descripcion": f"Donde vive {nombre}.", "campos": [], "reglas": []},
            {"nombre": sistema, "tipo": "sistema", "descripcion": "Sistema de magia.", "campos": [], "reglas": reglas},
        ],
        "eventos": [{"titulo": f"Arde {lugar}", "momento": f"Año {anio}"}],
    }
    # No siempre salen los tres, y a veces alguno ya existe: que no aprenda a repetir siempre lo mismo.
    partes = rnd.choice(["todo", "todo", "persona", "magia", "nada"])
    existentes = ""
    if partes == "persona":
        texto = f"{nombre} es {oficio} y tiene {edad} años."
        salida = {"fichas": [{"nombre": nombre, "tipo": "personaje", "descripcion": f"{oficio.capitalize()}.", "campos": [{"campo": "Edad", "valor": str(edad)}], "reglas": []}], "eventos": []}
        existentes = rnd.choice(["", nombre, lugar])
    elif partes == "magia":
        texto = f"{sistema}: {reglas[0]} {reglas[1]}"
        salida = {"fichas": [{"nombre": sistema, "tipo": "sistema", "descripcion": "Sistema de magia.", "campos": [], "reglas": reglas}], "eventos": []}
    elif partes == "nada":
        texto = rnd.choice(["Revisar el ritmo del capítulo y acortar diálogos.", "Ideas pendientes: pensar un título mejor."])
        salida = {"fichas": [], "eventos": []}
    return texto, existentes, salida


def main(cuantos: int = 400):
    rnd = random.Random(config.SEMILLA)
    ejemplos = []
    for _ in range(cuantos):
        texto, existentes, salida = apuntes(rnd)
        ejemplos.append(ejemplo(llenar("organizar", proyecto="Novela · Fantasía.", existentes=existentes, texto=texto), salida, "organizar"))
    n = escribir_jsonl(config.DATOS / "ej_organizar.jsonl", ejemplos)
    print(f"{n} ejemplos de organizar")


if __name__ == "__main__":
    main()
