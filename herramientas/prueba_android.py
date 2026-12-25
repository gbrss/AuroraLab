"""Instala el APK en un Android emulado, lo usa y falla si algo no responde."""
import pathlib
import re
import subprocess
import sys
import time

APP = "cl.kadmiel.auroralab.prueba"
apk, midi, salida = sys.argv[1], sys.argv[2], pathlib.Path(sys.argv[3])
salida.mkdir(exist_ok=True)
fallas = []


def adb(*a, binario=False):
    r = subprocess.run(["adb", *a], capture_output=True, stdin=subprocess.DEVNULL, timeout=180)
    return r.stdout if binario else (r.stdout + r.stderr).decode(errors="replace")


def sh(c):
    return adb("shell", c)


def foto(n):
    (salida / f"{n}.png").write_bytes(adb("exec-out", "screencap", "-p", binario=True))


def revisar(nombre, bien, detalle=""):
    print(("bien  " if bien else "FALLA ") + nombre, detalle, flush=True)
    if not bien:
        fallas.append(nombre)


print(sh("wm size"), sh("getprop ro.build.version.release"))
alto, ancho = sorted(map(int, re.search(r"(\d+)x(\d+)", sh("wm size")).groups()))
E = min(alto / 412, ancho / 860)
W = ancho / E


def tocar(x, y, espera=0.7):
    """Coordenadas de la interfaz; x negativa cuenta desde la derecha."""
    x = W + x if x < 0 else x
    sh(f"input tap {int(x * E)} {int(y * E)}")
    time.sleep(espera)


def buscar(patron, intentos=12):
    """Toca un elemento de las pantallas del sistema por su texto."""
    for _ in range(intentos):
        sh("uiautomator dump /sdcard/v.xml")
        x = sh("cat /sdcard/v.xml")
        for n in re.findall(r"<node [^>]*>", x):
            t = " ".join(re.findall(r'(?:text|content-desc)="([^"]*)"', n))
            if re.search(patron, t):
                a, b, c, d = map(int, re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', n).groups())
                sh(f"input tap {(a + c) // 2} {(b + d) // 2}")
                time.sleep(2)
                return True
        time.sleep(1)
    return False


def hay(patron, intentos=6):
    for _ in range(intentos):
        sh("uiautomator dump /sdcard/v.xml")
        if re.search(patron, sh("cat /sdcard/v.xml")):
            return True
        time.sleep(1)
    return False


def al_frente():
    return APP in sh("dumpsys activity activities | grep -E 'ResumedActivity'")


print(adb("install", "-r", apk))
if "Success" not in adb("shell", f"pm path {APP} && echo Success"):
    sys.exit("No se pudo instalar")
sh("settings put secure immersive_mode_confirmations confirmed")
sh("logcat -c")
print(sh(f"am start -W -n {APP}/cl.kadmiel.auroralab.MainActivity"))
time.sleep(8)
foto("1-inicio")
revisar("abre", al_frente())
pistas = sh("dumpsys media.audio_flinger")
pid = sh(f"pidof {APP}").strip()
revisar("proceso vivo", bool(pid), pid)
revisar("salida de audio abierta", bool(pid) and re.search(rf"\b{pid}\b", pistas) is not None or "AAudio" in sh("dumpsys media.aaudio"))
tocar(-37, 40, 2)
foto("2-sonando")
tocar(32, 32, 1.5)
foto("3-menu")
sh("input keyevent 4")
time.sleep(1)
revisar("Atrás vuelve sin cerrar", al_frente())
tocar(-140, 236, 1.5)
foto("4-editor")
tocar(450, 200, 1)
foto("5-nota-nueva")
sh("input keyevent 4")
time.sleep(1)
tocar(-37, 40)

# Presets: exportar, encontrar el archivo y volver a importarlo.
tocar(32, 152, 1.5)
sh("rm -f /sdcard/Download/*.aurora")
tocar(450, 380, 3)
foto("6-exportar")
revisar("el sistema ofrece guardar", buscar(r"(?i)^\s*(save|guardar)\s*$"))
time.sleep(1)
archivos = sh("find /sdcard/ -name '*aurora*' -type f 2>/dev/null").split()
texto = sh(f"cat '{archivos[0]}'") if archivos else ""
revisar("preset exportado", "auroralab-preset" in texto and "resonancia" in texto, str(archivos))
foto("7-exportado")
tocar(200, 380, 3)
aparece = buscar(r"^\s*Neblina\.aurora\s*$")
if aparece and not al_frente():
    print("\n".join("nodo  " + n[:420] for n in re.findall(r"<node [^>]*Neblina[^>]*>", sh("cat /sdcard/v.xml"))))
    print("foco ", sh("dumpsys window | grep -E 'mCurrentFocus|mCurrentRotation'"))
    foto("12-selector")
    buscar(r"^\s*Neblina\.aurora\s*$")
revisar("aparece al importar", aparece)
time.sleep(1)
foto("8-importado")
revisar("vuelve a la app", al_frente())
revisar("preset importado", hay("Preset Neblina 2"))

# Salir y volver, y muchos toques al azar.
sh("input keyevent 3")
time.sleep(2)
sh(f"am start -n {APP}/cl.kadmiel.auroralab.MainActivity")
time.sleep(3)
foto("9-de-vuelta")
revisar("vuelve desde el inicio", al_frente())

# Controlador MIDI virtual: entra por el mismo camino que uno USB.
tocar(32, 213, 1)
print(adb("install", "-r", midi))
hay("Suena", 20)
foto("10-controlador")
revisar("reconoce el controlador", hay("Controlador de prueba"))
revisar("lee sus perillas", hay("control: 74, valor 100"))
revisar("lee sus teclas", hay("Suena Do4"))
print("\n".join("midi  " + l for l in adb("logcat", "-b", "all", "-d").splitlines() if re.search(r"AuroraMidi|AuroraLab |MidiService|MidiDevice|freez\w*.*kadmiel|kadmiel.*froz", l))[-3500:])
adb("uninstall", "cl.kadmiel.controlador")
time.sleep(2)
revisar("suelta las teclas al desconectar", hay("Toca una tecla"))
print(sh(f"monkey -p {APP} --throttle 40 --pct-syskeys 0 --pct-appswitch 0 --pct-anyevent 0 -s 7 1500")[-400:])
time.sleep(2)
foto("11-toques-al-azar")
log = adb("logcat", "-d")
(salida / "logcat.txt").write_text(log)
malos = [l for l in log.splitlines() if re.search(r"FATAL EXCEPTION|Fatal signal|ANR in " + re.escape(APP), l)]
revisar("sin cierres", not malos and sh(f"pidof {APP}").strip() == pid, "\n".join(malos[:5]))
if malos:
    i = log.index(malos[0])
    print(log[i:i + 5000])
print("Memoria:", re.findall(r"TOTAL PSS:\s+\d+", sh(f"dumpsys meminfo {APP}")))
print("Cuadros:", re.findall(r"(?:Total frames rendered|Janky frames|50th percentile|90th percentile): .*", sh(f"dumpsys gfxinfo {APP}"))[:4])
sys.exit(1 if fallas else 0)
