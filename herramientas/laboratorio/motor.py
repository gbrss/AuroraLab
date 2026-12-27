"""El motor de AuroraLab desde Python, para medirlo."""
import ctypes as C
import pathlib
import subprocess
import tempfile

import numpy as np

AQUI = pathlib.Path(__file__).resolve().parent
MOTOR = AQUI.parent.parent / "engine"
F, P, D, I = C.c_float, C.c_void_p, C.c_double, C.c_int
MAQUINAS = ["", "acida", "pulso", "prisma", "velo", "cobre", "giro", "fibra", "marea", "pixel", "cinta"]
EFECTOS = ["", "Compresor", "Distorsión", "Bits", "Autofiltro", "Coro", "Trémolo", "Flanger", "Fases", "Retardo", "Sala", "Limitador",
           "Ecualizador", "Octavador", "Vibrato", "Paneo", "Filtro", "Cabina", "Vinilo", "Peine", "Anillo", "Anchura", "Puerta", "Transitorios", "Pliegue"]
# Las perillas con que parte cada efecto en la app.
PARTIDA = {1: (.5, .5, .5, .5), 2: (.5, .5, 0, 1), 3: (.45, .5, 1, 1), 4: (.4, .5, .72, .82), 5: (.4, .5, .5, .5), 6: (.5, .6, 0, .25), 7: (.25, .55, .8, .6),
           8: (.3, .6, .45, .7), 9: (4 / 7, .45, .6, .4), 10: (.45, .5, .4, .4), 11: (.4, .8, .4), 12: (.55, .7, .5, .5), 13: (.6, 0, 0, .8), 14: (.65, .4, 0),
           15: (.35, .8, 0, .5), 16: (.6, .4, 0, 0), 17: (.5, .5, .5, 1), 18: (.5, .35, .4, .5), 19: (.4, .8, .25, .5), 20: (.5, 0, .4, .6), 21: (.65, .3, .4),
           22: (0, 2 / 3, .25, 1), 23: (.75, .5, .5), 24: (.45, .5, .75, .8)}
VOLUMEN, PAN, GRAVES, MEDIOS, AGUDOS, ECO, ESPACIO, MUDO, EFECTO1, EFECTO2 = 96, 97, 98, 99, 100, 101, 102, 103, 104, 110


def compilar(fuentes=MOTOR):
    """Compila el motor y lo carga. Con otra carpeta se compara contra otra versión."""
    so = pathlib.Path(tempfile.mkdtemp()) / "motor.so"
    subprocess.run(["g++", "-std=c++17", "-O3", "-fPIC", "-shared", f"-I{fuentes}/include", f"-I{fuentes}/src", str(AQUI / "puente.cpp"), *map(str, sorted(pathlib.Path(fuentes, "src").glob("*.cpp"))), "-o", str(so)], check=True)
    b = C.CDLL(str(so))
    b.m_crear.restype = P
    b.m_crear.argtypes = [D]
    b.g_crear.restype, b.g_nota.restype = P, D
    for f, a in dict(g_crear=[C.POINTER(F), I, I, D], g_borrar=[P], g_nota=[P, I, I], g_bucle=[P, I, I, C.POINTER(D)], g_golpes=[P, F, C.POINTER(I), I], m_zonas=[P, I, C.POINTER(P), C.POINTER(D), I], m_borrar=[P], m_tipo=[P, I, I], m_param=[P, I, I, F], m_formulas=[P, I, C.c_char_p, C.c_char_p], m_on=[P, I, I, F], m_off=[P, I, I], m_render=[P, C.POINTER(F), I],
                     m_tempo=[P, F], m_tocar=[P, D], m_detener=[P], m_silencio=[P], m_patron=[P, I, I, C.POINTER(F), I, C.POINTER(F), I],
                     efecto=[D, I, C.POINTER(F), C.POINTER(F), I, C.POINTER(F), I], espacio=[D, F, F, F, C.POINTER(F), I, C.POINTER(F), I]).items():
        getattr(b, f).argtypes = a
    return b


_b = None


def biblioteca():
    global _b
    if _b is None:
        _b = compilar()
    return _b


def _f(a):
    return a.ctypes.data_as(C.POINTER(F))


class Grabacion:
    """Un sonido listo para el motor. x va de -1 a 1, con una columna por canal."""
    def __init__(self, x, fs, b=None):
        self.b = b or biblioteca()
        x = np.ascontiguousarray(np.atleast_2d(np.asarray(x, np.float32).T).T, np.float32)
        self.n, self.canales, self.fs = len(x), x.shape[1], fs
        self.g = self.b.g_crear(_f(x), self.n, self.canales, fs)

    def __del__(self):
        self.b.g_borrar(self.g)

    def nota(self, desde=0, hasta=0):
        return self.b.g_nota(self.g, desde, hasta)

    def bucle(self, desde=0, hasta=0):
        r = (D * 4)()
        self.b.g_bucle(self.g, desde, hasta, r)
        return int(r[0]), int(r[1]), r[2], r[3]

    def golpes(self, sensibilidad=.5):
        r = (I * 4096)()
        return list(r[:self.b.g_golpes(self.g, sensibilidad, r, 4096)])


ZONA = dict(desde=0, hasta=127, suave=0, fuerte=127, raiz=60, afinar=0, volumen=1, lado=0, inicio=0, fin=0, bucle=0, bucleA=0, bucleB=0, cruce=0, alReves=0, vuelta=0, vueltas=1, grupo=0, caida=0)


class Motor:
    def __init__(self, fs=48000, bloque=192, b=None):
        self.b = b or biblioteca()
        self.fs, self.bloque, self.m = fs, bloque, None
        self.m = self.b.m_crear(fs)

    def __del__(self):
        if self.m:
            self.b.m_borrar(self.m)

    def tipo(self, t, pista=0):
        self.b.m_tipo(self.m, pista, MAQUINAS.index(t) if isinstance(t, str) else t)
        return self

    def param(self, i, v, pista=0):
        self.b.m_param(self.m, pista, i, v)
        return self

    def efecto(self, n, lugar=0, perillas=None, pista=0):
        n = EFECTOS.index(n) if isinstance(n, str) else n
        base = (EFECTO1 if pista < 14 else 9) + 6 * lugar
        self.param(base, n / 100, pista)
        for i, v in enumerate(perillas or PARTIDA[n]):
            self.param(base + 1 + i, v, pista)
        return self

    def zonas(self, zonas, pista=0):
        """Cada zona es un diccionario con su grabación en "audio" y lo que cambie respecto de ZONA."""
        v = np.array([[z.get(k, d) for k, d in ZONA.items()] for z in zonas], np.float64).ravel()
        self.b.m_zonas(self.m, pista, (P * len(zonas))(*[z["audio"].g for z in zonas]), v.ctypes.data_as(C.POINTER(D)), len(zonas))
        return self

    def preset(self, q, pista=0):
        self.tipo(q["num"], pista)
        for i, v in q["valores"].items():
            self.param(i, v, pista)
        if q["una"] != "-":
            assert self.b.m_formulas(self.m, pista, q["una"].encode(), q["otra"].encode()) == -1, q["nombre"]
        return self

    def on(self, n, fuerza=.8, pista=0):
        self.b.m_on(self.m, pista, n, fuerza)
        return self

    def off(self, n, pista=0):
        self.b.m_off(self.m, pista, n)
        return self

    def oir(self, seg=None, cuadros=None):
        """Lo que suena en ese tiempo: una fila por muestra, izquierda y derecha."""
        n = cuadros if cuadros is not None else int(round(seg * self.fs))
        x = np.zeros((n, 2), np.float32)
        for i in range(0, n, self.bloque):
            self.b.m_render(self.m, C.cast(x.ctypes.data + i * 8, C.POINTER(F)), min(self.bloque, n - i))
        return x

    def patron(self, notas, puntos=(), compases=1, pista=0):
        a, b = np.array(notas, np.float32).ravel(), np.array(puntos, np.float32).ravel()
        self.b.m_patron(self.m, pista, compases, _f(a), len(notas), _f(b), len(puntos))
        return self

    def tocar(self, desde=0., tempo=124):
        self.b.m_tempo(self.m, tempo)
        self.b.m_tocar(self.m, desde)
        return self


def efecto(n, perillas=None, x=None, seg=5, fs=48000, b=None):
    """Pasa un sonido por un efecto suelto. Sin sonido, da su respuesta a un golpe."""
    n = EFECTOS.index(n) if isinstance(n, str) else n
    x = np.array([[1, 1]], np.float32) if x is None else np.ascontiguousarray(x, np.float32)
    o, p = np.zeros((int(seg * fs), 2), np.float32), np.array(list(perillas or PARTIDA[n]) + [0] * 4, np.float32)[:4].copy()
    (b or biblioteca()).efecto(fs, n, _f(p), _f(o), len(o), _f(x), len(x))
    return o.astype(float)


def espacio(tam=.45, distancia=0., apagado=.4, x=None, seg=5, fs=48000, b=None):
    x = np.array([[1, 1]], np.float32) if x is None else np.ascontiguousarray(x, np.float32)
    o = np.zeros((int(seg * fs), 2), np.float32)
    (b or biblioteca()).espacio(fs, tam, distancia, apagado, _f(o), len(o), _f(x), len(x))
    return o.astype(float)


def presets(clave=None):
    """Los de fábrica. presets.tsv lo escribe la app al dibujar sus capturas."""
    r = []
    for linea in (AQUI / "presets.tsv").read_text("utf-8").splitlines():
        c, n, nombre, v, una, otra = linea.split("\t")
        r.append(dict(clave=c, num=int(n), nombre=nombre, valores={int(a): float(b) for a, b in (x.split("=") for x in v.split(","))}, una=una, otra=otra))
    return [q for q in r if clave in (None, q["clave"])]


def db(x):
    return 20 * np.log10(np.maximum(np.abs(x), 1e-12))


def rms(x):
    return float(np.sqrt(np.mean(np.square(x, dtype=np.float64))))
