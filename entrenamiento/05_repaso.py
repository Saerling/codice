"""Paso 5 · Repaso: que la Musa no olvide lo que ya sabe (lógica, ciencia, oficio).

Ajustar un modelo pequeño con datos muy concretos puede hacerle "olvidar" cosas
generales. Para evitarlo, el MISMO modelo base responde preguntas generales
(preguntas_repaso.txt + las que añadas) y esas respuestas se mezclan en el
entrenamiento. Así se conserva su conocimiento sin usar datos de terceros.

Necesita GPU (Kaggle/Colab). Con --simular escribe respuestas vacías de prueba.
Salida: datos/ej_repaso.jsonl
"""
from __future__ import annotations

import argparse

import config
from comun import escribir_jsonl, sistema


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--preguntas", default=str(config.RAIZ / "preguntas_repaso.txt"))
    ap.add_argument("--simular", action="store_true")
    ap.add_argument("--max-nuevos", type=int, default=700)
    a = ap.parse_args()
    preguntas = [l.strip() for l in open(a.preguntas, encoding="utf-8") if l.strip() and not l.startswith("#")]

    if a.simular:
        respuestas = [f"(respuesta de repaso simulada para: {q})" for q in preguntas]
    else:
        from unsloth import FastModel
        modelo, tok = FastModel.from_pretrained(model_name=config.BASE, max_seq_length=4096, load_in_4bit=True)
        FastModel.for_inference(modelo)
        respuestas = []
        for q in preguntas:
            msgs = [{"role": "system", "content": sistema()}, {"role": "user", "content": q}]
            ent = tok.apply_chat_template(msgs, add_generation_prompt=True, return_tensors="pt", return_dict=True).to(modelo.device)
            out = modelo.generate(**ent, max_new_tokens=a.max_nuevos, temperature=0.3, do_sample=True)
            respuestas.append(tok.decode(out[0][ent["input_ids"].shape[1]:], skip_special_tokens=True).strip())

    filas = [{"tarea": "repaso", "messages": [{"role": "system", "content": sistema()}, {"role": "user", "content": q},
                                               {"role": "assistant", "content": r}]} for q, r in zip(preguntas, respuestas) if r]
    n = escribir_jsonl(config.DATOS / "ej_repaso.jsonl", filas)
    print(f"{n} ejemplos de repaso")


if __name__ == "__main__":
    main()
