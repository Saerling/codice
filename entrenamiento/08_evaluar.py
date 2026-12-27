"""Paso 8 · ¿Mejoró la Musa? Compara el modelo base con el entrenado.

Mide sobre datos/validacion.jsonl:
  · JSON válido          ¿la respuesta se puede leer en la app?
  · continuidad          ¿acierta el veredicto (ok / contradicción / duda / hueco)?
  · herramientas         ¿pide la herramienta correcta con los datos correctos?
  · entidades            F1 de nombres nuevos frente al maestro

  python 08_evaluar.py --modelo salida/musa-merged
  python 08_evaluar.py --modelo unsloth/gemma-4-E2B-it      # línea base
"""
from __future__ import annotations

import argparse
import json
from collections import defaultdict

import config
from comun import extraer_json, leer_jsonl, normalizar


def veredicto(d: dict | None) -> str:
    if not d or not isinstance(d.get("lineas"), list):
        return "invalido"
    chocan = {normalizar(str(x.get("choca", ""))) for x in d["lineas"] + (d.get("reglas") or []) if isinstance(x, dict)}
    return "contradiccion" if "si" in chocan else "duda" if "quiza" in chocan else "hueco" if d.get("huecos") else "ok"


def nombres(d: dict | None) -> set[str]:
    return {normalizar(n.get("nombre", "")) for n in (d or {}).get("nuevas", []) if isinstance(n, dict)}


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--modelo", default=str(config.SALIDA / "musa-merged"))
    ap.add_argument("--max", type=int, default=300)
    a = ap.parse_args()

    from unsloth import FastModel
    modelo, tok = FastModel.from_pretrained(model_name=a.modelo, max_seq_length=config.MAX_SEQ, load_in_4bit=True)
    FastModel.for_inference(modelo)

    def generar(msgs):
        ent = tok.apply_chat_template(msgs[:-1], add_generation_prompt=True, return_tensors="pt", return_dict=True).to(modelo.device)
        out = modelo.generate(**ent, max_new_tokens=700, do_sample=False)
        return tok.decode(out[0][ent["input_ids"].shape[1]:], skip_special_tokens=True)

    m = defaultdict(lambda: [0, 0])
    for e in leer_jsonl(config.DATOS / "validacion.jsonl")[: a.max]:
        t = e["tarea"]
        if t == "repaso":
            continue
        salida = generar(e["messages"])
        esperado_txt = e["messages"][-1]["content"]
        obtenido = extraer_json(salida)
        esperado = extraer_json(esperado_txt)
        m["json_valido"][0] += obtenido is not None
        m["json_valido"][1] += 1
        if t.startswith("continuidad") or t == "reglas_magia":
            m["continuidad"][0] += veredicto(obtenido) == veredicto(esperado)
            m["continuidad"][1] += 1
        elif t.endswith("_llamada"):
            ok = obtenido is not None and obtenido.get("herramienta") == (esperado or {}).get("herramienta")
            if ok and esperado.get("herramienta") in ("viaje", "calcular"):
                clave = "km" if esperado["herramienta"] == "viaje" else "expresion"
                ok = str(obtenido.get(clave)).replace(" ", "") == str(esperado.get(clave)).replace(" ", "")
            m["herramientas"][0] += ok
            m["herramientas"][1] += 1
        elif t == "analizar_escena":
            a_, b_ = nombres(obtenido), nombres(esperado)
            if a_ or b_:
                inter = len(a_ & b_)
                p = inter / len(a_) if a_ else 0
                r = inter / len(b_) if b_ else 0
                m["entidades_f1"][0] += 2 * p * r / (p + r) if p + r else 0
                m["entidades_f1"][1] += 1
    print(f"\nModelo: {a.modelo}")
    for k, (bien, total) in m.items():
        print(f"  {k:14s} {bien / max(total, 1):6.1%}   (n={total})")
    (config.SALIDA / "evaluacion.json").parent.mkdir(parents=True, exist_ok=True)
    with open(config.SALIDA / "evaluacion.json", "a", encoding="utf-8") as f:
        f.write(json.dumps({"modelo": a.modelo, **{k: v[0] / max(v[1], 1) for k, v in m.items()}}, ensure_ascii=False) + "\n")


if __name__ == "__main__":
    main()
