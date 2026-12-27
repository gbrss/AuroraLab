#!/usr/bin/env python3
"""Arma los instrumentos de fábrica de Cinta con grabaciones de dominio público (CC0).

    python3 herramientas/instrumentos.py traer [fuente…]   baja las grabaciones originales
    python3 herramientas/instrumentos.py armar [nombre…]   recorta, afina, busca bucles, iguala el volumen y escribe cada .ogg con su .sfz
    python3 herramientas/instrumentos.py cajas              solo las baterías de Pulso, que usan los golpes de la batería completa
    python3 herramientas/instrumentos.py igualar [nombre…] solo lo del volumen: deja cada uno tan fuerte como los demás sonidos de la app
    python3 herramientas/instrumentos.py medir [nombre…]   los toca con el motor y mide afinación, uniones y volumen

Cada instrumento queda en un solo archivo Ogg Vorbis, con las grabaciones una tras otra, y un .sfz que
dice qué pedazo toca cada tecla. Necesita git, numpy, scipy y soundfile. Las grabaciones originales se
guardan en ~/muestras, o en la carpeta que diga la variable MUESTRAS.
"""
import os
import pathlib
import re
import subprocess
import sys

import numpy as np
import scipy.signal as sg
from scipy.ndimage import maximum_filter1d
import soundfile as sf

AQUI = pathlib.Path(__file__).resolve().parent
sys.path.insert(0, str(AQUI / "laboratorio"))
import motor  # noqa: E402

CRUDO = pathlib.Path(os.environ.get("MUESTRAS", pathlib.Path.home() / "muestras"))
SALIDA = AQUI.parent / "app/src/commonMain/composeResources/files/instrumentos"
FS = 44100
NOTAS = {"C": 0, "D": 2, "E": 4, "F": 5, "G": 7, "A": 9, "B": 11}
REPOS = {"vcsl": "sgossner/VCSL", "vsco": "sgossner/VSCO-2-CE", "gm": "sfzinstruments/Discord-SFZ-GM-Bank", "virt": "sfzinstruments/virtuosity_drums",
         "bajo": "sfzinstruments/karoryfer.fashionbass", "limpia": "sfzinstruments/karoryfer.emilyguitar", "contra": "sfzinstruments/karoryfer.meatbass"}
CREDITO = {
    "vcsl": "Versilian Community Sample Library, CC0 1.0",
    "vsco": "VSCO 2 Community Edition, Versilian Studios, CC0 1.0",
    "gm": "Jeff Learman, en el Discord SFZ GM Bank, CC0 1.0",
    "virt": "Virtuosity Drums, Versilian Studios, CC0 1.0",
    "bajo": "Fashionbass, Karoryfer Samples, CC0 1.0",
    "limpia": "Emilyguitar, Karoryfer Samples, CC0 1.0",
    "contra": "Meatbass, Karoryfer Samples, CC0 1.0",
}


def nota(texto):
    m = re.fullmatch(r"([A-Ga-g])(#|b)?(-?\d)", texto)
    return NOTAS[m[1].upper()] + {"#": 1, "b": -1, None: 0}[m[2]] + 12 * (int(m[3]) + 1)


class V:
    """Una de las secciones de un conjunto: qué grabaciones usa, entre qué notas toca, y cómo entra en la mezcla."""
    def __init__(self, fuente, patron, desde, hasta, octava=0, gan=0., lado=0.):
        self.fuente, self.patron, self.desde, self.hasta, self.octava, self.gan, self.lado, self.voces = fuente, re.compile(patron), desde, hasta, octava, gan, lado, None


class I:
    """Un instrumento: de dónde salen sus grabaciones y cómo se preparan.

    patron   expresión que encuentra los archivos; "n" es la nota y "c" la capa de fuerza. Una lista de V
             arma un conjunto: en cada tecla suenan juntas las secciones que llegan hasta ahí
    capas    por cada capa, hasta qué fuerza suena; la más fuerte llega siempre a 127
    octava   cuántas octavas corregir en el nombre de la nota
    cada     semitonos entre una grabación y la siguiente
    largo    segundos, en la nota más grave y en la más aguda
    alturas  la nota de cada grabación cuando el nombre no la dice o se equivoca; con decimales, ya medida
    doble    junta dos momentos de la misma toma, para que uno llene los silencios del otro
    techo    lo más que el golpe inicial puede pasar al cuerpo de la nota, en decibeles; 0 lo deja como es
    bucle    "" termina sola; "sigue" para sonidos sostenidos; "cae" para cuerdas pulsadas y percutidas
    """
    def __init__(self, fuente, patron, titulo, capas=None, octava=0, cada=4, largo=(3, 3), bucle="", estereo=False, calidad=.45, abanico=0, afinar=True, notas=None, fin=.25, inicio=-46, alturas=None, doble=False, credito=None, techo=0):
        self.voces = patron if isinstance(patron, list) else None
        self.fuente, self.patron, self.titulo, self.capas, self.octava, self.cada, self.largo = fuente, None if self.voces else re.compile(patron), titulo, capas or {None: 127}, octava, cada, largo
        self.techo, self.alturas, self.doble, self.credito = techo, alturas, doble, credito or CREDITO[fuente]
        self.bucle, self.estereo, self.calidad, self.abanico, self.afinar, self.notas, self.fin, self.inicio = bucle, estereo, calidad, abanico, afinar, notas, fin, inicio


DE_CUERDAS = "VSCO 2 y Versilian Community Sample Library, Versilian Studios, en el Discord SFZ GM Bank, CC0 1.0"
_N = r"(?P<n>[A-G]#?\d)"
INSTRUMENTOS = {
    # Teclas
    "piano": I("vcsl", rf"Steinway B/Sus/JHPiano_Sus_Close_{_N}_vl(?P<c>\d)_rr1", "Piano de cola Steinway B", {"3": 84, "4": 127}, cada=4, largo=(3.4, 1.1), bucle="cae", estereo=True, calidad=.42, afinar=False),
    "electrico": I("gm", r"005-Electric Piano 1/A_\d+_+(?P<n>[A-G]\d)_\d", "Piano eléctrico Rhodes Mark I", cada=6, largo=(3, .9), bucle="cae", calidad=.5),
    "clavecin": I("vcsl", rf"Harpsichord, French/Sustains/Harpsi2_Normal_{_N}_rr1", "Clavecín francés", octava=1, cada=4, largo=(2, .9), bucle="cae", calidad=.45),
    "organo": I("vcsl", rf"Pipe Organ/Loud/Rode_Man3Open_{_N}\.", "Órgano de tubos", octava=1, cada=6, largo=(3, 2.4), bucle="sigue", estereo=True, afinar=False),
    # Cuerdas pulsadas
    "guitarra": I("gm", r"026-Acoustic Guitar \(steel\)/MartinGM2_\d+_+(?P<n>[A-G]b?\d)_1", "Guitarra acústica Martin HD-28", cada=4, largo=(1.95, .66), bucle="cae", calidad=.5),
    "limpia": I("limpia", r"notes/(?P<n>[a-g]b?\d)_(?P<c>mp|f)_rr1", "Guitarra eléctrica limpia Epiphone", {"mp": 80, "f": 127}, cada=6, largo=(2.2, 1.1), bucle="cae", techo=12),
    "bajo": I("bajo", r"notes/(?P<n>[a-g]b?\d)_(?P<c>mf|ff)_rr1", "Bajo eléctrico", {"mf": 88, "ff": 127}, cada=6, largo=(2.4, 1.6), bucle="cae", techo=11, notas=["c1", "f1", "b1", "d2", "ab2", "d3", "ab3", "d4", "a4"]),
    "contrabajo": I("contra", r"Samples/pizz/(?P<n>[a-g]b?\d)_(?P<c>vl2|vl4)_rr1", "Contrabajo pulsado", {"vl2": 80, "vl4": 127}, cada=6, largo=(1.8, 1.1), bucle="cae", techo=13),
    "arpa": I("vcsl", rf"Concert Harp/KSHarp_{_N}_(mf|f1|p1)", "Arpa de concierto", cada=5, largo=(2.6, .9), bucle="cae", abanico=35),
    # Cuerdas frotadas
    "cuerdas": I("vsco", [V("vsco", rf"Cello Section/susvib/susvib_{_N}_v3_1", 36, 74, 1, -1, 35), V("vsco", rf"Viola Section/susvib/ViolaEns_susvib_{_N}_v2_1", 48, 86, 1, -2, 10),
                          V("vsco", rf"Violin Section/susVib/VlnEns_susVib_{_N}_v2", 55, 98, 1, 0, -35), V("vsco", rf"Solo Contrabass/SusVib/BKCtbss_SusVib_{_N}_v3_rr1", 24, 47, 1, -3, 45)],
                 "Conjunto de cuerdas", cada=5, largo=(3, 2.4), bucle="sigue", estereo=True, notas=range(28, 100, 5), inicio=-30),
    "violin": I("vsco", rf"Solo Violin/Arco Vib/LLVln_ArcoVib_{_N}_f", "Violín solo", cada=5, largo=(2.6, 2), bucle="sigue", inicio=-34),
    "chelos": I("vsco", rf"Cello Section/susvib/susvib_{_N}_v3_1", "Violonchelos", octava=1, cada=5, largo=(3, 2.4), bucle="sigue", estereo=True, inicio=-32),
    "pizzicato": I("gm", rf"046-Pizzicato Strings/VS_PizzStr_{_N}\.", "Cuerdas en pizzicato", credito=DE_CUERDAS, octava=1, cada=4, largo=(1.6, .8), estereo=True, alturas={"G#4": 84, "C5": 88, "E5": 91}),
    "tremolo": I("gm", rf"045-Tremolo Strings/VS_TremStr_{_N}\.", "Cuerdas en trémolo", credito=DE_CUERDAS, octava=1, cada=4, largo=(2.4, 2), bucle="sigue", estereo=True, inicio=-32),
    # Vientos
    "flauta": I("vsco", rf"Flute/susvib/LDFlute_susvib_{_N}_v1_1", "Flauta traversa", octava=1, cada=5, largo=(2.6, 2), bucle="sigue", inicio=-34),
    "dulce": I("vcsl", rf"Baroque Tenor Recorder/SusVib/TenRecorder_SusVib_{_N}_rr1", "Flauta dulce tenor", octava=1, cada=4, largo=(2.4, 2), bucle="sigue", inicio=-34),
    "ocarina": I("vcsl", rf"Ocarina, Typical/Sustains/SusVib/StdOcarina_SusVib_{_N}\.", "Ocarina", octava=1, cada=4, largo=(2.2, 2), bucle="sigue", inicio=-34),
    "clarinete": I("vsco", rf"Clarinet/susLong/DCClar_susLong_{_N}_v2_rr1", "Clarinete", octava=1, cada=5, largo=(2.4, 2), bucle="sigue", inicio=-34),
    "oboe": I("vsco", rf"Oboe/Vib/Oboe_Vib_{_N}_v3", "Oboe", octava=1, cada=5, largo=(2.4, 2), bucle="sigue", inicio=-34),
    "fagot": I("vsco", rf"Bassoon/vib/PSBassoon_{_N}_v2_1", "Fagot", octava=1, cada=5, largo=(2.4, 2), bucle="sigue", inicio=-34),
    "saxo": I("vcsl", rf"Tenor Saxophone/Vibrato/BrettTenor_Vib_Main_{_N}_var", "Saxofón tenor", octava=1, cada=4, largo=(2.6, 2), bucle="sigue", inicio=-36),
    "armonica": I("vcsl", rf"Super64/Sustains/Normal/Hohner-Super64_Normal _{_N}\.", "Armónica Hohner", octava=1, cada=5, largo=(2.2, 1.8), bucle="sigue", inicio=-36),
    "trompeta": I("vsco", rf"Trumpet/susvib/Sum_SHTrumpet_susvib_{_N}_v2_rr1", "Trompeta", octava=1, cada=4, largo=(2.4, 2), bucle="sigue", inicio=-36),
    "trombon": I("vsco", rf"Tenor Trombone/sus/tenortbn_sus_{_N}_v2_1", "Trombón", octava=1, cada=5, largo=(2.4, 2), bucle="sigue", inicio=-36),
    "corno": I("vsco", rf"F Horn/sus/MOHorn_sus_{_N}_v2_1", "Corno francés", octava=1, cada=5, largo=(2.4, 2), bucle="sigue", inicio=-36),
    "tuba": I("vsco", rf"Tuba/sus/Tuba3_sus_{_N}_v2_rr1", "Tuba", octava=1, cada=7, largo=(2.2, 2), bucle="sigue", inicio=-36),
    "bronces": I("vsco", [V("vsco", rf"Tuba/sus/Tuba3_sus_{_N}_v3_rr1", 24, 45, 1, -2, 0), V("vsco", rf"Tenor Trombone/sus/tenortbn_sus_{_N}_v3_1", 34, 67, 1, 0, 30), V("vsco", rf"F Horn/sus/MOHorn_sus_{_N}_v3_1", 41, 72, 1, -1, -40),
                          V("vsco", rf"Trumpet/sus/Sum_SHTrumpet_sus_{_N}_v3_rr1", 53, 90, 1, 0, -15), V("vsco", rf"Trumpet/susvib/Sum_SHTrumpet_susvib_{_N}_v2_rr1", 60, 90, 1, -2, 25)],
                 "Sección de bronces", largo=(2.4, 2), bucle="sigue", estereo=True, notas=range(29, 88, 5), inicio=-34),
    # Láminas y campanas
    "marimba": I("vcsl", rf"Struck Idiophones/Marimba/Marimba_hit_Outrigger_{_N}_(?P<c>med|loud)_01", "Marimba", {"med": 88, "loud": 127}, octava=1, cada=7, largo=(2.2, .7), abanico=40, calidad=.45),
    "vibrafono": I("vcsl", rf"Vibraphone/(Soft|Hard) Mallets/Vibes_(?P<c>soft|hard)_{_N}_v2_rr1", "Vibráfono", {"soft": 84, "hard": 127}, octava=1, cada=5, largo=(3, 1.8), bucle="cae", abanico=35),
    "glock": I("vcsl", rf"Struck Idiophones/Glockenspiel/glock_medium_{_N}_01", "Glockenspiel", octava=1, cada=8, largo=(2.2, 1.1), bucle="cae", abanico=20),
    "xilofono": I("vcsl", rf"Xylophone/Medium Mallets/Xylo_Medium_{_N}_ff_01", "Xilófono", octava=1, cada=7, largo=(1.1, .5), abanico=30),
    "campanas": I("vcsl", rf"Tubular Bells 1/chimes_{_N}_f+_rr\d", "Campanas tubulares", octava=1, cada=4, largo=(3.4, 3), bucle="cae", afinar=False),
    "timbales": I("vcsl", r"Timpani 1/Hit/Timpani(?P<n>\d)_Hit_(?P<c>v3|v4)_rr[13]_Sum", "Timbales de orquesta", {"v3": 88, "v4": 127}, largo=(2.4, 1.8), bucle="cae", alturas={"1": 41.56, "2": 46.8, "3": 49.54, "4": 52.5, "5": 54.63}),
    "kalimba": I("vcsl", rf"Kalimba, Kenya/Mbira6_Normal_MainSpirit_{_N}_k\d+_vl3_rr2", "Kalimba de Kenia", octava=1, cada=5, largo=(1.8, .9), abanico=25),
    "copas": I("vcsl", rf"Wine Glasses/Sustains/Slow/glass\d_{_N}_Slow_\d", "Copas de cristal", octava=1, cada=5, largo=(4, 4), bucle="sigue", inicio=-26, estereo=True, doble=True),
}


class G:
    """Un golpe de batería.

    teclas   en notas General MIDI; un par (tecla, semitonos) la cambia de altura
    capas    [(hasta qué fuerza, [grabaciones que se turnan])]; en cada nombre, * es el micrófono
    antes    milisegundos que se dejan antes de la parte fuerte, para que caiga a tiempo
    micros   qué micrófonos se mezclan y con cuántos decibeles. Vacío: el lado más fuerte, en mono
    """
    def __init__(self, nombre, teclas, capas, lufs, dura, micros=(), lado=0, grupo=0, corte=30, antes=15):
        self.antes = antes
        self.nombre, self.teclas, self.capas, self.lufs, self.dura, self.micros, self.lado, self.grupo, self.corte = nombre, teclas, capas, lufs, dura, micros, lado, grupo, corte


def _rr(s, *n):
    return [s % k for k in n]


_B, _P = "Samples/*/", "Samples/perc/mid/"
BATERIA = [
    G("bombo", [36, (35, -1.5)], [(84, _rr(_B + "kick/*_kick_snoff_vl3_rr%d.flac", 1, 2)), (127, _rr(_B + "kick/*_kick_snoff_vl4_rr%d.flac", 1, 2))], -18.5, .7, [("kickmic", 0), ("mid", 4)], corte=28),
    G("caja", [38], [(50, _rr(_B + "snare/*_snare_center_vl%d.flac", 12, 14)), (96, _rr(_B + "snare/*_snare_center_vl%d.flac", 23, 25)), (127, _rr(_B + "snare/*_snare_center_vl%d.flac", 32, 34))], -18.5, .5, [("snaremic", -1), ("mid", 0)], corte=60),
    G("aro fuerte", [40], [(127, _rr(_B + "snare/*_snare_rimshot_vl%d.flac", 11, 12))], -18, .55, [("mid", 0)], corte=60),
    G("aro", [37], [(127, _rr(_B + "snare/*_snare_crossstick_vl%d.flac", 14, 15))], -23, .35, [("mid", 0)], corte=100),
    G("plato", [42], [(80, _rr(_B + "hh/*_hh_closed_vl3_rr%d.flac", 1, 2)), (127, _rr(_B + "hh/*_hh_closed_vl4_rr%d.flac", 1, 2))], -26, .4, [("mid", 0)], grupo=1, corte=180),
    G("pedal", [44], [(127, _rr(_B + "hh/*_hh_pedal_vl3_rr%d.flac", 1))], -30, .35, [("mid", 0)], grupo=1, corte=180),
    G("abierto", [46], [(84, _rr(_B + "hh/*_hh_open_vl3_rr%d.flac", 1)), (127, _rr(_B + "hh/*_hh_open_vl4_rr%d.flac", 1))], -24, 1.8, [("mid", 0)], grupo=1, corte=180),
    G("tom grave", [43, (41, -3), (45, 3)], [(84, [_B + "ltom/*_ltom_center_vl9.flac"]), (127, [_B + "ltom/*_ltom_center_vl14.flac"])], -19.5, 1.2, [("mid", 0)], corte=45),
    G("tom agudo", [48, (47, -2), (50, 3)], [(84, [_B + "htom/*_htom_center_vl9.flac"]), (127, [_B + "htom/*_htom_center_vl14.flac"])], -19.5, .8, [("mid", 0)], corte=55),
    G("crash", [49, (57, 2), (55, 5)], [(127, [_B + "crash/*_crash_crash_vl3_rr1.flac"])], -22, 2.6, [("mid", 0)], corte=150),
    G("china", [52], [(127, [_B + "crash/*_crash_sizzle_vl3_rr1.flac"])], -23, 1.8, [("mid", 0)], corte=150),
    G("ride", [51, (59, 1)], [(127, _rr(_B + "ride/*_ride_ride_vl3_rr%d.flac", 1, 2))], -28, 1.8, [("mid", 0)], corte=200),
    G("campana", [53], [(127, [_B + "ride/*_ride_bell_vl3_rr1.flac"])], -26, 1.6, [("mid", 0)], corte=200),
]
PERCUSION = [
    G("palmas", [39], [(127, _rr("vcsl:Idiophones/Struck Idiophones/Claps/Clap_rr%d.wav", 1, 3))], -22, .35, corte=200),
    G("pandereta", [54], [(127, _rr(_P + "tambourine/Tamb1_Shake_rr%d_Mid.wav", 1, 4))], -27, .4, lado=30, corte=400),
    G("cencerro", [56], [(84, _rr(_P + "cowbell/Cowbell1_Normal_v2_rr%d_Mid.wav", 1)), (127, _rr(_P + "cowbell/Cowbell1_Normal_v3_rr%d_Mid.wav", 1))], -23, .5, lado=15, corte=200),
    G("vibraslap", [58], [(127, _rr(_P + "vibraslap/Vibraslap1_1_Hit_71_127_rr%d_Mid.wav", 1))], -25, 1.1, lado=-20, corte=300),
    G("bongó agudo", [60], [(84, _rr(_P + "bongoh/BongoH_Hit1_v2_rr%d_Mid.wav", 1, 3)), (127, _rr(_P + "bongoh/BongoH_Hit1_v3_rr%d_Mid.wav", 1, 3))], -22, .35, lado=25, corte=120),
    G("bongó grave", [61], [(84, _rr(_P + "bongol/BongoL_Hit1_v2_rr%d_Mid.wav", 1, 3)), (127, _rr(_P + "bongol/BongoL_Hit1_v3_rr%d_Mid.wav", 1, 3))], -22, .4, lado=15, corte=90),
    G("conga tapada", [62], [(127, _rr(_P + "conga/Conga_17_HitHM1_71_127_rr%d_Mid.wav", 1, 2))], -23, .4, lado=-10, corte=80),
    G("conga", [63], [(84, _rr(_P + "conga/Conga_22_HitN_51_100_rr%d_Mid.wav", 1, 2)), (127, _rr(_P + "conga/Conga_22_HitN_101_127_rr%d_Mid.wav", 1, 2))], -21.5, .7, lado=-15, corte=70),
    G("tumba", [64], [(84, _rr(_P + "tumba/Tumba_24_HitN_71_100_rr%d_Mid.wav", 1, 2)), (127, _rr(_P + "tumba/Tumba_24_HitN_101_127_rr%d_Mid.wav", 1, 2))], -21.5, .8, lado=-25, corte=55),
    G("timbal agudo", [65], [(84, ["Samples/perc/oh/timbales/timb13_vl3_rr1.wav"]), (127, ["Samples/perc/oh/timbales/timb13_vl5_rr1.wav"])], -21, .9, lado=20, corte=100),
    G("timbal grave", [66], [(84, ["Samples/perc/oh/timbales/timb14_vl2_rr1.wav"]), (127, ["Samples/perc/oh/timbales/timb14_vl4_rr1.wav"])], -21, 1., lado=5, corte=80),
    G("agogó agudo", [67], [(127, _rr(_P + "agogo/Agogo_High_v3_rr%d_Mid.wav", 1))], -25, .7, lado=-30, corte=300),
    G("agogó grave", [68], [(127, _rr(_P + "agogo/Agogo_Low_v2_rr%d_Mid.wav", 1))], -25, .7, lado=-30, corte=250),
    G("cabasa", [69], [(127, _rr(_P + "cabasa/Cabasa1_Rub_v2_rr%d_Mid.wav", 1, 2))], -28, .3, lado=35, corte=500),
    G("maraca", [70, 82], [(127, _rr(_P + "shaker/LShaker_Shake1D_rr%d_Mid.wav", 1, 2) + _rr(_P + "shaker/LShaker_Shake1U_rr%d_Mid.wav", 1))], -28, .3, lado=-35, corte=400),
    G("pito corto", [71], [(127, [_P + "whistle/Main_BallWhistle_Short-001.wav"])], -26, .4, lado=10, corte=500),
    G("pito largo", [72], [(127, [_P + "whistle/Main_BallWhistle_Long-001.wav"])], -26, 1.2, lado=10, corte=500),
    G("güiro corto", [73], [(127, _rr(_P + "guiro/Guiro_Fast_rr%d_Mid.wav", 1, 2))], -26, .35, lado=25, corte=300),
    G("güiro largo", [74], [(127, _rr(_P + "guiro/Guiro_Med_rr%d_Mid.wav", 1))], -26, .7, lado=25, corte=300, antes=60),
    G("clave", [75], [(127, _rr(_P + "claves/Claves1_Hit_v3_rr%d_Mid.wav", 1))], -25, .3, lado=-20, corte=400),
    G("caja china", [76, (77, -4)], [(127, ["Samples/perc/oh/woodblock/woodblock_hi_vl5_rr1.wav"])], -25, .3, lado=-5, corte=300),
    G("cuica", [78, (79, -5)], [(127, ["Samples/perc/oh/cuica/Long_p7_Main_vl1_rr1.wav"])], -26, .6, lado=15, corte=150),
    G("triángulo tapado", [80], [(127, _rr(_P + "triangle/Triangle1_HitM_v1_rr%d_Mid.wav", 1))], -30, .3, lado=-30, corte=600),
    G("triángulo", [81], [(127, _rr(_P + "triangle/Triangle1_Hit_v2_rr%d_Mid.wav", 1))], -28, 2.2, lado=-30, corte=600),
]
# Los ocho golpes de Pulso, con lo ya grabado para la batería.
PULSO = {
    "pulso_acustica": ("Batería acústica", ["bombo", "caja", "palmas", "aro", "plato", "abierto", "tom grave", "cencerro"]),
    "pulso_latina": ("Percusión latina", ["tumba", "timbal agudo", "bongó agudo", "clave", "maraca", "güiro largo", "conga", "cencerro"]),
    "pulso_rock": ("Batería de rock", ["bombo", "aro fuerte", "crash", "tom agudo", "plato", "abierto", "tom grave", "ride"]),
    "pulso_metal": ("Batería de metal", ["bombo", "aro fuerte", "crash", "tom agudo", "plato", "abierto", "tom grave", "china"]),
    "pulso_cumbia": ("Percusión de cumbia", ["bombo", "timbal agudo", "conga tapada", "bongó agudo", "güiro corto", "güiro largo", "conga", "cencerro"]),
    "pulso_bachata": ("Percusión de bachata", ["bombo", "bongó grave", "bongó agudo", "aro", "güiro corto", "güiro largo", "timbal grave", "cencerro"]),
    "pulso_merengue": ("Percusión de merengue", ["tom grave", "aro", "conga tapada", "timbal agudo", "güiro corto", "güiro largo", "conga", "cencerro"]),
    "pulso_bossa": ("Percusión de bossa nova", ["bombo", "caja", "triángulo", "aro", "plato", "cabasa", "conga", "pandereta"]),
    "pulso_samba": ("Percusión de samba", ["tumba", "caja", "cuica", "agogó grave", "pandereta", "caja china", "tom agudo", "agogó agudo"]),
}


def golpe(g, ruta):
    """Una grabación: mezcla los micrófonos o, si es percusión suelta, usa el lado que sonó más cerca."""
    if g.micros:
        partes = [abrir(CRUDO / "virt" / ruta.replace("*", m), True) * 10 ** (d / 20) for m, d in g.micros]
        x = sum(p[:min(map(len, partes))] for p in partes)
    else:
        f, r = ruta.split(":") if ":" in ruta else ("virt", ruta)
        x = abrir(CRUDO / f / r, True)
        x = x[:, [int((x[:, 1] ** 2).sum() > (x[:, 0] ** 2).sum())]]
    x = sg.sosfilt(sg.butter(4, g.corte, "highpass", fs=FS, output="sos"), x, axis=0)
    a = np.abs(x).max(1)
    i = max(0, int(np.argmax(a > a.max() * 10 ** (-32 / 20))) - int(.0008 * FS), int(np.argmax(a > a.max() * .5)) - int(g.antes * FS / 1000))
    x = x[i:i + int(g.dura * FS)].copy()
    e = nivel(x, int(.01 * FS))
    x = x[:min(len(x), (np.nonzero(e > e.max() * 10 ** (-60 / 20))[0][-1] + 2) * int(.01 * FS))]
    k = int(len(x) * .45)
    x[len(x) - k:] *= (np.cos(np.linspace(0, np.pi, k)) * .5 + .5)[:, None]
    x[:20] *= np.linspace(0, 1, 20)[:, None]
    return x * (.89 / np.abs(x).max())


def escribir_ogg(nombre, x, calidad):
    # De a trozos: libsndfile se cae si recibe todo el Vorbis de una vez.
    SALIDA.mkdir(parents=True, exist_ok=True)
    with sf.SoundFile(SALIDA / f"{nombre}.ogg", "w", FS, x.shape[1], format="OGG", subtype="VORBIS", compression_level=1 - calidad) as o:
        for k in range(0, len(x), 8192):
            o.write(x[k:k + 8192])
    return (SALIDA / f"{nombre}.ogg").stat().st_size


def cabeza(t):
    return [f"// {t}", f"// {CREDITO['virt']}", f"// Palmas: {CREDITO['vcsl']}", "// Preparado por herramientas/instrumentos.py", "<global> loop_mode=one_shot"]


def linea(tecla, o):
    return f"<region> key={tecla} " + " ".join(f"{a}={b}" for a, b in o.items() if (str(a), str(b)) not in (("lovel", "1"), ("hivel", "127")))


def armar_cajas():
    """Las baterías de Pulso: solo mapas, con los golpes que ya están en bateria.sfz."""
    todas = re.findall(r"<region> key=(\d+) (.*)", (SALIDA / "bateria.sfz").read_text())
    regiones = {}
    for g in BATERIA + PERCUSION:
        t = g.teclas[0]
        regiones[g.nombre] = [dict(x.split("=", 1) for x in v.split()) for k, v in todas if int(k) == t]
        assert regiones[g.nombre], g.nombre
    for n, (titulo, cuales) in PULSO.items():
        (SALIDA / f"{n}.sfz").write_text("\n".join(cabeza(titulo) + [linea(k, o) for k, c in enumerate(cuales) for o in regiones[c]]) + "\n")


def armar_bateria():
    """Dos archivos, la batería en estéreo y la percusión en mono, y tres mapas que los usan."""
    regiones, peso, segundos = {}, 0, 0
    for archivo, golpes, canales, calidad in (("bateria", BATERIA, 2, .5), ("percusion", PERCUSION, 1, .5)):
        trozos, van = [], 0
        for g in golpes:
            antes, r = 0, []
            for hasta, rutas in g.capas:
                for k, ruta in enumerate(rutas):
                    x = golpe(g, ruta)
                    o = dict(sample=f"{archivo}.ogg", lovel=antes + 1, hivel=hasta, offset=van, end=van + len(x) - 1, volume=round(g.lufs - sonoridad(x, .1) + 6, 1))
                    if g.lado:
                        o["pan"] = g.lado
                    if len(rutas) > 1:
                        o.update(seq_length=len(rutas), seq_position=k + 1)
                    if g.grupo:
                        o.update(group=g.grupo, off_by=g.grupo)
                    r.append(o)
                    trozos += [x, np.zeros((1024, canales))]
                    van += len(x) + 1024
                antes = hasta
            regiones[g.nombre] = (g, r)
        x = np.vstack(trozos)
        peso += escribir_ogg(archivo, x, calidad)
        segundos += len(x) / FS
    l = cabeza("Batería y percusión, en el orden General MIDI")
    for g, r in regiones.values():
        for t in g.teclas:
            tecla, tono = t if isinstance(t, tuple) else (t, 0)
            l += [linea(tecla, {**o, **({"tune": int(tono * 100)} if tono else {})}) for o in r]
    (SALIDA / "bateria.sfz").write_text("\n".join(l) + "\n")
    armar_cajas()
    print(f"bateria: {len(regiones)} golpes, {sum(len(r) for _, r in regiones.values())} grabaciones, {segundos:.0f} s, {peso / 1024:.0f} KB")


def traer(cuales):
    """Baja solo las grabaciones que se usan: las colecciones completas pesan varios gigas."""
    partes = [v for i in INSTRUMENTOS.values() for v in (i.voces or [i])]
    golpes = [(ruta.split(":", 1) if ":" in ruta else ("virt", ruta), [m for m, _ in g.micros] or [""]) for g in BATERIA + PERCUSION for _, rutas in g.capas for ruta in rutas]
    for fuente, repo in REPOS.items():
        if cuales and fuente not in cuales:
            continue
        d = CRUDO / fuente
        git = ["git", "-c", "core.quotepath=off", "-C", str(d)]
        if not (d / ".git").exists():
            d.mkdir(parents=True, exist_ok=True)
            subprocess.run(["git", "clone", "-q", "--filter=blob:none", "--no-checkout", "--depth", "1", f"https://github.com/{repo}.git", str(d)], check=True)
        hay = subprocess.run([*git, "ls-tree", "-r", "-z", "--name-only", "HEAD"], check=True, capture_output=True).stdout.decode().split("\0")
        sueltos = {ruta.replace("*", m) for (f, ruta), micros in golpes if f == fuente for m in micros}
        van = [h for h in hay if h in sueltos or any(p.fuente == fuente and p.patron.search(h) for p in partes)]
        subprocess.run([*git, "checkout", "-q", "HEAD", "--pathspec-from-file=-", "--pathspec-file-nul"], input="\0".join(":(literal)" + v for v in van).encode(), check=True)
        print(f"{fuente}: {len(van)} grabaciones de {repo}")


def archivos(i):
    if i.voces:
        return [archivos(v) for v in i.voces]
    base = CRUDO / i.fuente
    r = {}
    for f in sorted(base.rglob("*")):
        m = i.patron.search(str(f.relative_to(base)))
        if m and f.is_file():
            g = m.groupdict()
            suyas = getattr(i, "alturas", None) or {}
            n = round(suyas[g["n"]]) if g["n"] in suyas else nota(g["n"]) + 12 * i.octava
            r.setdefault((n, g.get("c")), f)
    return r


def elegir(hay, i):
    """De todas las notas grabadas, las justas para que entre una y otra no haya más de "cada" semitonos."""
    if i.voces:
        return list(i.notas)
    todas = sorted({n for n, c in hay if all((n, k) in hay for k in i.capas)})
    if i.notas:
        return [n for n in todas if n in {nota(x) for x in i.notas}]
    r = [todas[0]]
    while r[-1] != todas[-1]:
        siguientes = [n for n in todas if r[-1] < n <= r[-1] + i.cada]
        r.append(siguientes[-1] if siguientes else min(n for n in todas if n > r[-1]))
    return r


def db(x):
    return 20 * np.log10(max(x, 1e-9))


def pesar(x):
    """El filtro de sonoridad de la norma BS.1770, a 44.1 kHz."""
    a = sg.lfilter([1.5308412300498355, -2.6509799951536985, 1.1690790799210682], [1, -1.6636551132560204, .7125954280732254], x, axis=0)
    return sg.lfilter([1, -2, 1], [1, -1.989169673629796, .9891990357870394], a, axis=0)


def sonoridad(x, ventana=.3):
    """Lo más fuerte que llega a sonar durante esa ventana, en LUFS."""
    n = int(FS * ventana)
    y = np.cumsum((pesar(np.vstack([x, np.zeros((n, x.shape[1]))])) ** 2).sum(1) * (1 if x.shape[1] == 2 else 2))
    return -.691 + 10 * np.log10(max((y[n:] - y[:-n]).max() / n, 1e-12))


def nivel(x, paso):
    n = len(x) // paso
    return np.sqrt((x[:n * paso] ** 2).sum(1).reshape(n, paso).mean(1) + 1e-15)


def abrir(f, estereo):
    x, fs = sf.read(f, always_2d=True)
    if fs != FS:
        d = np.gcd(fs, FS)
        x = sg.resample_poly(x, FS // d, fs // d, axis=0)
    if x.shape[1] == 1:
        return np.repeat(x, 2, 1) if estereo else x
    return x[:, :2] if estereo else x[:, :2].mean(1, keepdims=True)


def limpiar(x, raiz, inicio):
    """Quita el retumbe bajo la nota y el silencio de antes del golpe."""
    corte = max(18, min(120, .55 * 440 * 2 ** ((raiz - 69) / 12)))
    x = sg.sosfilt(sg.butter(4, corte, "highpass", fs=FS, output="sos"), x, axis=0)
    a = np.abs(x).max(1)
    i = int(np.argmax(a > a.max() * 10 ** (inicio / 20)))
    i = max(0, i - int(.0015 * FS))
    x = x[i:].copy()
    k = int(.001 * FS)
    x[:k] *= np.linspace(0, 1, k)[:, None]
    return x


def volumen(x, ventana):
    """El volumen en cada muestra, promediado en esa cantidad de segundos."""
    k = int(ventana * FS / 2)
    s = np.cumsum(np.r_[0, (x ** 2).sum(1)])
    a, b = np.maximum(0, np.arange(len(x)) - k), np.minimum(len(x), np.arange(len(x)) + k)
    return np.sqrt((s[b] - s[a]) / (b - a) + 1e-15)


def bucle_que_cae(x, largo, raiz):
    """Corta en "largo" y deja un bucle en la segunda mitad, con el volumen parejo. El motor lo baja
    mientras suena, al ritmo en que se apagaba la cuerda de verdad."""
    n, paso = min(len(x), int(largo * FS)), int(.01 * FS)
    ventana = max(int(.12 * FS), int(5 * FS / (440 * 2 ** ((raiz - 69) / 12))))
    s = np.cumsum(np.r_[0, (x ** 2).sum(1)])
    c = np.arange(0, len(x), paso)
    a, b = np.maximum(0, c - ventana // 2), np.minimum(len(x), c + ventana // 2)
    e = 10 * np.log10((s[b] - s[a]) / (b - a) + 1e-15)
    k0, k1 = int(n * .45) // paso, n // paso
    if k1 - k0 < 20 or e[k0:k1].max() < e.max() - 45:
        return None
    # El ritmo se mide hasta cinco segundos más allá, mientras se siga oyendo.
    k2 = min(len(e), k0 + 500)
    bajo = np.nonzero(e[k0:k2] < e.max() - 58)[0]
    k2 = max(k1, k0 + bajo[0]) if len(bajo) else k2
    ritmo = -np.polyfit(np.arange(k0, k2) * .01, e[k0:k2], 1)[0]
    local = -np.polyfit(np.arange(k0, k1) * .01, e[k0:k1], 1)[0]
    if not .3 < ritmo < 24 or local > 40:
        return None  # se apaga sola tan rápido que no necesita bucle
    fino = np.interp(np.arange(n), c, e)
    parejo = np.where(np.arange(n) >= k0 * paso, 10 ** (np.clip(fino[k0 * paso] - fino, -40, 40) / 20), 1)[:, None]
    A, B, cruce, igual = motor.Grabacion(x[:n] * parejo, FS).bucle(k0 * paso, n)
    if not B or igual < .5:
        return None
    m = min(n, B + 64)
    y = x[:m] * np.where(np.arange(m) >= A, parejo[:m, 0] / parejo[A, 0], 1)[:, None]
    return y, A, B, cruce, igual, ritmo


def afinada(x, raiz, margen):
    """Cuánto se aparta de esa nota, en semitonos, o None si no se distingue."""
    q = motor.Grabacion(x, FS).nota()
    return q - raiz if q > 0 and abs(q - raiz) < margen else None


def conjunto(i, hay, raiz):
    """Junta las secciones que llegan a esa nota, cada una llevada a la afinación justa."""
    partes = []
    for v, h in zip(i.voces, hay):
        if not v.desde <= raiz <= v.hasta:
            continue
        n = min((k[0] for k in h), key=lambda n: abs(n - raiz))
        x = limpiar(abrir(h[(n, None)], True), n, i.inicio)
        d = afinada(x, n, 1.5) or 0
        largo = int(round(len(x) * 2 ** ((n + d - raiz) / 12)))
        x = sg.resample(x, largo, axis=0)
        x *= 10 ** ((-24 - sonoridad(x) + v.gan) / 20)
        a = (v.lado / 100 + 1) * np.pi / 4
        partes.append(x.mean(1, keepdims=True) * .55 * np.sqrt(2) * [np.cos(a), np.sin(a)] + x * .45)
    n = min(len(p) for p in partes)
    return sum(p[:n] for p in partes)


def doblar(x, raiz):
    """Una copa frotada se apaga por completo varias veces por segundo, al pasar el dedo por sus nodos. Aquí
    suena junto a otro momento de la misma toma, elegido para que nunca se apaguen los dos a la vez, y girado
    un cuarto de vuelta para que no se anulen. Cada uno se carga hacia un lado."""
    z = sg.hilbert(x.mean(1))
    f = 440 * 2 ** ((raiz - 69) / 12)
    base = sg.sosfiltfilt(sg.butter(2, .2 * f, fs=FS, output="sos"), z * np.exp(-2j * np.pi * f * np.arange(len(z)) / FS))
    a = np.abs(base)
    n = min(len(z) - FS, int(6 * FS))
    d = max(range(int(.12 * FS), FS, 220), key=lambda d: np.percentile(np.hypot(a[:n:50], a[d:d + n:50]), 4))
    giro = np.angle(np.sum((base[:n] * np.conj(base[d:d + n])) ** 2)) / 2 - 2 * np.pi * f * d / FS + np.pi / 2
    u, v = z[:n].real, (z[d:d + n] * np.exp(1j * giro)).real
    sube = np.minimum(1, np.arange(n) / (.08 * FS))
    y = np.c_[u + .4 * v * sube, .4 * u + v * sube]
    e = volumen(y, .1)
    entra = np.clip((np.arange(n) / FS - .1) / .4, 0, 1)  # el comienzo queda como es
    return y * (np.clip((np.median(e) / e) ** .7, .3, 4) ** entra)[:, None]


def domar(x, techo):
    """Un bajo grabado directo trae en el ataque una punta de unos milisegundos, muy por encima de la nota. No
    se oye más fuerte por ella, pero obliga a bajar todo lo demás: aquí se redondea, como lo haría un amplificador."""
    a = np.abs(x).max(1)
    i = int(a[:int(.12 * FS)].argmax())
    cuerpo = np.sqrt((x[i + int(.04 * FS):i + int(.16 * FS)] ** 2).mean())
    g = np.minimum(1, (cuerpo * 10 ** (techo / 20) / np.maximum(maximum_filter1d(a, int(.003 * FS)), 1e-9)) ** .85)
    v = np.hanning(int(.002 * FS))
    return x * np.convolve(np.pad(g, len(v), mode="edge"), v / v.sum(), "same")[len(v):-len(v), None]


def tratar(f, i, raiz, frac):
    x = f if isinstance(f, np.ndarray) else limpiar(abrir(f, i.estereo), raiz, i.inicio)
    x = domar(x, i.techo) if i.techo else x
    x = doblar(x, raiz) if i.doble else x
    largo = i.largo[0] * (i.largo[1] / i.largo[0]) ** frac
    g = motor.Grabacion(x, FS)
    medida = next((a - raiz for a in (i.alturas or {}).values() if a % 1 and round(a) == raiz), None)
    desvio = afinada(x, raiz, 1.4 if i.bucle == "sigue" else .7) if medida is None else medida
    z = dict(archivo="" if isinstance(f, np.ndarray) else f.name, desvio=desvio, bucleA=0, bucleB=0, cruce=0, caida=0, igual=0)
    r = None
    if i.bucle == "cae":
        r = bucle_que_cae(x, largo, raiz)
        if r:
            x, z["bucleA"], z["bucleB"], z["cruce"], z["igual"], z["caida"] = r
    elif i.bucle == "sigue":
        n = min(len(x), int(largo * FS))
        # Los cambios lentos de volumen, al repetirse, sonarían a bombeo. El vibrato se deja.
        e = volumen(x[:n], .45)
        k0 = int(np.argmax(e > np.median(e) * .8))
        k0 = min(k0 + int(.12 * FS), n // 2)
        parejo = np.where(np.arange(n) >= k0, np.clip(e[k0] / e, .1, 10), 1)
        A, B, cruce, igual = motor.Grabacion(x[:n] * parejo[:, None], FS).bucle(0, n)
        if B:
            m = min(n, B + 64)
            x = x[:m] * np.where(np.arange(m) >= A, parejo[:m] / parejo[A], 1)[:, None] if A >= k0 else x[:m] * parejo[:m, None]
            z.update(bucleA=A, bucleB=B, cruce=cruce, igual=igual)
            r = True
    if not r:
        # Termina sola: se apaga de a poco para no cortarse.
        n = min(len(x), int(largo * FS * (1.5 if i.bucle == "cae" else 1)))
        e = nivel(x[:n], int(.02 * FS))
        vivo = np.nonzero(e > e.max() * 10 ** (-62 / 20))[0]
        n = min(n, (vivo[-1] + 2) * int(.02 * FS)) if len(vivo) else n
        x = x[:n].copy()
        k = int(n * i.fin)
        x[n - k:] *= (np.cos(np.linspace(0, np.pi, k)) * .5 + .5)[:, None]
    pico = np.abs(x).max()
    x = x * (.89 / pico)
    z["lufs"] = sonoridad(x)
    return x, z


def armar(nombre):
    i = INSTRUMENTOS[nombre]
    hay = archivos(i)
    raices = elegir(hay, i)
    trozos, zonas, van = [], [], 0
    hueco = np.zeros((2048, 2 if i.estereo else 1))
    capas = sorted(i.capas.items(), key=lambda c: c[1])
    for k, r in enumerate(raices):
        frac = k / max(1, len(raices) - 1)
        for j, (c, hasta) in enumerate(capas):
            x, z = tratar(conjunto(i, hay, r) if i.voces else hay[(r, c)], i, r, frac)
            z.update(raiz=r, desde=0 if k == 0 else (raices[k - 1] + r) // 2 + 1, hasta=127 if k == len(raices) - 1 else (r + raices[k + 1]) // 2,
                     suave=1 if j == 0 else capas[j - 1][1] + 1, fuerte=hasta, inicio=van, fin=van + len(x), lado=round((frac - .5) * 2 * i.abanico))
            trozos += [x, hueco]
            zonas.append(z)
            van += len(x) + len(hueco)
    # Todas las teclas igual de fuertes: la más baja manda y las demás se acercan a ella.
    meta = np.median([z["lufs"] for z in zonas]) - 3
    comun = np.median([z["desvio"] for z in zonas if z["desvio"] is not None] or [0])
    x = np.vstack(trozos)
    peso = escribir_ogg(nombre, x, i.calidad)
    l = [f"// {i.titulo}", f"// {i.credito}", "// Preparado por herramientas/instrumentos.py", f"<global> sample={nombre}.ogg" + (" loop_mode=loop_continuous" if i.bucle else "")]
    for z in zonas:
        d = z["desvio"] if i.afinar and z["desvio"] is not None else comun
        o = dict(lokey=z["desde"], hikey=z["hasta"], pitch_keycenter=z["raiz"], lovel=z["suave"], hivel=z["fuerte"], offset=z["inicio"], end=z["fin"] - 1)
        if z["bucleB"]:
            o.update(loop_start=z["inicio"] + z["bucleA"], loop_end=z["inicio"] + z["bucleB"] - 1, loop_crossfade=round(z["cruce"], 4))
        elif i.bucle:
            o["loop_mode"] = "no_loop"
        if z["caida"]:
            o["aurora_caida"] = round(z["caida"], 2)
        if round(-100 * d):
            o["tune"] = round(-100 * d)
        o["volume"] = round(meta - z["lufs"], 1)
        if z["lado"]:
            o["pan"] = z["lado"]
        if o["lovel"] == 1 and o["hivel"] == 127:
            del o["lovel"], o["hivel"]
        l.append("<region> " + " ".join(f"{a}={b}" for a, b in o.items()))
    (SALIDA / f"{nombre}.sfz").write_text("\n".join(l) + "\n")
    print(f"{nombre}: {len(raices)} notas, {len(zonas)} grabaciones, {len(x) / FS:.0f} s, {peso / 1024:.0f} KB; "
          f"desvío hasta {max([abs(z['desvio'] - comun) for z in zonas if z['desvio'] is not None] or [0]) * 100:.0f} cents, {sum(z['desvio'] is None for z in zonas)} sin nota, "
          f"{sum(1 for z in zonas if z['bucleB'])} con bucle (el peor calza {min([z['igual'] for z in zonas if z['bucleB']] or [1]):.2f})")
    return zonas


def leer_sfz(nombre):
    """Las zonas de un .sfz escrito aquí, listas para el motor."""
    comun, r, abiertos = {}, [], {}
    for l in (SALIDA / f"{nombre}.sfz").read_text().splitlines():
        m = re.match(r"<(global|region)> (.*)", l)
        if not m:
            continue
        o = dict(p.split("=", 1) for p in m[2].split())
        if m[1] == "global":
            comun = o
            continue
        o = {**comun, **o}
        n = lambda k, d=0: float(o.get(k, d))  # noqa: E731
        if o["sample"] not in abiertos:
            abiertos[o["sample"]] = motor.Grabacion(*sf.read(SALIDA / o["sample"], always_2d=True, dtype="float32"))
        t = n("key", -1)
        r.append(dict(audio=abiertos[o["sample"]], desde=n("lokey", max(0, t)), hasta=n("hikey", t if t >= 0 else 127), suave=n("lovel", 1), fuerte=n("hivel", 127), raiz=n("pitch_keycenter", t if t >= 0 else 60), afinar=n("tune") / 100, volumen=10 ** ((n("volume") + n("global_volume")) / 20),
                      lado=n("pan") / 100, inicio=n("offset"), fin=n("end") + 1, bucle=int("loop_start" in o and o.get("loop_mode") != "no_loop"), bucleA=n("loop_start"), bucleB=n("loop_end") + 1 if "loop_end" in o else 0,
                      cruce=n("loop_crossfade"), caida=n("aurora_caida"), vuelta=n("seq_position", 1) - 1, vueltas=n("seq_length", 1), grupo=n("group")))
    return r


def tocar(zonas, altura, fuerza=.8, seg=3., suelta=None, params=()):
    m = motor.Motor(FS).tipo("cinta").zonas(zonas)
    for p, v in params:
        m.param(p, v)
    m.on(altura, fuerza)
    if suelta is None:
        return m.oir(seg)
    a = m.oir(suelta)
    m.off(altura)
    return np.vstack([a, m.oir(seg - suelta)])


def de_fabrica():
    """Los presets de la app que usan grabaciones: máquina, archivo y perillas."""
    app = AQUI.parent / "app/src/commonMain/kotlin/cl/kadmiel/auroralab"
    ci = dict(re.findall(r"const val (\w+) = (\d+)", re.search(r"object Ci \{(.*?)\}", (app / "Modelo.kt").read_text())[1]))
    s = (app / "Fabrica.kt").read_text()
    for archivo, v in re.findall(r'\n        i\("[^"]+", "([^"]+)"([^\n]*)', s):
        yield "cinta", archivo, [(int(ci[a]), float(b)) for a, b in re.findall(r"Ci\.(\w+) to ([\d.]+)f", v)]
    for archivo in re.findall(r'\n        k\("[^"]+", "([^"]+)"', s):
        yield "pulso", archivo, [(g * 4 + 2, 1.) for g in range(8)]


# Los que se tocan en el registro grave se miden ahí y con una sola nota.
GRAVES = {"bajo": 40, "contrabajo": 40, "tuba": 41, "timbales": 48}


def igualar(cuales):
    """Un acorde, o un compás de batería, debe sonar igual de fuerte con todos."""
    for maquina, n, perillas in de_fabrica():
        if cuales and n not in cuales:
            continue
        ruta = SALIDA / f"{n}.sfz"
        ruta.write_text(re.sub(r" global_volume=\S+", "", ruta.read_text()))
        zonas = leer_sfz(n)
        m = motor.Motor().tipo(maquina)
        for p, v in perillas:
            m.param(p, v)
        m.zonas(zonas).oir(.05)
        if n == "bateria" or maquina == "pulso":
            meta, tope = -13, .95
            x = []
            for g in ([36, 42], [42], [38, 42], [42], [36, 42], [36], [39 if maquina == "pulso" else 38, 42], [46]):
                for t in g:
                    m.on(t, .85)
                x.append(m.oir(.125))
            x = np.vstack(x + [m.oir(.8)])
        else:
            raices = sorted({int(z["raiz"]) for z in zonas})
            b = max(raices[0], min(60, raices[-1] - 7))
            notas = [GRAVES[n]] if n in GRAVES else [b, b + 4, b + 7]
            meta, tope = -17 if n in GRAVES else -15, .72
            for t in notas:
                m.on(t, .8)
            x = m.oir(2.2)
        d = min(meta - sonoridad(x, .4), db(tope / np.abs(x).max()), 18)
        ruta.write_text(ruta.read_text().replace("<global>", f"<global> global_volume={d:.1f}", 1))
        print(f"{maquina} {n}: {d:+.1f} dB, queda en {sonoridad(x, .4) + d:.1f} LUFS con pico {np.abs(x).max() * 10 ** (d / 20):.2f}")


def novedad(x):
    """Cuánto cambia el espectro de un momento al siguiente, cada 5 ms."""
    h, n = 220, 2048
    f = np.lib.stride_tricks.sliding_window_view(np.pad(x.mean(1), n // 2), n)[::h] * np.hanning(n)
    s = np.log(np.abs(np.fft.rfft(f)) + np.abs(x).max() * n * 2e-5)
    return np.r_[0, np.abs(np.diff(s, axis=0)).mean(1)]


def cerca(x, r):
    """Cuánto se aleja de la nota r el parcial más fuerte que hay a su alrededor, en semitonos."""
    s = x[int(.12 * FS):int(1.6 * FS)].mean(1)
    e, k = np.abs(np.fft.rfft(s * np.hanning(len(s)), 1 << 19)), 440 * 2 ** ((r - 69) / 12) * (1 << 19) / FS
    a, b = int(k * 2 ** (-.8 / 12)), int(k * 2 ** (.8 / 12)) + 1
    return 12 * np.log2((a + e[a:b].argmax()) / k)


def vaiven(e):
    """Lo más que se aparta el volumen de una recta, en decibeles."""
    k = np.arange(len(e))
    return np.abs(e - np.polyval(np.polyfit(k, e, 1), k)).max()


def medir(nombre):
    zonas = leer_sfz(nombre)
    i = INSTRUMENTOS[nombre]
    cents, uniones, saltos, fuertes, quejas = [], [], [], [], []
    for z in zonas:
        r, f = int(z["raiz"]), (z["suave"] + z["fuerte"]) / 254
        x = tocar(zonas, r, f, 6 if z["bucle"] else 2.5)
        q = motor.Grabacion(x, FS).nota()
        if i.afinar and q > 0:
            q = (q - r + 6) % 12 - 6  # a veces oye la octava, y eso no es estar desafinado
            q = min(q, cerca(x, r), key=abs) if abs(q) > .08 else q  # o un parcial, en los que no son armónicos
            cents.append(q * 100)
            if abs(q) > .08:
                quejas.append(f"{r}: {q * 100:+.0f} cents")
        fuertes.append(sonoridad(x[:FS * 2]))
        if z["bucle"]:
            # Las vueltas caen en momentos conocidos: ahí no debe cambiar el sonido más que en el resto.
            largo, primera = (z["bucleB"] - z["bucleA"]) / FS, (z["bucleB"] - z["inicio"]) / FS
            d = novedad(x)
            t = np.arange(primera, 5.9, largo)
            junto = np.zeros(len(d), bool)
            for u in t:
                junto[max(0, int((u - .06) * FS / 220)):int((u + .06) * FS / 220)] = True
            fuera = d[int(.3 * FS / 220):int(5.9 * FS / 220)][~junto[int(.3 * FS / 220):int(5.9 * FS / 220)]]
            # Un cambio de menos de medio decibel no se oye, por parejo que sea el sonido.
            u = d[junto].max() / max(np.percentile(fuera, 90), .055) if junto.any() and len(fuera) else 1
            uniones.append(u)
            e = 20 * np.log10(nivel(x[int(min(primera, 4) * FS):int(5.9 * FS)], int(.05 * FS)))
            e = e[:max(4, int(np.argmax(e < db(np.abs(x).max()) - 55)) or len(e))]  # lo que ya casi no se oye no cuenta
            v = vaiven(e)
            saltos.append(v)
            if v > 3.5 and not i.voces:  # el vibrato de quien toca también mueve el volumen
                capa = sorted(i.capas, key=lambda c: i.capas[c])[sorted({q["fuerte"] for q in zonas if q["raiz"] == r}).index(z["fuerte"])]
                o = limpiar(abrir(archivos(i)[(r, capa)], i.estereo), r, i.inicio)
                v = max(0, v - 1.35 * vaiven(20 * np.log10(nivel(o[int(max(.3, primera - largo - .4) * FS):int((primera + .3) * FS)], int(.05 * FS)) + 1e-9)))
            if u > 1.8 or v > 3.5:
                quejas.append(f"{r}/{f:.1f}: unión ×{u:.1f}, volumen ±{v:.1f} dB")
    p = lambda l, q: np.percentile(np.abs(l), q) if len(l) else 0  # noqa: E731
    print(f"{nombre}: afinación {p(cents, 50):.1f} cents (peor {p(cents, 100):.0f}); unión ×{p(uniones, 50):.2f} (peor ×{p(uniones, 100):.2f}); volumen en el bucle ±{p(saltos, 50):.1f} dB (peor {p(saltos, 100):.1f}); "
          f"sonoridad de {min(fuertes):.1f} a {max(fuertes):.1f} LUFS" + ("; REVISAR " + ", ".join(quejas) if quejas else ""))


if __name__ == "__main__":
    que, cuales = (sys.argv[1] if len(sys.argv) > 1 else ""), sys.argv[2:] or [*INSTRUMENTOS, "bateria"]
    if que == "traer":
        traer(sys.argv[2:])
    elif que == "armar":
        for n in cuales:
            armar_bateria() if n == "bateria" else armar(n)
        igualar([*cuales, *(PULSO if "bateria" in cuales else [])])
    elif que == "cajas":
        armar_cajas()
        igualar(list(PULSO))
    elif que == "igualar":
        igualar(sys.argv[2:])
    elif que == "medir":
        for n in cuales:
            if n in INSTRUMENTOS:  # la batería no tiene notas que afinar ni bucles
                medir(n)
    else:
        print(__doc__)
