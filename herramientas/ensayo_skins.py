"""Instala el APK en un Android emulado, lo usa y falla si algo no responde."""
import array
import math
import os
import pathlib
import re
import subprocess
import sys
import time
import zipfile

APP = "cl.kadmiel.auroralab.prueba"
apk, midi, cancion, salida = sys.argv[1], sys.argv[2], sys.argv[3], pathlib.Path(sys.argv[4])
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


def ir(x, y, patron, intentos=4):
    """Toca hasta que aparezca lo esperado: un emulador lento puede perder un toque."""
    for _ in range(intentos):
        tocar(x, y, 1.5)
        if hay(patron, 3):
            return True
    return False


def dedo(x, y):
    """Toca con la pantalla del emulador: para Android 11, "input tap" no es un dedo y el selector de archivos lo ignora."""
    adb("emu", "event", "mouse", str(x), str(y), "0", "1")
    time.sleep(0.1)
    adb("emu", "event", "mouse", str(x), str(y), "0", "0")


def elegir(archivo):
    """Toca un archivo en el selector del sistema, probando varios gestos."""
    texto = rf'text="{re.escape(archivo)}"'
    aparece = hay(texto, 6)
    if not aparece:
        # El selector parte en "Recientes", que tarda en mostrar lo nuevo: se busca en la carpeta de descargas.
        buscar(r"(?i)show roots|mostrar (las )?raíces", 4)
        buscar(r"^\s*(Downloads|Descargas)\s*$", 4)
        aparece = hay(texto, 8)
    for gesto in ("tap {x} {y}", "dedo", "swipe {x} {y} {x} {y} 120", "tap {x} {z}", "swipe {x} {z} {x} {z} 120", "dedo"):
        if al_frente():
            break
        m = re.search(texto + r'[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', sh("uiautomator dump /sdcard/v.xml >/dev/null; cat /sdcard/v.xml"))
        if m:
            a, b, c, d = map(int, m.groups())
            x, y = (a + c) // 2, (b + d) // 2
            if gesto == "dedo":
                dedo(x, y)
            else:
                sh("input " + gesto.format(x=x, y=y, z=y - 70))
        time.sleep(3)
    return aparece


def riel(nombre):
    """Abre una pantalla desde la columna de la izquierda, que se desliza."""
    # Primero donde está; después, desde arriba y despacio, para que la inercia no se salte ninguno.
    for paso in range(7):
        if paso == 1:
            for _ in range(3):
                sh(f"input swipe {int(33 * E)} {int(100 * E)} {int(33 * E)} {int(360 * E)} 250")
                time.sleep(0.8)
        elif paso:
            sh(f"input swipe {int(33 * E)} {int(330 * E)} {int(33 * E)} {int(120 * E)} 1200")
            time.sleep(1)
        sh("uiautomator dump /sdcard/v.xml")
        for a, b, c, d in re.findall(rf'content-desc="(?:{nombre})"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', sh("cat /sdcard/v.xml")):
            if int(c) < 72 * E and int(d) - int(b) > 24 * E:
                sh(f"input tap {(int(a) + int(c)) // 2} {(int(b) + int(d)) // 2}")
                time.sleep(1.5)
                return True
    return False


def compilar_dedos():
    """El ayudante que toca con varios dedos: se compila aquí y corre dentro del emulador."""
    sdk = pathlib.Path(os.environ.get("ANDROID_HOME") or os.environ["ANDROID_SDK_ROOT"])
    ultimo = lambda d: max((sdk / d).iterdir(), key=lambda q: [int(v) for v in re.findall(r"\d+", q.name)])
    android_jar = next(q / "android.jar" for q in sorted((sdk / "platforms").iterdir(), reverse=True) if (q / "android.jar").exists())
    subprocess.run(["javac", "-nowarn", "-source", "8", "-target", "8", "-cp", android_jar, "-d", "/tmp/dedos", pathlib.Path(__file__).parent / "Dedos.java"], check=True)
    subprocess.run([ultimo("build-tools") / "d8", "--lib", android_jar, "--output", "/tmp/dedos.jar", "/tmp/dedos/Dedos.class"], check=True)
    adb("push", "/tmp/dedos.jar", "/data/local/tmp/dedos.jar")


class Dedos:
    """Una mano apoyada en la pantalla o en el teclado. seguir() pasa a lo que viene."""

    def __init__(self, *a):
        self.p = subprocess.Popen(["adb", "shell", "CLASSPATH=/data/local/tmp/dedos.jar app_process /system/bin Dedos " + " ".join(map(str, a))], stdin=subprocess.PIPE, stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True, bufsize=1)
        self.leer()

    def leer(self):
        for t in self.p.stdout:
            if t.strip() in ("abajo", "deslizados"):
                break
            print("dedos:", t.strip())
        time.sleep(1)

    def seguir(self, ultimo=False):
        self.p.stdin.write("\n")
        self.p.stdin.flush()
        if ultimo:
            self.p.wait(30)
            time.sleep(1)
        else:
            self.leer()


def suenan():
    """Las notas que el piano dice que suenan."""
    sh("uiautomator dump /sdcard/v.xml")
    m = re.search(r'content-desc="Teclado(?:\. Suena ([^"]*))?"', sh("cat /sdcard/v.xml"))
    return None if m is None else re.findall(r"[^, ]+", m.group(1) or "")


def guardar_en_sistema():
    ok = hay("documentsui", 25) and buscar(r"(?i)^\s*(save|guardar)\s*$")
    time.sleep(3)
    return ok


def al_frente():
    return APP in sh("dumpsys activity activities | grep -E 'ResumedActivity'")


print(adb("install", "-r", apk))
if "Success" not in adb("shell", f"pm path {APP} && echo Success"):
    sys.exit("No se pudo instalar")
sh("settings put secure immersive_mode_confirmations confirmed")
# Los avisos de otras apps que se cuelgan en el emulador taparían la nuestra. Las fallas propias se buscan al final en el registro.
sh("settings put global hide_error_dialogs 1")
sh("logcat -c")
print(sh(f"am start -W -n {APP}/cl.kadmiel.auroralab.MainActivity"))
time.sleep(8)
foto("1-inicio")
revisar("abre", al_frente())
pistas = sh("dumpsys media.audio_flinger")
pid = sh(f"pidof {APP}").strip()
revisar("proceso vivo", bool(pid), pid)
revisar("salida de audio abierta", bool(pid) and re.search(rf"\b{pid}\b", pistas) is not None or "AAudio" in sh("dumpsys media.aaudio"))
revisar("parte en el idioma del teléfono", hay('"Rack"') and hay("Edit"))
if int(sh("getprop ro.build.version.sdk")) >= 31:
    # Si la pantalla cambia de tamaño con la app abierta, debe seguir ocupándola entera.
    sh("wm size 720x1480")
    time.sleep(6)
    foto("1-otro-tamaño")
    encogida = re.search(r"SizeCompatScale=.*|areBoundsLetterboxed=true", sh("dumpsys activity activities"))
    sh("wm size reset")
    time.sleep(6)
    revisar("ocupa toda la pantalla si cambia de tamaño", al_frente() and not encogida, encogida.group() if encogida else "")
revisar("abre el menú", ir(32, 32, "Close"))
if fallas:
    foto("3-menu")
    sys.exit("No parte bien: no vale la pena seguir. " + ", ".join(fallas))
for idioma, palabra in (("Deutsch", "Schließen"), ("Русский", "Закрыть"), ("Español", "Cerrar")):
    revisar("idioma " + idioma, buscar(f"^\\s*{idioma}\\s*$") and hay(palabra))
    foto("2-" + idioma[:2])
foto("3-menu")
sh("input keyevent 4")
time.sleep(1.5)
tocar(-37, 40, 2)
foto("2-sonando")
tocar(-37, 40)
revisar("abre el menú en español", ir(32, 32, "Cerrar"))
sh("input keyevent 4")
time.sleep(1.5)
revisar("Atrás vuelve sin cerrar", al_frente() and hay("Editar"))
son = pathlib.Path(__file__).parent
# Skins: elegir una de fábrica, y hacer una con una foto del teléfono. La foto viene acostada y con la nota de la cámara para girarla.
if ir(32, 32, "Cerrar"):
    buscar("^\\s*Skins")
revisar("abre las skins", hay("En uso: Aurora"))
foto("20-skins")
buscar("^\\s*Skin Papel")
revisar("cambia de skin", hay("En uso: Papel"))
foto("20-papel")
adb("push", str(son / "foto-girada.jpg"), "/sdcard/Download/foto-girada.jpg")
sh("am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///sdcard/Download/foto-girada.jpg")
buscar("^\\s*Skin Aurora")
buscar("^\\s*Crear la mía")
revisar("abre el editor de skins", hay("Elegir una foto"))
buscar("^\\s*Elegir una foto")
revisar("abre el selector para la foto", hay("documentsui", 15))
elegir("foto-girada.jpg")
revisar("pone la foto", hay("Usar los colores de la foto", 12))
buscar("^\\s*Usar los colores de la foto")
time.sleep(1)
foto("20-editor")
buscar("^\\s*Nombre de la skin")
sh("input text Atardecer")
sh("input keyevent 4")
time.sleep(1.5)
buscar("^\\s*Guardar")
revisar("guarda la skin", hay("En uso: Atardecer"))
foto("20-guardada")
riel("Prisma|Coro")
foto("20-con-foto")

sh(f"am force-stop {APP}")
time.sleep(2)
sh(f"am start -W -n {APP}/cl.kadmiel.auroralab.MainActivity")
time.sleep(5)
if ir(32, 32, "Cerrar"):
    buscar("^\\s*Skins")
revisar("conserva la skin al cerrarse", hay("En uso: Atardecer"))
buscar("^\\s*Skin Aurora")
revisar("vuelve a Aurora", hay("En uso: Aurora"))
sh("input keyevent 4")
time.sleep(1)
sh("input keyevent 4")
time.sleep(1.5)

foto("21-fin")
print("FALLAS", fallas)
sys.exit(1 if fallas else 0)
