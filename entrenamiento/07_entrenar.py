"""Paso 7 · Entrenar la Musa (LoRA sobre Gemma 4) con Unsloth.

Necesita GPU: Kaggle (T4/P100, gratis) o Colab. Gemma 4 E2B con LoRA entra en
8–10 GB de VRAM; E4B en 4 bits (QLoRA) en unos 10 GB.

  python 07_entrenar.py                       # E2B (lo que corre en el celular)
  BASE=unsloth/gemma-4-E4B-it python 07_entrenar.py --4bit

Salida:
  salida/lora/            adaptador LoRA (pequeño, para guardar o compartir)
  salida/musa-merged/     modelo completo en 16 bits (lo convierte el paso 9)
"""
from __future__ import annotations

import argparse

import config


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--4bit", dest="cuatro", action="store_true", help="QLoRA (recomendado para E4B)")
    ap.add_argument("--pasos", type=int, default=0, help="limitar pasos (0 = usar épocas)")
    a = ap.parse_args()

    from unsloth import FastModel
    from unsloth.chat_templates import train_on_responses_only
    from datasets import load_dataset
    from trl import SFTConfig, SFTTrainer

    modelo, tok = FastModel.from_pretrained(
        model_name=config.BASE,
        max_seq_length=config.MAX_SEQ,
        load_in_4bit=a.cuatro,
        full_finetuning=False,
    )
    modelo = FastModel.get_peft_model(
        modelo,
        finetune_vision_layers=False,      # solo texto
        finetune_language_layers=True,
        finetune_attention_modules=True,
        finetune_mlp_modules=True,
        r=config.LORA_R,
        lora_alpha=config.LORA_R,
        lora_dropout=0,
        bias="none",
        random_state=config.SEMILLA,
    )

    def formatear(lote):
        textos = []
        for msgs in lote["messages"]:
            try:
                t = tok.apply_chat_template(msgs, tokenize=False, add_generation_prompt=False)
            except Exception:  # noqa: BLE001  (por si la plantilla no acepta rol "system")
                sis, resto = msgs[0]["content"], msgs[1:]
                resto = [{**resto[0], "content": sis + "\n\n" + resto[0]["content"]}] + resto[1:]
                t = tok.apply_chat_template(resto, tokenize=False, add_generation_prompt=False)
            textos.append(t.removeprefix("<bos>"))
        return {"text": textos}

    datos = load_dataset("json", data_files={"train": str(config.DATOS / "entrenamiento.jsonl"),
                                             "validation": str(config.DATOS / "validacion.jsonl")})
    datos = datos.map(formatear, batched=True, remove_columns=[c for c in datos["train"].column_names if c != "messages"])

    args = dict(
        dataset_text_field="text",
        per_device_train_batch_size=1,
        gradient_accumulation_steps=8,
        warmup_steps=20,
        learning_rate=config.LR,
        logging_steps=10,
        optim="adamw_8bit",
        weight_decay=0.001,
        lr_scheduler_type="cosine",
        seed=config.SEMILLA,
        output_dir=str(config.SALIDA / "checkpoints"),
        save_steps=200,
        save_total_limit=2,
        report_to="none",
    )
    if a.pasos:
        args["max_steps"] = a.pasos
    else:
        args["num_train_epochs"] = config.EPOCAS

    entrenador = SFTTrainer(model=modelo, tokenizer=tok, train_dataset=datos["train"], eval_dataset=datos["validation"],
                            args=SFTConfig(**args))
    # Solo se aprende de las respuestas de la Musa, no de los prompts.
    entrenador = train_on_responses_only(entrenador, instruction_part="<|turn>user\n", response_part="<|turn>model\n")
    entrenador.train()

    config.SALIDA.mkdir(parents=True, exist_ok=True)
    modelo.save_pretrained(str(config.SALIDA / "lora"))
    tok.save_pretrained(str(config.SALIDA / "lora"))
    modelo.save_pretrained_merged(str(config.SALIDA / "musa-merged"), tok, save_method="merged_16bit")
    print("Listo:", config.SALIDA / "musa-merged")


if __name__ == "__main__":
    main()
