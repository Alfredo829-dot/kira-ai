"""Helpers para editar Java: quitar métodos por firma (conteo de llaves) y reemplazos exactos."""
import re, sys
def drop_block(src, sig):
    i = src.find(sig)
    if i < 0: raise SystemExit("no encontré: " + sig)
    # inicio de línea (incluye comentario /** */ justo arriba)
    ls = src.rfind("\n", 0, i) + 1
    prev = src.rfind("\n", 0, ls - 1) + 1
    if src[prev:ls].strip().startswith("/**") and src[prev:ls].strip().endswith("*/"): ls = prev
    j = src.find("{", i); depth = 0; k = j
    while True:
        c = src[k]
        if c == '"':
            k += 1
            while src[k] != '"':
                if src[k] == '\\': k += 1
                k += 1
        elif c == "'":
            k += 1
            while src[k] != "'":
                if src[k] == '\\': k += 1
                k += 1
        elif c == '{': depth += 1
        elif c == '}':
            depth -= 1
            if depth == 0: break
        k += 1
    e = src.find("\n", k) + 1
    # si después hay ';' (clase anónima/campo) incluirlo
    return src[:ls] + src[e:]
def rep(src, a, b, count=1):
    if a not in src: raise SystemExit("no encontré texto: " + a[:80])
    return src.replace(a, b, count)
def drop_line(src, needle):
    lines = src.split("\n"); out = [l for l in lines if needle not in l]
    if len(out) == len(lines): raise SystemExit("no encontré línea: " + needle)
    return "\n".join(out)
