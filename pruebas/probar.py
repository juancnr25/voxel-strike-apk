"""Maneja la app en el emulador como lo haría una persona y guarda capturas."""
import os, re, subprocess, sys, time, xml.etree.ElementTree as ET
PKG = "pe.juancnr.ytdownloader"
os.makedirs("salida", exist_ok=True)
informe = open("salida/informe.txt", "w")
def di(*a):
    t = time.strftime("%H:%M:%S ") + " ".join(map(str, a)); print(t, flush=True); informe.write(t + "\n"); informe.flush()
def adb(*a, t=60, bin=False):
    try: r = subprocess.run(["adb", *a], capture_output=True, timeout=t)
    except subprocess.TimeoutExpired: return b"" if bin else ""
    return r.stdout if bin else (r.stdout + r.stderr).decode(errors="replace")
def sh(c, t=60): return adb("shell", c, t=t)
n = 0
def foto(nombre):
    global n; n += 1
    d = adb("exec-out", "screencap -p", bin=True)
    open(f"salida/{n:02d}-{nombre}.png", "wb").write(d)
def nodos():
    for _ in range(4):
        sh("rm -f /sdcard/v.xml; uiautomator dump /sdcard/v.xml", t=25)
        x = adb("exec-out", "cat /sdcard/v.xml")
        if x.startswith("<?xml"):
            try: l = [e.attrib for e in ET.fromstring(x).iter("node")]
            except ET.ParseError: continue
            # El lanzador del emulador a veces se cuelga; no tiene que ver con la app
            w = [a for a in l if a.get("text") == "Wait"]
            if w and any("isn't responding" in a.get("text", "") for a in l):
                q = list(map(int, re.findall(r"\d+", w[0]["bounds"]))); sh(f"input tap {(q[0]+q[2])//2} {(q[1]+q[3])//2}"); time.sleep(2); continue
            return l
        time.sleep(.6)
    return []
def buscar(pat, l=None):
    for a in (l if l is not None else nodos()):
        for k in ("text", "content-desc"):
            if re.search(pat, a.get(k, "")): return a
def centro(a):
    x1, y1, x2, y2 = map(int, re.findall(r"\d+", a["bounds"])); return (x1 + x2) // 2, (y1 + y2) // 2
def tocar(pat, espera=12):
    f = time.time() + espera
    while time.time() < f:
        a = buscar(pat)
        if a: x, y = centro(a); sh(f"input tap {x} {y}"); time.sleep(.9); return True
        time.sleep(.5)
    di("  NO ENCONTRADO:", pat); foto("no-encontrado"); return False
def esperar(pat, s):
    f = time.time() + s
    while time.time() < f:
        a = buscar(pat)
        if a: return a.get("text") or a.get("content-desc")
        time.sleep(1)
def textos(): return [a["text"] for a in nodos() if a.get("text")]
def compartir(u): sh(f"am start -a android.intent.action.SEND -t text/plain --es android.intent.extra.TEXT '{u}' -n {PKG}/.CompartirActivity")
def registro(): return adb("logcat", "-d", "-s", "YTD:I", "-v", "time")
def carpeta(): return sh("ls -la /sdcard/Download/YT_DOWNLOADER /sdcard/Download/YT_DOWNLOADER/tmp")
def sondear(tag):
    subprocess.run("rm -rf bajados; mkdir -p bajados", shell=True)
    adb("pull", "/sdcard/Download/YT_DOWNLOADER", "bajados", t=180)
    for r, _, fs in os.walk("bajados"):
        for f in fs:
            p = os.path.join(r, f)
            o = subprocess.run(["ffprobe", "-v", "error", "-show_entries", "stream=codec_type,codec_name,width,height:format=duration,size:format_tags=title,artist", "-of", "compact", p], capture_output=True, text=True)
            di(tag, f, os.path.getsize(p), "|", (o.stdout + o.stderr).replace("\n", " ; "))

sh("settings put secure immersive_mode_confirmations confirmed; settings put global hide_error_dialogs 1; settings put secure anr_show_background 0")
sh("settings put system font_scale 1.18; wm size 1080x2400; wm density 440"); time.sleep(25)
apk = "app/build/outputs/apk/debug/app-debug.apk"
di(adb("install", "-r", apk, t=300).strip())
sh(f"pm grant {PKG} android.permission.POST_NOTIFICATIONS")
sh("settings put system user_rotation 0; settings put system accelerometer_rotation 0")
adb("logcat", "-c")
sh(f"am start -W -n {PKG}/.MainActivity"); time.sleep(2.5); foto("inicio")
f = time.time() + 120
while time.time() < f and "QuickJS" not in registro(): time.sleep(2)
di("Registro inicial:", registro()[-900:]); di("Motor:", registro().strip().split("\n")[-1]); time.sleep(1); foto("inicio-listo")

def ciclo(nombre, url, antes=lambda: None, listo=240, fotos=(2, 6), pausa=False):
    di("==", nombre, url)
    compartir(url); time.sleep(1.6); foto(nombre + "-leyendo")
    r = esperar(r"^(Descargar .+|Reintentar)$", 120)
    di("  tras leer:", textos()); foto(nombre + "-leido")
    if not r or r == "Reintentar":
        if buscar("^Ver detalle$"): tocar("^Ver detalle$"); foto(nombre + "-detalle"); di("  detalle:", textos())
        tocar("Usar otro link"); return False
    antes(); foto(nombre + "-elegido")
    tocar(r"^Descargar .*(MB|GB|KB|\d+p|MP3|MP4|M4A|OPUS|videos?|audios?)")
    for s in fotos: time.sleep(s); foto(f"{nombre}-baja"); 
    di("  en curso:", textos())
    if pausa:
        if tocar("^Pausar$", 5):
            time.sleep(2.5); foto(nombre + "-pausa"); di("  pausa:", textos()); di(carpeta())
            tocar("^Reanudar$", 5); time.sleep(3); foto(nombre + "-reanuda"); di("  reanuda:", textos())
    r = esperar(r"^(Listo|Reintentar)$", listo)
    di("  final:", r, textos()); foto(nombre + "-final"); return r == "Listo"

def mantener(pat):
    a = buscar(pat)
    if not a: di("  NO ENCONTRADO:", pat); return False
    x, y = centro(a); sh(f"input swipe {x} {y} {x} {y} 900"); time.sleep(1); return True
def escribir(pat, t):
    if tocar(pat): sh(f"input text '{t}'"); time.sleep(.6)
def sumas(): return dict(reversed(l.split(None, 1)) for l in sh("cd /sdcard/Download/YT_DOWNLOADER && sha256sum *.mp* 2>/dev/null").strip().splitlines() if len(l.split(None, 1)) == 2)
def galeria(): return sh("content query --uri content://media/external/file --projection _display_name:_size --where \"_data like '%YT_DOWNLOADER%'\"").strip()
def menor(): tocar("^360p$")
def audio(): tocar("^Solo audio$"); time.sleep(.6)
sh("settings put global ytd_capturas 1")

casos = {}
casos["directo"] = ciclo("directo", "https://test-videos.co.uk/vids/bigbuckbunny/mp4/h264/720/Big_Buck_Bunny_720_10s_5MB.mp4", listo=60, fotos=(1,))
casos["tiktok"] = ciclo("tiktok", "https://www.tiktok.com/@scout2015/video/6718335390845095173", listo=90, fotos=(1,))
# El título que la 3.1 dejaba en los videos de Facebook, puesto en la lista de la app
import json
time.sleep(1); sh(f"am force-stop {PKG}")
l = json.loads(adb("exec-out", f"run-as {PKG} cat files/tareas.json"))
for t in l:
    if t["titulo"].startswith("Big_Buck"): t["titulo"] = "58K views · 2K reactions ｜ VEGA contra Blanka"; t["etiqueta"] = "718p"
subprocess.run(["adb", "shell", f"run-as {PKG} sh -c 'cat > files/tareas.json'"], input=json.dumps(l).encode())
sh(f"am start -W -n {PKG}/.MainActivity"); time.sleep(4)
antes = sumas()
tocar("^Archivos$"); time.sleep(1); tocar("^Opciones de Scramble"); time.sleep(.8); foto("menu"); tocar("^Bloquear con contraseña$"); time.sleep(1.5); foto("crear")
escribir("^Contraseña$", "7391"); escribir("^Repite la contraseña$", "7391"); sh("input keyevent 66"); time.sleep(4); foto("privados"); di(textos())
casos["uno"] = bool(buscar("^1 archivo,"))
sh(f"am force-stop {PKG}"); sh(f"run-as {PKG} sh -c 'echo resto > files/privados/abc.tmp; echo resto > files/privados/def.bin'")
sh(f"am start -W -n {PKG}/.MainActivity"); time.sleep(3); foto("reabierta")
# Las teclas de adb sacan al emulador del modo táctil y Android enfoca el primer campo
if not buscar("^Archivos$"): sh("input keyevent 4"); time.sleep(1)
di(textos()[:2])
tocar("^Archivos$"); tocar("^Privados$"); time.sleep(1.5); escribir("^Contraseña$", "7391"); sh("input keyevent 66"); time.sleep(3)
l = sh(f"run-as {PKG} ls files/privados").split(); di("interno:", l); casos["limpieza"] = "abc.tmp" not in l and "def.bin" not in l and len(l) == 3 and bool(buscar("^1 archivo,"))
sh("settings put global ytd_capturas 0"); tocar("^Volver a Archivos$"); time.sleep(1); tocar("^Privados$"); time.sleep(2); escribir("^Contraseña$", "7391"); sh("input keyevent 66"); time.sleep(3)
di("con protección:", textos()[:3]); foto("protegida"); di("ventana segura:", sh("dumpsys window windows | grep -A25 'MainActivity' | grep -m1 -oE 'fl=.*'"))
if tocar("^Scramble"): time.sleep(3); foto("protegida-video"); sh("input keyevent 4"); time.sleep(1.5)
sh("input keyevent 3"); time.sleep(2); sh(f"am start -n {PKG}/.MainActivity"); time.sleep(2.5); foto("al-volver"); casos["se cierra"] = bool(buscar("^Contraseña$"))
sh("settings put global ytd_capturas 1"); sh("input keyevent 4"); time.sleep(.8); tocar("^Privados$"); time.sleep(1.5)
tocar("^Olvidé mi contraseña$"); time.sleep(.8); foto("olvide"); tocar("^Borrar Privados$"); time.sleep(.6); foto("olvide-borrar"); tocar("^Borrar todo$"); time.sleep(1.5); foto("reinicio"); l = sh(f"run-as {PKG} ls files/privados").split(); di(textos()[:3], l); casos["empezar de nuevo"] = bool(buscar("^Crea tu contraseña$")) and not l
sh("input keyevent 4"); time.sleep(1); tocar("^Opciones de Big_Buck"); time.sleep(.8); tocar("^Bloquear con contraseña$"); time.sleep(1.5)
escribir("^Contraseña$", "nueva88"); escribir("^Repite la contraseña$", "nueva88"); sh("input keyevent 66"); time.sleep(4); foto("otra-vez"); casos["otra vez"] = bool(buscar("^1 archivo,"))
di("RESULTADO", casos)
open("salida/registro.txt", "w").write(registro())
c = adb("logcat", "-d", "-b", "crash"); open("salida/caidas.txt", "w").write(c); di("caídas:", c.count("FATAL EXCEPTION"))
open("salida/logcat.txt", "w").write(adb("logcat", "-d", "-v", "time", "*:W")[-400000:])
