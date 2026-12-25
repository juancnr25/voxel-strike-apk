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
            try: return [e.attrib for e in ET.fromstring(x).iter("node")]
            except ET.ParseError: pass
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

apk = "app/build/outputs/apk/debug/app-debug.apk"
di(adb("install", "-r", apk, t=300).strip())
sh(f"pm grant {PKG} android.permission.POST_NOTIFICATIONS")
sh("settings put system font_scale 1.18"); sh("wm size 1080x2400"); sh("wm density 440")
sh("cmd overlay enable com.android.internal.systemui.navbar.threebutton")
sh("settings put system user_rotation 0; settings put system accelerometer_rotation 0")
adb("logcat", "-c")
sh(f"am start -W -n {PKG}/.MainActivity"); time.sleep(2.5); foto("inicio")
f = time.time() + 120
while time.time() < f and "QuickJS" not in registro(): time.sleep(2)
di("Motor:", registro().strip().split("\n")[-1]); time.sleep(1); foto("inicio-listo")

def ciclo(nombre, url, antes=lambda: None, listo=240, fotos=(2, 6), pausa=False):
    di("==", nombre, url)
    compartir(url); time.sleep(1.6); foto(nombre + "-leyendo")
    r = esperar(r"^(Descargar .+|Reintentar)$", 120)
    di("  tras leer:", textos()); foto(nombre + "-leido")
    if not r or r == "Reintentar":
        if buscar("Ver detalle"): tocar("Ver detalle"); foto(nombre + "-detalle"); di("  detalle:", textos())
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

casos = {}
casos["archive"] = ciclo("archive", "https://archive.org/details/BigBuckBunny_124", pausa=True, listo=420)
sondear("  sonda")
casos["youtube"] = ciclo("youtube", "https://www.youtube.com/watch?v=aqz-KE-bpKQ", pausa=False)
casos["ytcorto"] = ciclo("ytcorto", "https://youtu.be/jNQXAC9IVRw")
casos["dailymotion"] = ciclo("dailymotion", "https://www.dailymotion.com/video/x5kesuj", listo=200)
def audio(): tocar("^Solo audio$"); time.sleep(.6)
casos["audio"] = ciclo("audio", "https://archive.org/details/BigBuckBunny_124", antes=audio, listo=420)
def corte():
    sh("input swipe 540 1700 540 900 300"); time.sleep(.6); tocar("solo un fragmento"); time.sleep(.6); sh("input swipe 540 1700 540 900 300"); time.sleep(.5)
    foto("corte-abierto")
    a = buscar("^Hasta, minutos"); 
    if a:
        x, y = centro(a); sh(f"input tap {x} {y}"); time.sleep(1); sh("input keyevent --longpress " + " ".join(["67"] * 12)); sh("input text 0:12"); time.sleep(.8); foto("corte-teclado"); sh("input keyevent 4"); time.sleep(.6)
casos["fragmento"] = ciclo("fragmento", "https://test-videos.co.uk/vids/bigbuckbunny/mp4/h264/360/Big_Buck_Bunny_360_10s_1MB.mp4")
casos["corte"] = ciclo("corte", "https://archive.org/details/ElephantsDream", antes=corte, listo=300)
di("== Error"); ciclo("error", "https://example.com/nada")
sondear("  sonda")
di(carpeta())
sh("cmd statusbar expand-notifications"); time.sleep(1.5); foto("notificaciones"); sh("cmd statusbar collapse"); time.sleep(1)
tocar("^Archivos$"); time.sleep(1.5); foto("archivos"); di("archivos:", textos())
if tocar("^Opciones de"): time.sleep(.8); foto("menu"); tocar("^Borrar$"); foto("menu-borrar"); tocar("^Conservar$"); sh("input keyevent 4"); time.sleep(.8)
l = nodos(); a = buscar(r"\d+p MP4", l)
if a:
    x, y = centro(a); sh(f"input tap {x} {y}"); time.sleep(3); foto("reproductor"); time.sleep(5); foto("reproductor-2")
    sh("input keyevent 3"); time.sleep(2); foto("pip"); sh(f"am start -n {PKG}/.MainActivity"); time.sleep(1.5)
tocar("^Ajustes$"); time.sleep(1); foto("ajustes"); sh("input swipe 540 1700 540 500 300"); time.sleep(.8); foto("ajustes-abajo")
if tocar("^Registro$"): time.sleep(1); foto("registro"); sh("input keyevent 4"); time.sleep(.6)
sh("input swipe 540 500 540 1900 300"); time.sleep(.5)
if tocar("^Calidad preferida$"): time.sleep(.8); foto("hoja-calidad"); sh("input keyevent 4")
di("RESULTADO", casos)
open("salida/registro.txt", "w").write(registro())
c = adb("logcat", "-d", "-b", "crash"); open("salida/caidas.txt", "w").write(c); di("caídas:", c.count("FATAL EXCEPTION"))
open("salida/logcat.txt", "w").write(adb("logcat", "-d", "-v", "time", "*:W")[-400000:])
