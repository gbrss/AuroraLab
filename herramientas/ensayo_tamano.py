import subprocess, sys, time, re, pathlib
f = pathlib.Path("fotos"); f.mkdir(exist_ok=True)
A = "cl.kadmiel.auroralab.prueba"
def sh(c): return subprocess.run(["adb", "shell", c], capture_output=True, stdin=subprocess.DEVNULL, timeout=180).stdout.decode(errors="replace")
def foto(n): (f / f"{n}.png").write_bytes(subprocess.run(["adb", "exec-out", "screencap", "-p"], capture_output=True, timeout=180).stdout)
def mirar(n):
    foto(n)
    d = sh("dumpsys activity activities"); i = d.find(A + "/")
    print("==", n, sh("wm size").split())
    for l in d.splitlines():
        if re.search(r"(?i)sizecompat|letterbox|supportsSizeChanges|compatdisplayinsets", l): print("   ", l.strip()[:300])
    print("   apoyos:", re.findall(r"mBounds=Rect\([^)]*\)", d)[:6], flush=True)
sh("settings put secure immersive_mode_confirmations confirmed"); sh("settings put global hide_error_dialogs 1")
for k, apk in enumerate(sys.argv[1:]):
    q = ("vieja", "nueva")[k]
    subprocess.run(["adb", "uninstall", A]); print(subprocess.run(["adb", "install", "-r", apk], capture_output=True).stdout)
    print(sh(f"am start -W -n {A}/cl.kadmiel.auroralab.MainActivity")); time.sleep(15); assert A in sh("dumpsys activity activities | grep -i resumedActivity"), "no está al frente"; mirar(q + "-1-inicio")
    p = sh(f"pidof {A}").strip(); assert p
    sh("wm size 720x1480"); time.sleep(6); mirar(q + "-2-corta")
    sh("wm size 800x1600"); time.sleep(6); mirar(q + "-3-ancha")
    sh("wm size reset"); time.sleep(6); mirar(q + "-4-vuelta")
    sh("input tap 56 56"); time.sleep(3); foto(q + "-5-menu")
    print("   sigue viva:", p == sh(f"pidof {A}").strip(), flush=True)
