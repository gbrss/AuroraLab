#!/usr/bin/env python3
"""Sintetiza las baterías de dembow de Pulso. Todo se calcula aquí: no usa ninguna grabación.

    python3 herramientas/golpes.py

Un golpe de caja es un parche afinado, con sus modos propios, más el ruido de la bordona. Las dos partes se
mantienen firmes unas centésimas y se cortan en seco, como en las cajas de ritmos con que nació el estilo.
"""
import numpy as np
from scipy.signal import butter, sosfilt

import instrumentos as I

FS = I.FS
# Proporción respecto del tono del parche, fuerza y caída en segundos.
AGUDO = [(1, 1, .2), (1.33, .42, .12), (1.455, .3, .1), (1.98, .26, .07), (2.17, .36, .05), (2.8, .2, .05), (3.17, .15, .04), (3.45, .17, .035), (4.42, .16, .02)]
GRAVE = [(1, 1, .16), (1.16, .5, .2), (1.88, .3, .1), (2.8, .16, .08), (3.42, .24, .06), (4.18, .26, .04), (5.95, .18, .03), (6.8, .25, .03)]
TIMBAL = [(1, 1, .16), (1.59, .35, .08), (2.14, .3, .06), (2.65, .18, .04), (3.5, .12, .03)]


def tiempo(s):
    return np.arange(int(s * FS)) / FS


def rms(x, s=.1):
    return np.sqrt((x[:int(s * FS)] ** 2).mean())


def ruido(n, a, b, semilla):
    r = np.random.default_rng(semilla).standard_normal(n + 2000)
    x = sosfilt(butter(2, [a, b], "band", fs=FS, output="sos"), r)[2000:]
    return x / rms(x)


def cierre(t, firme, forma):
    return np.exp(-(t / firme) ** forma)


def cinta(x, g):
    """Satura y deja doce bits, como las máquinas de la época."""
    return np.round(np.tanh(x * g) / np.tanh(g) * 2048) / 2048


def fin(x, s=.004):
    n = int(s * FS)
    x = x.copy()
    x[-n:] *= np.linspace(1, 0, n)
    return x / np.abs(x).max() * .89


def caja(tono, modos, dura=.2, firme=.075, forma=2.2, aire=1., barre=.75, semilla=1, gana=2.2, brillo=(1300, 9500), cuerpo=1.):
    t = tiempo(dura)
    fase = 2 * np.pi * np.cumsum(tono * (1 + barre * np.exp(-t / .0035))) / FS
    y = sum(a * np.sin(fase * r + r) * np.exp(-t / tau) for r, a, tau in modos) * cierre(t, firme, forma)
    n = ruido(len(t), *brillo, semilla) * (cierre(t, firme * .82, 1.5) + 1.6 * np.exp(-t / .0022))
    m = ruido(len(t), 500, 1500, semilla + 9) * cierre(t, firme * .6, 1.3)
    return fin(cinta((y / rms(y, .05) + aire * (.3 * n + .2 * cuerpo * m)) * .45, gana))


def bombo(fin_, parte, baja=.024, firme=.1, forma=2.4, clic=1., dura=.26, gana=2.6, semilla=3, salto=0., brillo=(1900, 6500), cola=.0, tope=0.):
    t = tiempo(dura)
    f = fin_ + (parte - fin_) * np.exp(-t / baja) + salto * np.exp(-t / .003)
    y = np.sin(2 * np.pi * np.cumsum(f) / FS) * cierre(t, firme, forma) * (1 + .5 * np.exp(-t / .006))
    c = ruido(len(t), *brillo, semilla)
    c /= np.abs(c[:480]).max()
    y = cinta(y * .8, gana) * (1 - .35 * np.exp(-t / .004)) + clic * c * (2.5 * np.exp(-t / .006) + .4 * cierre(t, .045, 1.3) + cola * np.exp(-t / .022))
    # Un tope suave junta el clic con el cuerpo, para que el golpe no pierda peso.
    return fin(cinta(y, tope) if tope else y, .01)


def tic(tono=224, dura=.1):
    t = tiempo(dura)
    y = ruido(len(t), 2300, 9500, 21) * .16 * cierre(t, .045, 1.3) * (1 + 1.2 * np.exp(-t / .002))
    return fin(cinta(y + .3 * np.sin(2 * np.pi * tono * t) * np.exp(-t / .018) + .12 * np.sin(2 * np.pi * tono * 2.82 * t) * np.exp(-t / .012), 1.6))


def metal(dura, baja, semilla):
    t = tiempo(dura)
    # Senos y no cuadradas: así no aparecen tonos falsos por encima de lo que cabe en el archivo.
    y = sum(np.sin(2 * np.pi * f * k * t + i * k) / k for i, f in enumerate((317, 421, 543, 689, 811, 1033)) for k in range(1, 60, 2) if f * k < FS * .45)
    y = sosfilt(butter(4, 6500, "high", fs=FS, output="sos"), y)
    return fin(cinta((y / y.std() + .8 * ruido(len(t), 6500, 15000, semilla)) * np.exp(-t / baja) * .3, 1.2))


def timbal(tono, semilla):
    return caja(tono, TIMBAL, .32, .17, 1.6, .35, .35, semilla, 1.8, (2500, 8000))


# Cada golpe con su fuerza y su lado, en el orden de Pulso.
BATERIAS = {
    "perreo": ("Batería de perreo", [
        (bombo(54, 195), 1.2, 0), (caja(246, AGUDO), .95, 0), (caja(284, AGUDO, .17, .062, 2., 1.1, .6, 5, 2.4, (1700, 11000)), .92, 0), (tic(), 1.15, 12),
        (metal(.09, .018, 7), .7, 20), (metal(.32, .09, 8), .5, 20), (timbal(300, 30), .8, -20), (bombo(47, 190, .03, .17, 2.2, .07, .4, 1.9, 11), 1, 0)]),
    "dembow": ("Batería de dembow", [
        (bombo(36, 150, .055, .19, 2.8, .95, .34, 2., 13, 170, (1500, 11000), .9, 1.6), 1.1, 0), (caja(139, GRAVE, .17, .098, 3., 1.8, 2.6, 15, 2., (1100, 7000), 2.6), 1.05, 0),
        (caja(172, GRAVE, .16, .08, 2.6, 1.5, 2.2, 17, 2., (1500, 10000), 2.), 1., 0), (tic(330, .08), 1.5, 12),
        (metal(.08, .018, 27), 1.1, 20), (metal(.26, .075, 28), .75, 20), (timbal(236, 31), .85, -20), (bombo(33, 120, .07, .34, 2.4, .1, .5, 1.7, 14, 90, (1500, 9000)), 1, 0)]),
}


def armar():
    for n, (titulo, golpes) in BATERIAS.items():
        trozos, van, r = [], 0, []
        for k, (x, fuerza, lado) in enumerate(golpes):
            o = dict(sample=f"{n}.ogg", offset=van, end=van + len(x) - 1, volume=round(float(20 * np.log10(fuerza)), 1))
            if lado:
                o["pan"] = lado
            r.append(I.linea(k, o))
            trozos += [x[:, None], np.zeros((1024, 1))]
            van += len(x) + 1024
        I.escribir_ogg(n, np.vstack(trozos), .6)
        (I.SALIDA / f"pulso_{n}.sfz").write_text("\n".join([f"// {titulo}", "// Sintetizada para AuroraLab, CC0 1.0", "// Preparado por herramientas/golpes.py", "<global> loop_mode=one_shot", *r]) + "\n")
    I.igualar([f"pulso_{n}" for n in BATERIAS])


if __name__ == "__main__":
    armar()
