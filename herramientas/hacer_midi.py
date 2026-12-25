"""Escribe prueba.mid: una canción propia de 24 compases con seis instrumentos, para probar la importación."""
import struct
import sys

DIV = 480


def var(n):
    b = [n & 127]
    while n := n >> 7:
        b.append(n & 127 | 128)
    return bytes(reversed(b))


def pista(nombre, canal, programa, notas, volumen=100, lado=64):
    ev = [(0, 0, b"\xff\x03" + var(len(nombre)) + nombre.encode())]
    if canal is not None:
        ev += [(0, 1, bytes([0xC0 | canal, programa])), (0, 1, bytes([0xB0 | canal, 7, volumen])), (0, 1, bytes([0xB0 | canal, 10, lado]))]
    for t, l, n, v in notas:
        ev += [(round(t * DIV), 3, bytes([0x90 | canal, n, v])), (round((t + l) * DIV) - 10, 2, bytes([0x80 | canal, n, 0]))]
    s, antes = b"", 0
    for t, _, d in sorted(ev, key=lambda e: e[:2]):
        s += var(t - antes) + d
        antes = t
    s += b"\0\xff\x2f\0"
    return b"MTrk" + struct.pack(">I", len(s)) + s


acordes = [(57, 60, 64), (53, 57, 60), (48, 52, 55), (55, 59, 62)]
raices = [33, 29, 36, 31]
bajo, piano, cuerdas, melodia, guitarra, bateria = [], [], [], [], [], []
frase = [(0, 76, 1.5), (1.5, 74, .5), (2, 72, 1), (3, 74, 1), (4, 72, 1.5), (5.5, 69, .5), (6, 67, 2), (8, 67, 1), (9, 72, 1), (10, 76, 1.5), (11.5, 74, .5), (12, 74, 3)]
for c in range(24):
    t, a, r = c * 4, acordes[c % 4], raices[c % 4]
    if c >= 4:
        for k, p in enumerate((0, .75, 1.5, 2, 2.75, 3.5)):
            bajo.append((t + p, .45, r + (12 if k in (2, 5) else 0), 100 if k % 3 == 0 else 80))
        for p in range(8):
            bateria.append((t + p / 2, .1, 46 if p == 7 else 42, 90 if p % 2 == 0 else 60))
        bateria += [(t, .1, 36, 120), (t + 2, .1, 36, 110), (t + 2.75, .1, 36, 90), (t + 1, .1, 38, 115), (t + 3, .1, 38, 115)]
        if c % 8 == 7:
            bateria += [(t + 3 + i / 4, .1, n, 105) for i, n in enumerate((50, 48, 45, 41))]
    for n in a:
        piano += [(t, 1.4, n + 12, 80), (t + 1.5, .9, n + 12, 66), (t + 2.5, 1.4, n + 12, 72)]
        if c >= 8:
            cuerdas.append((t, 4, n + 12, 64))
    if c >= 12:
        for p in range(8):
            guitarra.append((t + p / 2, .4, a[p % 3] + 12, 70))
for v in (8, 12, 16, 20):
    melodia += [(v * 4 + t, l, n, 96) for t, n, l in frase]
tempo = b"\0\xff\x51\x03" + (60000000 // 104).to_bytes(3, "big") + b"\0\xff\x58\x04\x04\x02\x18\x08\0\xff\x2f\0"
trozos = [b"MTrk" + struct.pack(">I", len(tempo)) + tempo, pista("Bajo", 1, 33, bajo, 104), pista("Piano", 0, 0, piano, 88, 50), pista("Cuerdas", 2, 48, cuerdas, 70, 84),
          pista("Guitarra", 3, 25, guitarra, 72, 100), pista("Flauta", 4, 73, melodia, 96), pista("Bateria", 9, 0, bateria, 104)]
open(sys.argv[1] if len(sys.argv) > 1 else "prueba.mid", "wb").write(b"MThd" + struct.pack(">IHHH", 6, 1, len(trozos), DIV) + b"".join(trozos))
