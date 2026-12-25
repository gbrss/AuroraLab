"""Mide el sonido del motor y avisa de lo que no está bien.

    pip install numpy scipy
    python3 herramientas/laboratorio/laboratorio.py            # todo
    python3 herramientas/laboratorio/laboratorio.py clics fibra  # una medición, una máquina

Cada medición marca con <<< lo que se sale de lo esperado. No reemplaza al oído: encuentra
clics, ruido digital, desbalances y volúmenes disparejos que después hay que escuchar.
"""
import sys
import time

import numpy as np
from scipy.ndimage import maximum_filter1d, median_filter
from scipy.signal import butter, lfilter, sosfilt

from motor import *

BAJOS = ("Durmiente", "Bajamar", "Bordón", "Subterráneo")


def base(q):
    return 36 if q["clave"] in ("acida", "pulso") else 60


def bloques(clave=None):
    """El audio debe ser idéntico con cualquier tamaño de bloque, sin corriente continua y parejo entre los lados."""
    def escena(q, b):
        m = Motor(bloque=b).preset(q)
        m.oir(cuadros=960)
        notas = [36] if q["clave"] in ("acida", "pulso") else [48, 55, 64]
        for n in notas:
            m.on(n)
        x = m.oir(cuadros=38400)
        for n in notas:
            m.off(n)
        return np.concatenate([x, m.oir(cuadros=57600)])

    for q in presets(clave):
        a = escena(q, 960)
        d = max(np.abs(escena(q, b) - a).max() for b in (64, 1, 37))
        s = a[9600:36000]
        dc, lados, mono = np.abs(s.mean(0)).max() / max(rms(s), 1e-9), db(rms(s[:, 0])) - db(rms(s[:, 1])), db(rms(s.mean(1))) - db(rms(s))
        mal = d > 1e-4 or dc > .03 and q["clave"] != "pulso" or abs(lados) > 2.2 or mono < -4
        print(f"{q['clave']:7}{q['nombre']:13} diferencia {d:.6f}  continua {dc:.3f}  lados {lados:5.2f} dB  en mono {mono:5.2f} dB{'  <<<' if mal else ''}")


def clics(clave=None):
    """Repetir una nota, robar una voz o soltar no debe agregar un golpe más agudo que el de la nota misma."""
    alto = butter(6, 7000, "hp", fs=48000, output="sos")

    def golpe(q, guion):
        """Pico sobre 7 kHz en los 10 ms que siguen a la acción, y en los 100 ms anteriores."""
        m, x, t = Motor().preset(q), [], 0
        x.append(m.oir(.1))
        for paso in guion:
            if paso == "!":
                t = sum(map(len, x))
            elif isinstance(paso, float):
                x.append(m.oir(paso))
            else:
                (m.on(paso[1], paso[2]) if paso[0] == "on" else m.off(paso[1]))
        y = np.abs(sosfilt(alto, np.concatenate(x).astype(float), axis=0)).max(1)
        return y[t:t + 480].max(), y[max(0, t - 4800):t - 60].max()

    for q in presets(clave):
        if q["clave"] == "pulso":
            continue
        n = base(q)
        limpia = golpe(q, ["!", ("on", n, .5), .3])[0]
        repite, r0 = golpe(q, [("on", n, 1.), .5, ("off", n), .001, "!", ("on", n, .3), .2])
        suelta, s0 = golpe(q, [("on", n, .9), .5, "!", ("off", n), .1])
        nota = f"{q['clave']:7}{q['nombre']:13} nota limpia {db(limpia):6.1f}  repetir {db(repite):6.1f} (antes {db(r0):6.1f})  soltar {db(suelta):6.1f} ({db(s0):6.1f})"
        mal = repite > 2 * max(limpia, r0) and repite > .0025 or suelta > 2 * s0 and suelta > .0025
        if q["clave"] != "acida":
            sola = golpe(q, ["!", ("on", n + 28, .2), .1])[0]
            roba, b0 = golpe(q, [p for i in range(8) for p in (("on", n + 3 * i, .9), .02)] + [.4, "!", ("on", n + 28, .2), .1])
            nota += f"  robar {db(roba):6.1f} ({db(b0):6.1f}, sola {db(sola):6.1f})"
            mal |= roba > 2 * max(b0, sola) and roba > .0025
        print(nota + ("  <<<" if mal else ""))


def ajeno(clave=None):
    """Ruido digital: lo que aparece a 48 kHz y no a 192. Fibra y los que llevan ruido no se pueden medir así."""
    def espectro(q, n, fs):
        m = Motor(fs).preset(q)
        m.on(n, .9)
        k = int(fs * 1.365333)
        x = m.oir(2.2)[int(fs * .5):, 0].astype(float)[:k]
        return (np.abs(np.fft.rfft(x * np.blackman(k))) / k)[:24576]

    for q in presets(clave):
        if q["clave"] in ("pulso", "pixel", "fibra"):
            continue
        fila = []
        for n in ((36, 48, 60) if q["clave"] == "acida" else (60, 84, 96, 108)):
            a, b = espectro(q, n, 48000), espectro(q, n, 192000)
            de_mas = np.where(a > 3 * maximum_filter1d(b, 31) + b.max() * 1e-6, a, 0)
            fila.append(10 * np.log10((de_mas ** 2).sum() / (a ** 2).sum() + 1e-14))
        ruido = q["clave"] in ("velo", "giro") or q["nombre"] in ("Taladro", "Bruma", "Marejada")
        print(f"{q['clave']:7}{q['nombre']:13}", " ".join(f"{v:7.1f}" for v in fila), "dB", "  <<<" if max(fila[:3]) > -55 and not ruido else "")


def escalones(clave=None):
    """Mover una perilla rápido no debe agregar agudos. Se usa un seno, donde cualquier escalón se nota."""
    alto = butter(8, 6000, "hp", fs=48000, output="sos")

    def mover(preparar, i):
        m = Motor()
        preparar(m)
        m.param(i, .9)
        m.oir(.1)
        m.on(48, 1.)
        m.oir(.6)
        x = [m.oir(.3)]
        for k in range(12):
            x.append(m.param(i, .9 - .7 * (k + 1) / 12).oir(.016))
        x.append(m.oir(.3))
        y = np.abs(sosfilt(alto, np.concatenate(x)[:, 0].astype(float)))
        return db(y[4800:14400].max()), db(y[14400:23616].max()), db(y[26400:].max())

    def con(tipo, **v):
        return lambda m: [m.tipo(tipo)] + [m.param(int(k[1:]), x) for k, x in v.items()]

    seno = con("prisma", p0=1, p1=1, p2=0, p3=0, p4=1, p5=0, p6=0, p7=0, p8=.5, p9=1, p12=0, p13=.8)
    casos = [("Prisma, volumen", seno, 13), ("Ácida, volumen", con("acida", p0=1, p1=0, p2=0, p5=0, p8=0, p10=1), 11), ("Ácida, corte", con("acida", p1=0, p2=0, p5=0, p8=0, p10=1), 0),
             ("Giro, volumen", con("giro", **{f"p{i}": float(i == 2) for i in range(9)}, p9=0, p11=0, p12=0, p14=0, p15=0), 16),
             ("Marea, volumen", con("marea", p0=0, p1=0, p3=0, p5=.3, p6=0, p7=0, p8=0, p10=1, p13=0), 15)]
    casos += [(n, seno, i) for n, i in (("Canal, volumen", VOLUMEN), ("Canal, lado", PAN), ("Graves", GRAVES), ("Medios", MEDIOS), ("Agudos", AGUDOS), ("Eco", ECO), ("Espacio", ESPACIO))]
    casos += [(f"{EFECTOS[n]}, perilla {k + 1}", lambda m, n=n: (seno(m), m.efecto(n)), EFECTO1 + 1 + k) for n in range(1, 25) for k in range(len(PARTIDA[n])) if (n, k) != (2, 2)]
    for nombre, preparar, i in casos:
        a, d, b = mover(preparar, i)
        print(f"{nombre:26} quieta {a:7.1f}  moviendo {d:7.1f}  después {b:7.1f} dB{'  <<<' if d > max(a, b) + 8 and d > -65 else ''}")


def frecuencias(clave=None):
    """El mismo sonido a 44,1, 48 y 96 kHz: igual volumen en cada zona, para que exportar no cambie nada."""
    def zonas(q, fs):
        m = Motor(fs).preset(q)
        m.oir(.05)
        notas = [36] if q["clave"] == "acida" else [36, 38, 42] if q["clave"] == "pulso" else [55, 60, 64]
        for n in notas:
            m.on(n)
        x = m.oir(1.5)
        for n in notas:
            m.off(n)
        x = np.concatenate([x, m.oir(1.)]).mean(1).astype(float)
        X, f = np.abs(np.fft.rfft(x * np.hanning(len(x)))) ** 2 / len(x) / fs, np.fft.rfftfreq(len(x), 1 / fs)
        return np.array([10 * np.log10(X[(f >= a) & (f < b)].sum() * fs / len(x) + 1e-14) for a, b in ((40, 200), (200, 800), (800, 3000), (3000, 8000), (8000, 16000))])

    for q in presets(clave):
        a = zonas(q, 48000)
        for fs in (44100, 96000):
            d = np.where(a > a.max() - 30, zonas(q, fs) - a, 0)
            print(f"{q['clave']:7}{q['nombre']:13}{fs:6} Hz", " ".join(f"{v:+5.1f}" for v in d), "dB", "  <<<" if np.abs(d).max() > 2 else "")


def ponderar(x):
    """Filtro K de la norma BS.1770, a 48 kHz."""
    y = lfilter([1.53512485958697, -2.69169618940638, 1.19839281085285], [1, -1.69065929318241, .73248077421585], x, axis=0)
    return lfilter([1, -2, 1], [1, -1.99004745483398, .99007225036621], y, axis=0)


def lufs(x, ventana=.4):
    """La sonoridad del tramo más fuerte."""
    y = np.square(ponderar(x.astype(float))).sum(1)
    c, n = np.concatenate([[0], np.cumsum(y)]), int(48000 * ventana)
    k = np.arange(0, len(y) - n, 480)
    return -.691 + 10 * np.log10(((c[k + n] - c[k]) / n).max() + 1e-12)


def frase(q):
    """Lo que toca cada preset para medir cuánto se oye."""
    m, c = Motor().preset(q), q["clave"]
    m.oir(.05)
    if c == "pulso":
        x = []
        for golpes in ([36, 42], [42], [38, 42], [42], [36, 42], [36], [39, 42], [46]):
            for n in golpes:
                m.on(n, .85)
            x.append(m.oir(.125))
        return np.concatenate(x + [m.oir(.5)])
    notas = ([40] if c == "fibra" else [36]) if c == "acida" or q["nombre"] in BAJOS else [60] if c == "pixel" else [55, 59, 64] if c == "fibra" else [60, 64, 67]
    for n in notas:
        m.on(n)
    x = m.oir(2.2)
    for n in notas:
        m.off(n)
    return np.concatenate([x, m.oir(.5)])


def sonoridad(clave=None):
    """Todos los presets deben oírse igual de fuertes."""
    meta = dict(acida=-16, pulso=-13, pixel=-16)
    for q in presets(clave):
        x = frase(q)
        v, m = lufs(x), meta.get(q["clave"], -15) - 2 * (q["nombre"] in BAJOS and q["clave"] != "fibra")
        print(f"{q['clave']:7}{q['nombre']:13}{v:6.1f} LUFS  pico {np.abs(x).max():.2f}{'  <<<' if abs(v - m) > 1.5 else ''}")


def salas(_=None):
    """La reverberación: cuánto dura en cada zona, qué tan llena parte y cuánto resuena en notas fijas (el ideal son 9 dB)."""
    def analizar(o, nombre):
        m = o[:, 0]

        def dura(s):
            e = np.cumsum(s[::-1] ** 2)[::-1]
            d = 10 * np.log10(e / e[0] + 1e-15)
            return 2 * (np.argmax(d < -35) - np.argmax(d < -5)) / 48000
        zonas = [dura(sosfilt(butter(4, z, "bp", fs=48000, output="sos"), m)) for z in ((125, 250), (500, 1000), (2000, 4000), (6000, 10000))]
        llena = [(np.abs(s) > s.std()).mean() / .3173 for s in (m[int(t * 48000) - 512:int(t * 48000) + 512] for t in (.03, .06, .1, .2))]
        X, f = db(np.fft.rfft(m[14400:14400 + 65536] * np.hanning(65536))), np.fft.rfftfreq(65536, 1 / 48000)
        X = X[(f > 200) & (f < 4000)]
        pico = np.percentile(X - median_filter(X, 401), 99.5)
        print(f"{nombre:22} dura", " ".join(f"{v:.2f}" for v in zonas), "s  llena", " ".join(f"{v:.2f}" for v in llena), f" resuena {pico:.1f} dB{'  <<<' if pico > 18 else ''}")
    for t in (.1, .45, .8):
        analizar(espacio(t), f"Espacio, tamaño {t}")
    for p in ((.1, .3, .4, 1), (.45, .5, .4, 1), (.9, .8, .2, 1)):
        analizar(efecto("Sala", p), f"Sala {p}")


def consumo(clave=None):
    """Cuánto procesador usa cada máquina con ocho notas."""
    def uso(m, seg=.4):
        mejor = 9e9
        for _ in range(3):
            t = time.perf_counter()
            m.oir(seg)
            mejor = min(mejor, time.perf_counter() - t)
        return 100 * mejor / seg
    vacio = uso(Motor())
    for c in MAQUINAS[1:]:
        if clave in (None, c):
            r = []
            for q in presets(c):
                m = Motor().preset(q)
                for n in ([36, 38, 42, 46, 45, 37, 39, 56] if c == "pulso" else [36] if c == "acida" else [48, 52, 55, 59, 62, 65, 69, 72]):
                    m.on(n, .9)
                m.oir(.05)
                r.append((uso(m) - vacio, q["nombre"]))
            print(f"{c:7} de {min(r)[0]:.2f} % ({min(r)[1]}) a {max(r)[0]:.2f} % ({max(r)[1]}) de un núcleo")


if __name__ == "__main__":
    todas = [bloques, clics, ajeno, escalones, frecuencias, sonoridad, salas, consumo]
    pedidas = [f for f in todas if f.__name__ in sys.argv[1:]] or todas
    maquina = next((a for a in sys.argv[1:] if a in MAQUINAS), None)
    for f in pedidas:
        print(f"\n== {f.__name__}: {f.__doc__.splitlines()[0]}")
        f(maquina)
