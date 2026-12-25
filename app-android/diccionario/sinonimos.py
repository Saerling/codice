"""Hace app/src/main/assets/sinonimos.txt a partir del tesauro de español de LibreOffice (OpenThesaurus-es, LGPL 2.1).

  curl -L -o th_es_v2.dat https://raw.githubusercontent.com/LibreOffice/dictionaries/master/es/th_es_v2.dat
  python3 sinonimos.py th_es_v2.dat ../app/src/main/assets/sinonimos.txt

Una palabra por línea: «palabra<TAB>sentido uno,otra;sentido dos,otra», sin las notas entre paréntesis.
"""
import re, sys

t = open(sys.argv[1], encoding='latin1').read().split('\n')[1:]
limpia = lambda s: re.sub(r'\s*\([^)]*\)', '', s).strip()
d, i = {}, 0
while i < len(t) and t[i].strip():
    w, n = t[i].rsplit('|', 1)
    n = int(n)
    w = limpia(w)
    grupos = []
    for l in t[i + 1:i + 1 + n]:
        g = [x for x in dict.fromkeys(limpia(x) for x in l.strip().split('|')[1:]) if x and x != w and not re.search(r'[,;\t()]', x)]
        if g and not any(set(g) <= set(o) for o in grupos): grupos.append(g)
    if grupos and w: d.setdefault(w, []).extend(grupos)
    i += n + 1
with open(sys.argv[2], 'w', encoding='utf8') as f:
    for w in sorted(d): f.write(w + '\t' + ';'.join(','.join(g) for g in d[w]) + '\n')
print(len(d), 'palabras')
