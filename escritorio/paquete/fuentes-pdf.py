#!/usr/bin/env python3
"""Reparte las fuentes variables en pesos fijos (400 y 700) para el PDF: PDFBox solo sabe usar el peso
de fábrica, que en Nunito, Lexend o JetBrains es finísimo. Uso: fuentes-pdf.py <res/font> <salida>"""
import sys
from pathlib import Path
from fontTools.ttLib import TTFont
from fontTools.varLib import instancer

origen, salida = Path(sys.argv[1]), Path(sys.argv[2])
salida.mkdir(parents=True, exist_ok=True)
for f in sorted(origen.glob("*.ttf")):
    if "fvar" not in TTFont(f):
        continue
    for peso in (400, 700):
        t = TTFont(f)
        ejes = {a.axisTag: a for a in t["fvar"].axes}
        fijos = {k: a.defaultValue for k, a in ejes.items()}
        if "wght" in ejes:
            fijos["wght"] = min(max(peso, ejes["wght"].minValue), ejes["wght"].maxValue)
        elif peso == 700:
            continue
        instancer.instantiateVariableFont(t, fijos, inplace=True)
        t.save(salida / f"{f.stem}-{peso}.ttf")
        print(f.stem, peso)
