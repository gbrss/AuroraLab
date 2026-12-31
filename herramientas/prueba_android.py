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
CORTA = os.environ.get("CORTA") == "1"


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
# La primera vez se ofrece la guía: se salta.
buscar(r"Skip the guide", 4)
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
revisar("abre el editor", ir(-140, 236, "Rejilla de notas"))
foto("4-editor")
tocar(450, 200, 1)
foto("5-nota-nueva")
sh("input keyevent 4")
time.sleep(1.5)

# La prueba corta se salta todo esto: abre, toca, se cierra, vuelve y se actualiza sola.
if not CORTA:
    # Efectos: poner una distorsión a la primera máquina.
    revisar("abre los efectos", riel("Efectos") and hay("Dos por máquina"))
    revisar("ofrece los efectos", buscar("^\\s*Agregar efecto a Ácida") and hay("Compresor"))
    foto("5-elegir")
    buscar("^\\s*Distorsión")
    revisar("pone el efecto", hay("Distorsión de Ácida"))
    foto("5-efectos")

    # Las máquinas nuevas: agregar cada una, tocar una nota y mirar que siga viva.
    for maquina in ("Cobre", "Giro", "Fibra", "Marea", "Píxel", "Verbo", "Trama", "Cinta"):
        revisar("abre el rack", riel("Rack") and hay("Agregar " + maquina))
        revisar("agrega " + maquina, buscar(f"^\\s*Agregar {maquina}") and hay("Editar"))
        sh(f"input swipe {int(400 * E)} {int(370 * E)} {int(400 * E)} {int(370 * E)} 600")
        foto("5-" + maquina[:3])

    # Varios dedos que se posan juntos y se deslizan, sobre una máquina que toca acordes.
    compilar_dedos()
    riel("Marea")
    tecla = (W - 174) / 15
    for n in (3, 4, 5):
        d = Dedos("dedos", 380 * E, 2 * tecla * E, *[(83 + tecla * (2 * i + 0.5)) * E for i in range(n)])
        antes = suenan()
        d.seguir()
        despues = suenan()
        foto(f"5-dedos-{n}")
        d.seguir(True)
        revisar(f"deslizan {n} dedos juntos", antes and despues and len(antes) == len(despues) == n and antes[1:] == despues[:-1] and suenan() == [], f"{antes} {despues} {suenan()}")

    # El teclado de un computador conectado al teléfono: A, D y G, y después la octava.
    d = Dedos("teclas", 30, 32, 34)
    acorde = suenan()
    foto("5-teclado")
    d.seguir(True)
    revisar("toca con un teclado conectado", acorde is not None and [v[:-1] for v in acorde] == ["Do", "Mi", "Sol"] and suenan() == [], str(acorde))

    # Si el teléfono se queda con el toque, la app avisa y lleva a los ajustes.
    Dedos("cortar", 380 * E, 2 * tecla * E, *[(83 + tecla * (2 * i + 0.5)) * E for i in range(3)]).seguir(True)
    revisar("avisa que el teléfono cortó el toque", hay("Abrir los ajustes"))
    foto("5-aviso-gestos")
    buscar("^\\s*No avisar más")
    revisar("al cerrarlo se sigue tocando", hay("Editar") and suenan() == [])

    # Con una escala puesta, las teclas de afuera suenan en la más cercana.
    revisar("abre las escalas", buscar("^\\s*Escala del teclado") and hay("Escala desde Do"))
    buscar("^\\s*Pentatónica menor")
    foto("5-escalas")
    buscar("^\\s*Listo")
    d = Dedos("dedos", 380 * E, 0, *[(83 + tecla * (i + 0.5)) * E for i in (0, 2, 6)])
    en_escala = suenan()
    foto("5-en-escala")
    d.seguir()
    d.seguir(True)
    revisar("el teclado sigue la escala", en_escala is not None and [v[:-1] for v in en_escala] == ["Do", "Re#", "La#"] and suenan() == [], str(en_escala))
    buscar("^\\s*Escala del teclado")
    buscar("^\\s*Todas las notas")
    buscar("^\\s*Listo")

    # Compás de toda la canción.
    revisar("abre el compás", buscar("^\\s*Compás de 4/4, cambiar") and hay("Compás de 7/4"))
    buscar("^\\s*Compás de 3/4")
    foto("5-compas")
    sh("input keyevent 4")
    time.sleep(1.5)
    revisar("cambia a 3/4 y Atrás cierra el cuadro", al_frente() and hay("Compás de 3/4, cambiar") and not hay("Compás de 7/4", 1))
    buscar("^\\s*Deshacer")
    revisar("vuelve a 4/4", hay("Compás de 4/4, cambiar"))

    # Rack: duplicar, deshacer, rehacer, y cambiarle el nombre a la elegida.
    riel("Rack")
    revisar("duplica una máquina", buscar("^\\s*Duplicar la máquina") and hay("Elegir Marea 2"))
    buscar("^\\s*Deshacer")
    revisar("deshace la copia", not hay("Elegir Marea 2", 1))
    buscar("^\\s*Rehacer")
    revisar("rehace la copia", hay("Elegir Marea 2"))
    tocar(300, 78, 1.5)
    sh("input keyevent 123")
    sh("input text %scoro")
    time.sleep(1)
    sh("input keyevent 66")
    time.sleep(1.5)
    revisar("le cambia el nombre", hay("Elegir Marea coro"))
    foto("5-rack")
    buscar("^\\s*Reemplazar")
    revisar("la reemplaza por otra", buscar("^\\s*Reemplazar por Giro") and hay("Elegir Marea coro") and hay("Agregar otra"))
    foto("5-reemplazada")
    buscar("^\\s*Quitar\\s*$")

    # Dos toques en el título de la máquina le cambian el nombre; uno solo no hace nada.
    riel("Prisma")
    tocar(120, 20, 1.5)
    revisar("un toque en el título no hace nada", hay("Cambiar el nombre|Nombre de la máquina: Prisma") and not hay('"Listo"', 1))
    Dedos("doble", 20 * E, 0, 120 * E).seguir(True)
    time.sleep(1)
    revisar("dos toques abren el nombre", hay('"Listo"'))
    sh("input text Coro")
    time.sleep(1)
    foto("5-nombre")
    sh("input keyevent 66")
    time.sleep(1.5)
    revisar("queda el nombre nuevo", hay("Nombre de la máquina: Coro"))

    # Estilos de Pulso: se oyen al tocarlos, y Cancelar deja todo como estaba.
    riel("Pulso")
    revisar("abre los estilos", buscar("^\\s*Ritmos listos por estilo") and hay("Oír Reggaetón") and hay("Oír Vals"))
    buscar("^\\s*Oír Cumbia")
    time.sleep(2)
    foto("5-estilos")
    revisar("el estilo suena", hay("Suena en el patrón"))
    buscar("^\\s*Dejar el patrón como estaba")
    revisar("cancelar devuelve la batería", hay("Presets, (?!Cumbia)"))
    buscar("^\\s*Ritmos listos por estilo")
    buscar("^\\s*Oír Cumbia")
    buscar("^\\s*Base aquí, y variación")
    revisar("pone las tres partes", hay("Presets, Cumbia"))
    foto("5-cumbia")
    buscar("^\\s*Deshacer")
    revisar("se deshace de una vez", hay("Presets, (?!Cumbia)"))

    # Insertar y quitar compases.
    riel("Canción")
    antes = hay("14 compases")
    revisar("abre los compases", buscar("^\\s*Insertar o quitar compases") and hay("Toca o arrastra en la regla"))
    buscar("^\\s*Insertar compases vacíos")
    foto("5-compases")
    buscar("^\\s*Listo")
    revisar("inserta un compás", antes and hay("15 compases"))
    buscar("^\\s*Insertar o quitar compases")
    buscar("^\\s*Quitar estos compases")
    buscar("^\\s*Listo")
    revisar("quita un compás", hay("14 compases"))
    riel("Marea")

    # El botón Menú vuelve a la pantalla de antes, y Mezcla recuerda hasta dónde se deslizó.
    riel("Mezcla")


    def canales():
        """Los canales que se ven enteros, y dónde."""
        sh("uiautomator dump /sdcard/v.xml")
        l = re.findall(r'content-desc="Ir a ([^"]+)"[^>]*bounds="\[(\d+),\d+\]\[(\d+),', sh("cat /sdcard/v.xml"))
        return [(n, int(x1)) for n, x1, x2 in l if int(x2) - int(x1) > 150 * E]


    al_abrir = canales()
    sh(f"input swipe {int(600 * E)} {int(72 * E)} {int(250 * E)} {int(72 * E)} 900")
    time.sleep(2)
    a = canales()
    tocar(32, 32, 1.5)
    en_menu = hay("Nombre del proyecto", 3)
    tocar(32, 32, 1.5)
    revisar("Menú vuelve a la mezcla", en_menu and a != al_abrir and canales() == a, f"{al_abrir} {a} {canales()}")
    riel("Marea")
    riel("Mezcla")
    revisar("Mezcla recuerda su lugar", a != al_abrir and canales() == a, f"{canales()}")
    foto("5-mezcla")
    riel("Cinta")

    # Cinta: un sonido del teléfono, uno en el formato de los chats, y uno grabado aquí mismo.
    android = int(sh("getprop ro.build.version.sdk"))
    son = pathlib.Path(__file__).parent


    def traer_sonido(archivo, nota):
        """Lo importa desde la pantalla de sonidos y revisa que se le reconozca la nota."""
        adb("push", str(son / archivo), "/sdcard/Download/" + archivo)
        sh(f"am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///sdcard/Download/{archivo}")
        buscar("^\\s*(Poner|Agregar) un sonido")
        hay("Tus grabaciones")
        buscar("^\\s*Importar sonidos")
        revisar("abre el selector para " + archivo, hay("documentsui", 15))
        elegir(archivo)
        time.sleep(3)
        revisar("reconoce la nota de " + archivo, hay("raíz " + nota, 10))
        foto("5-" + archivo.split(".")[1])


    traer_sonido("prueba.flac", "Do4")
    traer_sonido("prueba.m4a", "Sol3")
    buscar("^\\s*(Poner|Agregar) un sonido")
    buscar("^\\s*Grabar con el micrófono")
    buscar(r"(?i)^\s*(while using the app|mientras se usa la app|allow|permitir)\s*$", 4)
    revisar("graba con el micrófono", hay("Grabando con el micrófono", 10))
    time.sleep(2)
    foto("5-microfono")
    buscar("^\\s*Terminar")
    revisar("guarda lo grabado", hay("Grabación 1", 12))
    foto("5-grabado")
    buscar("^\\s*Listo")

    # Verbo: escribir la letra con el teclado del teléfono, y que se vea mientras se escribe.
    riel("Verbo")
    revisar("abre la letra", buscar("^\\s*Escribir la letra") and hay("Para todos los patrones"))
    tocar(420, 130, 2)
    sh("input text luna%snueva")
    time.sleep(1)
    foto("5-letra")
    revisar("escribe la letra", hay("luna nueva"))
    buscar("^\\s*Listo")
    revisar("vuelve a la voz", hay("Escribir la letra"))
    sh(f"input swipe {int(400 * E)} {int(370 * E)} {int(400 * E)} {int(370 * E)} 600")
    foto("5-verbo")

    # Trama: poner un eco en el último lugar, tirar un cable con el dedo desde el nivel y ver que quede unido.
    riel("Trama")
    revisar("abre los cables", buscar("^\\s*Abrir los módulos") and hay("Montaje de módulos"))
    cw = (W - 174 - 136 - 85) / 4


    def lugar(col, fila, x, y):
        """Un punto de un módulo: x e y van de 0 a 1 dentro de él."""
        return 83 + 85 + col * (cw + 17) + cw * x, 54 + fila * 86.3 + 79.3 * y


    tocar(*lugar(3, 2, 0.5, 0.5), 1.5)
    revisar("ofrece los módulos", hay("en el lugar 12"))
    foto("5-modulos")
    revisar("pone el eco", buscar("^\\s*Poner Eco") and hay("Entrada Entra"))
    (x1, y1), (x2, y2) = lugar(2, 1, 1, 0.42), lugar(3, 2, 0, 0.42)
    sh(f"input swipe {int(x1 * E)} {int(y1 * E)} {int(x2 * E)} {int(y2 * E)} 900")
    time.sleep(1)
    foto("5-cable")
    buscar("^\\s*Entrada Entra")
    revisar("une los módulos con el dedo", hay("Ahora viene de Nivel 7"))
    buscar("^\\s*Cancelar")
    buscar("^\\s*Listo")
    riel("Píxel")
    if buscar("^\\s*Fórmula 1, editar"):
        revisar("ofrece fórmulas", buscar(r"^\s*Usar sin\(t\)\s*$"))
        foto("5-formulas")
        buscar("^\\s*Listo")
    riel("Ácida")

    def tarjeta(k):
        """Uno de los cuatro formatos para exportar."""
        tocar(83 + (k + 0.5) * (W - 174) / 4, 160, 1)


    # Exportar a WAV y a MIDI, y mirar los archivos.
    sh("rm -f /sdcard/Download/*.wav /sdcard/Download/*.mid /sdcard/Download/*.aurora")
    for formato, firma, minimo in (("WAV", "RIFF", 5_000_000), ("MIDI", "MThd", 1_000)):
        ir(32, 32, "Exportar o compartir")
        buscar("Exportar o compartir")
        hay("Audio sin pérdida")
        if formato == "MIDI":
            tarjeta(2)
        foto("5-exportar-" + formato)
        buscar("Guardar archivo")
        revisar("guarda " + formato, guardar_en_sistema())
        f = sh(f"ls /sdcard/Download/*.{'wav' if formato == 'WAV' else 'mid'}").strip().splitlines()[0]
        peso = int((re.findall(r"^\d+$", sh(f"stat -c %s '{f}'").strip()) or ["0"])[0])
        revisar(formato + " correcto", firma in sh(f"head -c 4 '{f}'") and peso > minimo, f"{f} {peso}")

    # Cada máquina por separado, en OGG y dentro de un ZIP.
    sh("rm -f /sdcard/Download/*.zip")
    ir(32, 32, "Exportar o compartir")
    buscar("Exportar o compartir")
    hay("Audio sin pérdida")
    tarjeta(1)
    buscar("^\\s*Por máquina\\s*$")
    foto("5-exportar-OGG")
    buscar("Guardar archivo")
    revisar("guarda por máquina", guardar_en_sistema())
    f = sh("ls /sdcard/Download/*.zip").strip().splitlines()[0]
    adb("pull", f, "/tmp/partes.zip")
    try:
        with zipfile.ZipFile("/tmp/partes.zip") as z:
            partes = {i.filename: (z.read(i)[:4], i.file_size) for i in z.infolist()}
    except (OSError, zipfile.BadZipFile) as error:
        partes = {"error": (str(error), 0)}
    revisar("cada máquina en su archivo", len(partes) >= 4 and all(n.endswith(".ogg") and a == b"OggS" and t > 20_000 for n, (a, t) in partes.items()), str(partes))
    buscar("^\\s*Todo junto\\s*$")
    tarjeta(0)
    riel("Ácida")

    # Presets: exportar, encontrar el archivo y volver a importarlo.
    revisar("abre los presets", ir(400, 28, "Exportar el actual"))
    revisar("abre la ventana de guardar", ir(450, 380, "documentsui"))
    foto("6-exportar")
    revisar("el sistema ofrece guardar", buscar(r"(?i)^\s*(save|guardar)\s*$"))
    time.sleep(1)
    archivos = sh("find /sdcard/ -name '*aurora*' -type f 2>/dev/null").split()
    texto = sh(f"cat '{archivos[0]}'") if archivos else ""
    revisar("preset exportado", "auroralab-preset" in texto and "resonancia" in texto, str(archivos))
    foto("7-exportado")
    hay("Importar archivo")
    ir(200, 380, "documentsui")
    revisar("aparece al importar", elegir("Neblina.aurora"))
    time.sleep(1)
    foto("8-importado")
    revisar("vuelve a la app", al_frente())
    revisar("preset importado", hay("Preset Neblina 2"))

    # Temas: elegir una de fábrica, y hacer una con una foto del teléfono. La foto viene acostada y con la nota de la cámara para girarla.
    if ir(32, 32, "Cerrar"):
        buscar("^\\s*Temas")
    revisar("abre los temas", hay("En uso: Aurora"))
    foto("20-skins")
    buscar("^\\s*Tema Papel")
    revisar("cambia de tema", hay("En uso: Papel"))
    foto("20-papel")
    adb("push", str(son / "foto-girada.jpg"), "/sdcard/Download/foto-girada.jpg")
    sh("am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///sdcard/Download/foto-girada.jpg")
    buscar("^\\s*Tema Aurora")
    buscar("^\\s*Crear el mío")
    revisar("abre el editor de temas", hay("Elegir una foto"))
    buscar("^\\s*Elegir una foto")
    revisar("abre el selector para la foto", hay("documentsui", 15))
    elegir("foto-girada.jpg")
    revisar("pone la foto", hay("Usar los colores de la foto", 12))
    buscar("^\\s*Usar los colores de la foto")
    time.sleep(1)
    foto("20-editor")
    buscar("^\\s*Nombre del tema")
    sh("input text Atardecer")
    sh("input keyevent 4")
    time.sleep(1.5)
    buscar("^\\s*Guardar")
    revisar("guarda el tema", hay("En uso: Atardecer"))
    foto("20-guardada")
    riel("Prisma|Coro")
    foto("20-con-foto")
    riel("Ácida")

    # Salir y volver, y muchos toques al azar.
    sh("input keyevent 3")
    time.sleep(2)
    sh(f"am start -n {APP}/cl.kadmiel.auroralab.MainActivity")
    time.sleep(3)
    foto("9-de-vuelta")
    revisar("vuelve desde el inicio", al_frente())

    # Controlador MIDI virtual: entra por el mismo camino que uno USB.
    # De paso se cierra la app a la fuerza, para ver que el trabajo se conserva.
    sh(f"am force-stop {APP}")
    print(adb("install", "-r", midi))
    time.sleep(4)
    sh(f"am start -W -n {APP}/cl.kadmiel.auroralab.MainActivity")
    time.sleep(4)
    pid = sh(f"pidof {APP}").strip()
    ir(400, 28, "Exportar el actual")
    revisar("conserva los presets al cerrarse", hay("Preset Neblina 2"))
    if ir(32, 32, "Cerrar"):
        buscar("^\\s*Temas")
    revisar("conserva el tema al cerrarse", hay("En uso: Atardecer"))
    buscar("^\\s*Tema Aurora")
    revisar("vuelve a Aurora", hay("En uso: Aurora"))
    sh("input keyevent 4")
    time.sleep(1)
    sh("input keyevent 4")
    time.sleep(1.5)
    riel("MIDI")
    hay("Asignar una perilla")
    hay("Suena", 15)
    foto("10-controlador")
    revisar("reconoce el controlador", hay("Controlador de prueba"))
    revisar("lee sus perillas", hay("control: 74, valor 100"))
    revisar("lee sus teclas", hay("Suena Do4"))
    adb("uninstall", "cl.kadmiel.controlador")
    time.sleep(2)
    revisar("suelta las teclas al desconectar", hay("Toca una tecla"))

    # Importar una canción MIDI con el mismo selector.
    revisar("se ofrece para abrir archivos MIDI", APP in sh("cmd package query-activities --brief -a android.intent.action.VIEW -t audio/midi"))
    sh("rm -f /sdcard/Download/*.mid")
    adb("push", cancion, "/sdcard/Download/prueba.mid")
    sh("am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///sdcard/Download/prueba.mid")
    revisar("abre el menú de archivos", ir(32, 29, "Importar un archivo"))
    ir(180, 90, "documentsui")
    elegir("prueba.mid")
    time.sleep(1)
    revisar("importa la canción", hay("24 compases, 0:55"))
    foto("11-cancion")
    tocar(-37, 38, 5)
    foto("12-cancion-sonando")
    tocar(32, 29, 3)
    foto("13-uso")
    tocar(-37, 38)

    # Sus instrumentos son grabaciones: si alguna no abriera en Android, el archivo saldría en silencio.
    sh("rm -f /sdcard/Download/*.wav")
    buscar("Exportar o compartir")
    hay("Audio sin pérdida")
    tarjeta(0)
    buscar("Guardar archivo")
    revisar("exporta la canción importada", guardar_en_sistema())
    f = sh("ls /sdcard/Download/*.wav").strip().splitlines()[0]
    adb("pull", f, "/tmp/importada.wav")
    d = array.array("h", pathlib.Path("/tmp/importada.wav").read_bytes()[44:44 + 58 * 48000 * 4])
    por_segundo = [math.sqrt(sum(v * v for v in d[i:i + 96000:7]) / (96000 / 7)) / 32768 for i in range(0, len(d) - 96000, 96000)]
    revisar("suenan sus instrumentos", len(por_segundo) > 50 and min(por_segundo[2:50]) > .01 and max(por_segundo) < .5, " ".join(f"{v:.3f}" for v in por_segundo[::6]))
    buscar("^\\s*Volver")

if CORTA:
    sh(f"am force-stop {APP}")
    sh(f"am start -W -n {APP}/cl.kadmiel.auroralab.MainActivity")
    time.sleep(6)
    pid = sh(f"pidof {APP}").strip()
    revisar("vuelve a abrir después de cerrarse", al_frente() and hay("Editar"))

print(sh(f"monkey -p {APP} --throttle 40 --pct-syskeys 0 --pct-appswitch 0 --pct-anyevent 0 -s 7 1500")[-400:])
time.sleep(2)
foto("14-toques-al-azar")
log = adb("logcat", "-d")
(salida / "logcat.txt").write_text(log)
# A veces se cae uiautomator, con que esta prueba lee la pantalla: ese proceso no es la app.
lector = {l.split()[2] for l in log.splitlines() if "at com.android.commands.uiautomator" in l}
malos = [l for l in log.splitlines() if re.search(r"FATAL EXCEPTION|Fatal signal|ANR in " + re.escape(APP), l) and l.split()[2] not in lector]
revisar("sin cierres", not malos and sh(f"pidof {APP}").strip() == pid, "\n".join(malos[:5]))
if malos:
    i = log.index(malos[0])
    print(log[i:i + 5000])
print("Memoria:", re.findall(r"TOTAL PSS:\s+\d+", sh(f"dumpsys meminfo {APP}")))
print("Cuadros:", re.findall(r"(?:Total frames rendered|Janky frames|50th percentile|90th percentile): .*", sh(f"dumpsys gfxinfo {APP}"))[:4])

# Con una cámara simulada en la pantalla, la barra la esquiva y se sigue llegando a todos los botones.
hueco = "com.android.internal.display.cutout.emulation.hole"
if not CORTA and hueco in sh("cmd overlay list"):
    sh(f"cmd overlay enable {hueco}")
    time.sleep(4)
    sh(f"am force-stop {APP}")
    sh(f"am start -W -n {APP}/cl.kadmiel.auroralab.MainActivity")
    time.sleep(7)
    foto("14-camara")
    print("Recorte:", re.findall(r"boundingRect[^\n]{0,160}", sh("dumpsys display"))[:2])
    for nombre in ("MIDI", "Rack", "Canción"):
        revisar(f"con cámara, llega a {nombre}", riel(nombre))
    foto("14-camara-2")
    sh(f"cmd overlay disable {hueco}")
    time.sleep(4)

# Una copia que se cree más antigua debe encontrar la última versión publicada e instalarla.
if len(sys.argv) > 5:
    def version():
        return "".join(re.findall(r"versionName=(\S+)", sh(f"dumpsys package {APP}"))[:1])

    sh(f"am force-stop {APP}")
    adb("uninstall", APP)
    print(adb("install", sys.argv[5]), version())
    if android == 30:
        # En los demás se da el permiso a mano, como lo haría una persona.
        sh(f"appops set {APP} REQUEST_INSTALL_PACKAGES allow")
    sh(f"am start -W -n {APP}/cl.kadmiel.auroralab.MainActivity")
    time.sleep(8)
    ir(32, 32, "Close")
    buscar(r"^\s*Español\s*$")
    revisar("avisa que hay una versión nueva", hay("Actualizar a "))
    foto("15-menu-con-aviso")
    buscar("^\\s*Actualizar a ")
    revisar("muestra la versión nueva", hay("Versión .* disponible"))
    foto("16-actualizar")
    buscar("Descargar e instalar")
    if android != 30:
        revisar("pide el permiso para instalar", hay("com.android.settings", 60))
        foto("17-permiso")
        buscar(r"(?i)allow from this source|permitir")
        time.sleep(2)
        if not al_frente() and hay("com.android.settings", 1):
            sh("input keyevent 4")
        time.sleep(4)
    if android >= 33:
        revisar("pide permiso para avisar", buscar(r"(?i)^\s*(allow|permitir)\s*$", 40))
    revisar("abre el instalador del sistema", hay("packageinstaller", 60))
    foto("18-instalador")
    buscar(r"(?i)^\s*(update|actualizar|install|instalar)\s*$")
    for _ in range(40):
        if not version().startswith("0.2.9"):
            break
        time.sleep(3)
    revisar("quedó actualizada", not version().startswith("0.2.9") and version() != "", version())
    time.sleep(3)
    sh(f"am start -W -n {APP}/cl.kadmiel.auroralab.MainActivity")
    time.sleep(6)
    foto("19-actualizada")
    revisar("conserva sus ajustes", al_frente() and hay("Editar"))
sys.exit(1 if fallas else 0)
