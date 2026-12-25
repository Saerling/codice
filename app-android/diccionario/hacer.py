"""Hace app/src/main/assets/es.dic, el diccionario del corrector.

Une los diccionarios de español de RLA-ES (los de LibreOffice) de España, Colombia, México y Argentina, con todas sus
formas (plurales, conjugaciones, verbos con pronombres), en un grafo compacto. Cada palabra lleva de 0 a 3 según lo
común que es, para ordenar las sugerencias.

  npm pack dictionary-es dictionary-es-co dictionary-es-mx dictionary-es-ar   (y descomprimir cada uno en d_*/)
  pip download wordfreq --no-deps                                             (y descomprimir en wf/)
  python3 hacer.py CARPETA salida.dic
"""
import glob, gzip, os, re, struct, sys
import msgpack

raiz, salida = sys.argv[1], sys.argv[2]


def expandir(carpeta):
    afijos, tipo = {}, {}
    for l in open(carpeta + '/index.aff', encoding='utf8'):
        p = l.split()
        if len(p) < 4 or p[0] not in ('SFX', 'PFX'): continue
        if len(p) == 4:
            tipo[p[1]] = (p[0], p[2] == 'Y'); afijos.setdefault(p[1], [])
        else:
            a = p[3].split('/')
            c = p[4] if len(p) > 4 else '.'
            afijos[p[1]].append(('' if p[2] == '0' else p[2], '' if a[0] == '0' else a[0], a[1] if len(a) > 1 else '',
                                 None if c == '.' else re.compile(c + '$' if p[0] == 'SFX' else '^' + c)))

    def poner(w, f):
        for q, pon, mas, c in afijos[f]:
            if c and not c.search(w): continue
            if tipo[f][0] == 'SFX':
                if not w.endswith(q): continue
                yield (w[:-len(q)] if q else w) + pon, mas
            else:
                if not w.startswith(q): continue
                yield pon + w[len(q):], mas

    todas = set()
    for i, l in enumerate(open(carpeta + '/index.dic', encoding='utf8')):
        w, _, marcas = l.strip().partition('/')
        if i == 0 or not w: continue
        formas = [(w, True)]
        for f in marcas:
            if tipo.get(f, ('',))[0] == 'SFX':
                for x, mas in poner(w, f):
                    formas.append((x, tipo[f][1]))
                    for g in mas:
                        if tipo.get(g, ('',))[0] == 'SFX': formas += [(y, tipo[g][1]) for y, _m in poner(x, g)]
        todas.update(x for x, _ in formas)
        for f in marcas:
            if tipo.get(f, ('',))[0] == 'PFX':
                for x, cruza in formas:
                    if cruza: todas.update(y for y, _m in poner(x, f))
    return todas


palabras = set()
for d in glob.glob(raiz + '/d_*/package'): palabras |= expandir(d)
palabras |= set(open(os.path.join(os.path.dirname(os.path.abspath(__file__)), 'extra.txt'), encoding='utf8').read().split())  # las que les faltan a los cuatro
palabras = {w for w in palabras if w.isalpha() and len(w) < 32}

comun = {}
cubos = msgpack.unpackb(gzip.open(raiz + '/wf/wordfreq/data/large_es.msgpack.gz').read(), raw=False)[1:]
for cB, lista in enumerate(cubos):
    for w in lista: comun[w] = 3 if cB <= 450 else 2 if cB <= 550 else 1
clase = lambda w: comun.get(w.lower(), 0)

# Grafo mínimo, palabra por palabra en orden (Daciuk). Nodo = {letra: (nodo, fin, clase)}
letras = sorted({c for w in palabras for c in w})
num = {c: i for i, c in enumerate(letras)}
assert len(letras) < 128
registro, pila, previa = {}, [{}], ''


def cerrar(hasta):
    while len(pila) - 1 > hasta:
        n = pila.pop()
        clave = tuple(sorted((c, id(v[0]), v[1], v[2]) for c, v in n.items()))
        n = registro.setdefault(clave, n)
        c = previa[len(pila) - 1]
        pila[-1][c] = (n,) + pila[-1][c][1:]


for w in sorted(palabras):
    k = 0
    while k < min(len(w), len(previa)) and w[k] == previa[k]: k += 1
    cerrar(k)
    for i in range(k, len(w)):
        n = {}
        ultimo = i == len(w) - 1
        pila[-1][w[i]] = (n, ultimo, clase(w) if ultimo else 0)
        pila.append(n)
    previa = w
cerrar(0)

# Cada arista en 32 bits: destino (21) · letra (7) · clase (2) · fin de palabra (1) · última hermana (1). 0 = sin hijos.
lugar, orden, total = {}, [], 1
cola = [pila[0]]
while cola:
    n = cola.pop()
    if id(n) in lugar or not n: continue
    lugar[id(n)] = total; total += len(n); orden.append(n)
    cola += [v[0] for v in n.values()]
assert total < 1 << 21, total
b = bytearray(struct.pack('>I', 0))
for n in orden:
    for i, c in enumerate(sorted(n)):
        h, fin, cl = n[c]
        b += struct.pack('>I', (lugar[id(h)] if h else 0) << 11 | num[c] << 4 | cl << 2 | fin << 1 | (i == len(n) - 1))
with open(salida, 'wb') as f:
    f.write(b'CDIC1' + bytes([len(letras)]) + ''.join(letras).encode('utf-16-be') + struct.pack('>I', total) + b)
print(len(palabras), 'palabras,', len(orden), 'nodos,', total, 'aristas,', len(b) // 1024, 'KB')
