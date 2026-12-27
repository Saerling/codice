"""Piezas compartidas: prompts de la app, formato de ejemplos, maestro y herramientas.

Las funciones de herramientas (formatear, viaje, calcular) replican EXACTAMENTE
el texto que devuelve la app (Realismo.kt / Calculadora.kt), porque el modelo
aprende a leer esos resultados.
"""
from __future__ import annotations

import ast
import json
import math
import operator
import random
import re
import unicodedata
from pathlib import Path
from typing import Iterable

import config

# --------------------------------------------------------------------------
# Prompts y ejemplos
# --------------------------------------------------------------------------

_cache: dict[str, str] = {}


def plantilla(nombre: str) -> str:
    if nombre not in _cache:
        _cache[nombre] = (config.PROMPTS_APP / f"{nombre}.txt").read_text(encoding="utf-8")
    return _cache[nombre]


def llenar(nombre: str, **valores: str) -> str:
    t = plantilla(nombre)
    for k, v in valores.items():
        t = t.replace("{{" + k + "}}", v)
    faltan = re.findall(r"\{\{(\w+)\}\}", t)
    if faltan:
        raise ValueError(f"Faltan valores para {nombre}: {faltan}")
    return t


def sistema() -> str:
    return plantilla("sistema")


def ejemplo(prompt: str, respuesta: str | dict, tarea: str, **meta) -> dict:
    """Un ejemplo de entrenamiento en formato chat (system/user/assistant)."""
    if isinstance(respuesta, dict):
        respuesta = json_compacto(respuesta)
    return {
        "tarea": tarea,
        "messages": [
            {"role": "system", "content": sistema()},
            {"role": "user", "content": prompt},
            {"role": "assistant", "content": respuesta},
        ],
        **meta,
    }


def json_compacto(d) -> str:
    return json.dumps(d, ensure_ascii=False, separators=(",", ":"))


def leer_jsonl(ruta: Path) -> list[dict]:
    if not ruta.exists():
        return []
    with ruta.open(encoding="utf-8") as f:
        return [json.loads(l) for l in f if l.strip()]


def escribir_jsonl(ruta: Path, filas: Iterable[dict]) -> int:
    ruta.parent.mkdir(parents=True, exist_ok=True)
    n = 0
    with ruta.open("w", encoding="utf-8") as f:
        for fila in filas:
            f.write(json.dumps(fila, ensure_ascii=False) + "\n")
            n += 1
    return n


def extraer_json(texto: str) -> dict | None:
    """Primer objeto {...} balanceado (igual que Json.extraerObjeto en la app)."""
    i = texto.find("{")
    while i >= 0:
        nivel, en_cadena, escape = 0, False, False
        for j in range(i, len(texto)):
            c = texto[j]
            if en_cadena:
                if escape:
                    escape = False
                elif c == "\\":
                    escape = True
                elif c == '"':
                    en_cadena = False
                continue
            if c == '"':
                en_cadena = True
            elif c == "{":
                nivel += 1
            elif c == "}":
                nivel -= 1
                if nivel == 0:
                    try:
                        v = json.loads(texto[i : j + 1])
                        return v if isinstance(v, dict) else None
                    except json.JSONDecodeError:
                        break
        i = texto.find("{", i + 1)
    return None


def normalizar(s: str) -> str:
    s = s.lower().replace("ñ", "\x01")
    s = "".join(c for c in unicodedata.normalize("NFD", s) if unicodedata.category(c) != "Mn")
    return s.replace("\x01", "ñ")


def recortar(s: str, maximo: int = config.MAX_CARACTERES_ESCENA) -> str:
    if len(s) <= maximo:
        return s
    corte = s.rfind(" ", 0, maximo)
    if corte <= maximo // 2:
        corte = maximo
    return s[:corte] + " […]"


# --------------------------------------------------------------------------
# Herramientas (réplica de la app)
# --------------------------------------------------------------------------

def formatear(v: float) -> str:
    """Igual que Calculadora.formatear (Kotlin)."""
    if math.isnan(v) or math.isinf(v):
        return str(v)
    if v == math.floor(v) and abs(v) < 1e15:
        return str(int(v))
    s = "%.6g" % v
    return s if "e" in s else s.rstrip("0").rstrip(".")


MEDIOS = [
    # clave, nombre, km/día mínimo, máximo, nota  (mismo orden que Realismo.kt)
    ("a pie", "a pie", 20.0, 35.0, "persona sana con poca carga, 6–8 horas de marcha"),
    ("ejercito", "ejército a pie", 15.0, 25.0, "tropas con bagaje y carros"),
    ("caballo", "a caballo", 35.0, 60.0, "varios días seguidos; el caballo necesita descanso y forraje"),
    ("galope", "galope sostenido", 60.0, 100.0, "solo uno o dos días; agota o mata al caballo"),
    ("relevos", "caballos de posta (relevos)", 100.0, 250.0, "mensajeros cambiando de caballo en postas"),
    ("carreta", "carreta o carro de bueyes", 15.0, 30.0, "por camino; mucho menos en barro o montaña"),
    ("carruaje", "carruaje", 40.0, 80.0, "camino bueno y cambio de caballos"),
    ("barco de vela", "barco de vela", 80.0, 250.0, "muy dependiente del viento y la corriente"),
    ("remo", "barca de remos / río abajo", 30.0, 80.0, "río abajo es más rápido que río arriba"),
]


def medio(nombre: str):
    n = normalizar(nombre)
    reglas = [
        (("posta", "relevo", "mensaj"), 4), (("galop",), 3), (("ejerc", "tropa"), 1),
        (("buey", "carreta", "carro"), 5), (("carruaj", "diligencia", "coche"), 6),
        (("remo", "barca", "rio"), 8), (("vela", "barco", "nave", "galeon"), 7),
        (("caball", "jinete", "montad"), 2), (("pie", "camin", "march"), 0),
    ]
    for claves, i in reglas:
        if any(k in n for k in claves):
            return MEDIOS[i]
    return None


def r1(x: float) -> float:
    """Un decimal, redondeando como Math.round de Kotlin."""
    return math.floor(x * 10 + 0.5) / 10


def viaje(km: float, dias: float, medio_nombre: str) -> str:
    m = medio(medio_nombre)
    if m is None:
        return f"Medio desconocido: '{medio_nombre}'. Medios conocidos: {', '.join(x[1] for x in MEDIOS)}."
    if km <= 0 or dias <= 0:
        return f"Datos no válidos (km={km}, días={dias})."
    _, nombre, kmin, kmax, nota = m
    ritmo = km / dias
    if ritmo > kmax * 1.5:
        ver = "INVEROSÍMIL: demasiado rápido"
    elif ritmo > kmax:
        ver = "DUDOSO: más rápido de lo habitual"
    elif ritmo < kmin * 0.5:
        ver = "LENTO: posible si hay paradas, mal tiempo o terreno difícil"
    else:
        ver = "VEROSÍMIL"
    return (f"{ver}. {formatear(km)} km en {formatear(dias)} días = {formatear(r1(ritmo))} km/día {nombre}. "
            f"Lo habitual: {formatear(kmin)}–{formatear(kmax)} km/día ({nota}), o sea entre "
            f"{formatear(r1(km / kmax))} y {formatear(r1(km / kmin))} días para esa distancia.")


_OPS = {ast.Add: operator.add, ast.Sub: operator.sub, ast.Mult: operator.mul, ast.Div: operator.truediv,
        ast.Mod: operator.mod, ast.Pow: operator.pow, ast.USub: operator.neg, ast.UAdd: operator.pos}
_FUNCS = {"sqrt": math.sqrt, "raiz": math.sqrt, "abs": abs, "ln": math.log, "log": math.log10, "log10": math.log10,
          "sin": math.sin, "sen": math.sin, "cos": math.cos, "tan": math.tan, "round": round, "redondear": round,
          "min": min, "max": max, "pow": math.pow}


def calcular(expr: str) -> str:
    """Igual que la herramienta 'calcular' de la app: 'expr = resultado'."""
    def ev(n):
        if isinstance(n, ast.Expression):
            return ev(n.body)
        if isinstance(n, ast.Constant) and isinstance(n.value, (int, float)):
            return float(n.value)
        if isinstance(n, ast.BinOp) and type(n.op) in _OPS:
            return _OPS[type(n.op)](ev(n.left), ev(n.right))
        if isinstance(n, ast.UnaryOp) and type(n.op) in _OPS:
            return _OPS[type(n.op)](ev(n.operand))
        if isinstance(n, ast.Name) and n.id in ("pi", "e"):
            return math.pi if n.id == "pi" else math.e
        if isinstance(n, ast.Call) and isinstance(n.func, ast.Name) and n.func.id in _FUNCS:
            return float(_FUNCS[n.func.id](*[ev(a) for a in n.args]))
        raise ValueError("expresión no permitida")
    arbol = ast.parse(expr.replace("^", "**").replace("×", "*").replace("÷", "/"), mode="eval")
    return f"{expr} = {formatear(ev(arbol))}"


def continuar_con_resultado(prompt: str, llamada: dict, resultado: str) -> str:
    """Lo que la app añade al prompt tras ejecutar una herramienta (Musa.conHerramientas)."""
    return f"{prompt}\n<llamada>{json_compacto(llamada)}</llamada>\n<resultado>{resultado}</resultado>"


# --------------------------------------------------------------------------
# Modelo maestro
# --------------------------------------------------------------------------

class Maestro:
    """Genera etiquetas con un modelo grande. --simular devuelve respuestas fijas para probar."""

    def __init__(self, simular: bool = False):
        self.simular = simular
        self._local = None

    def __call__(self, prompt: str, temperatura: float = 0.2) -> str:
        if self.simular:
            return self._simulado(prompt)
        if config.MAESTRO_BACKEND == "local":
            return self._generar_local(prompt, temperatura)
        import requests
        r = requests.post(
            f"{config.MAESTRO_URL.rstrip('/')}/chat/completions",
            headers={"Authorization": f"Bearer {config.MAESTRO_CLAVE}"},
            json={"model": config.MAESTRO_MODELO, "temperature": temperatura,
                  "messages": [{"role": "system", "content": sistema()}, {"role": "user", "content": prompt}]},
            timeout=600,
        )
        r.raise_for_status()
        return r.json()["choices"][0]["message"]["content"]

    def _generar_local(self, prompt: str, temperatura: float) -> str:
        if self._local is None:
            from unsloth import FastModel
            modelo, tok = FastModel.from_pretrained(model_name=config.MAESTRO_LOCAL, max_seq_length=8192, load_in_4bit=True)
            FastModel.for_inference(modelo)
            self._local = (modelo, tok)
        modelo, tok = self._local
        mensajes = [{"role": "system", "content": sistema()}, {"role": "user", "content": prompt}]
        entrada = tok.apply_chat_template(mensajes, add_generation_prompt=True, return_tensors="pt", return_dict=True).to(modelo.device)
        salida = modelo.generate(**entrada, max_new_tokens=900, temperature=max(temperatura, 0.01), do_sample=temperatura > 0)
        return tok.decode(salida[0][entrada["input_ids"].shape[1]:], skip_special_tokens=True)

    @staticmethod
    def _simulado(prompt: str) -> str:
        """Respuestas plausibles pero falsas: solo para probar el pipeline sin GPU."""
        nombres = re.findall(r"\b([A-ZÁÉÍÓÚÑ][a-záéíóúñ]{3,})\b", prompt.split("<escena", 1)[-1])
        frecuentes = [n for n in dict.fromkeys(nombres) if nombres.count(n) > 1][:3]
        if "Analiza la escena" in prompt:
            return json_compacto({"tarjeta": "Escena simulada.", "resumen": "Resumen simulado.", "pov": "narrador",
                                  "personajes": frecuentes, "lugar": "", "eventos": [],
                                  "nuevas": [{"nombre": n, "tipo": "personaje", "descripcion": "aparece en la escena"} for n in frecuentes]})
        if "Extrae los hechos" in prompt:
            frases = [f.strip() for f in re.split(r"(?<=[.!?])\s+", prompt.split("<escena", 1)[-1]) if len(f.split()) > 5]
            hechos = []
            for n in frecuentes[:2]:
                f = next((x for x in frases if n in x), None)
                if f:
                    hechos.append({"entidad": n, "texto": f[:80], "cita": f})
            return json_compacto({"hechos": hechos})
        if "<canon>" in prompt:
            return json_compacto({"lineas": [], "reglas": [], "huecos": []})
        if "Lee la escena como un lector" in prompt:
            return json_compacto({"observaciones": [{"tipo": "engancha", "texto": "El final deja una pregunta abierta."}], "pregunta_del_lector": "¿Qué pasará después?"})
        if "<resultado>" in prompt:
            res = prompt.rsplit("<resultado>", 1)[1].split("</resultado>")[0]
            return json_compacto({"respuesta": "Según la consulta: " + res[:200], "citas": [], "solo_en_fichas": []})
        return json_compacto({"respuesta": "Respuesta simulada.", "citas": [], "solo_en_fichas": []})


def barajar(lista: list, semilla: int = config.SEMILLA) -> list:
    r = random.Random(semilla)
    l = list(lista)
    r.shuffle(l)
    return l
