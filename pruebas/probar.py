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

di("== registrar una huella en el emulador")
try:
    di(sh("locksettings set-pin 1234").strip())
    sh("am start -a android.settings.FINGERPRINT_ENROLL"); time.sleep(4)
    for paso in range(14):
        l = nodos(); tx = [a["text"] for a in l if a.get("text")]
        di("  ", tx[:5])
        if buscar("(?i)PIN", l) and not buscar("(?i)fingerprint", l) or buscar("(?i)(re-?enter|confirm).*PIN", l): sh("input text 1234; input keyevent 66"); time.sleep(3); continue
        if buscar("(?i)^(done|next)$", l): tocar("(?i)^(done|next)$", 3); break
        b = buscar("(?i)^(more|i agree|agree|start|got it)$", l)
        if b: tocar("(?i)^(more|i agree|agree|start|got it)$", 3); time.sleep(1.5); continue
        for _ in range(4): adb("emu", "finger", "touch", "1"); time.sleep(.5); adb("emu", "finger", "remove"); time.sleep(.5)
    foto("huella-registro")
except Exception as e: di("  huella:", e)
sh(f"am start -W -n {PKG}/.MainActivity"); time.sleep(2)

casos = {}
casos["directo"] = ciclo("directo", "https://test-videos.co.uk/vids/bigbuckbunny/mp4/h264/720/Big_Buck_Bunny_720_10s_5MB.mp4", listo=60, fotos=(1,))
casos["tiktok"] = ciclo("tiktok", "https://www.tiktok.com/@scout2015/video/6718335390845095173", listo=90, fotos=(1,))
casos["ted"] = ciclo("ted", "https://www.ted.com/talks/tim_urban_inside_the_mind_of_a_master_procrastinator", antes=menor, listo=300, fotos=(3,))
casos["tedaudio"] = ciclo("tedaudio", "https://www.ted.com/talks/julian_treasure_how_to_speak_so_that_people_want_to_listen", antes=audio, listo=300, fotos=(3,))
# El título que la 3.1 dejaba en los videos de Facebook, puesto en la lista de la app
import json
time.sleep(1); sh(f"am force-stop {PKG}")
l = json.loads(adb("exec-out", f"run-as {PKG} cat files/tareas.json"))
for t in l:
    if t["titulo"].startswith("Big_Buck"): t["titulo"] = "58K views · 2K reactions ｜ VEGA contra Blanka"; t["etiqueta"] = "718p"
subprocess.run(["adb", "shell", f"run-as {PKG} sh -c 'cat > files/tareas.json'"], input=json.dumps(l).encode())
sh(f"am start -W -n {PKG}/.MainActivity"); time.sleep(4)
antes = sumas(); di("antes:", antes); di("galería antes:", galeria())
tocar("^Archivos$"); time.sleep(1.5); foto("archivos"); di("archivos:", textos())
mantener("^Inside the mind"); foto("elegir"); tocar("^Todos$"); foto("elegir-todos"); di("elegidos:", textos()[:4])
tocar("^Bloquear$"); time.sleep(1.5); foto("crear-clave"); di("crear:", textos())
escribir("^Contraseña$", "clave123"); escribir("^Repite la contraseña$", "clave12"); foto("crear-distintas"); sh("input text 3"); time.sleep(.5); sh("input keyevent 4"); time.sleep(.8); foto("crear-lista")
tocar("^Crear contraseña$"); time.sleep(2.5); foto("crear-huella"); di("tras crear:", textos()[:8])
adb("emu", "finger", "touch", "1"); time.sleep(1); adb("emu", "finger", "remove")
esperar("^4 archivos", 60); time.sleep(2); foto("privados"); di("privados:", textos())
di("carpeta:", sh("ls -la /sdcard/Download/YT_DOWNLOADER")); di("galería después:", galeria())
di("interno:", sh(f"run-as {PKG} ls -la files/privados"))
di("títulos a la vista dentro de la app:", repr(sh(f"run-as {PKG} grep -rlE 'Inside the mind|VEGA|Scramble' files shared_prefs cache")))
di("miniaturas sueltas:", repr(sh(f"run-as {PKG} ls files/miniaturas")))
mantener("^How to speak"); foto("privados-elegir"); sh("input keyevent 4"); time.sleep(.8)
if tocar("^Inside the mind"):
    time.sleep(3); foto("privado-video"); time.sleep(4); sh("input tap 540 700"); time.sleep(.5); sh("input tap 800 2172"); time.sleep(4); foto("privado-salto"); time.sleep(1)
    sh("input keyevent 3"); time.sleep(2)
    sh(f"am start -n {PKG}/.MainActivity"); time.sleep(3); foto("volver"); di("al volver:", textos())
di("== huella"); adb("emu", "finger", "touch", "1"); time.sleep(1); adb("emu", "finger", "remove"); time.sleep(2); foto("abrir-huella"); di("con huella:", textos()[:6])
if buscar("^4 archivos"): casos["huella"] = True; sh("input keyevent 3"); time.sleep(1.5); sh(f"am start -n {PKG}/.MainActivity"); time.sleep(2.5)
if buscar("(?i)usar contraseña"): tocar("(?i)usar contraseña"); time.sleep(1)
foto("puerta"); di("puerta:", textos())
for k in range(5):
    escribir("^Contraseña$", "mala"); sh("input keyevent 66"); time.sleep(3); 
    if k in (0, 4): foto(f"mala-{k}")
    di("  intento", k + 1, [t for t in textos() if "ontraseña" in t or "intentos" in t])
time.sleep(32); escribir("^Contraseña$", "clave123"); sh("input keyevent 66"); time.sleep(3); foto("abierta"); di("con la correcta:", textos()[:5])
casos["clave"] = bool(buscar("^4 archivos"))
tocar("^Opciones de Privados$"); time.sleep(.8); foto("opciones"); tocar("^Cambiar contraseña$"); time.sleep(1); foto("cambiar")
escribir("^Contraseña$", "otra456"); escribir("^Repite la contraseña$", "otra456"); sh("input keyevent 66"); time.sleep(3); di("tras cambiar:", textos()[:5])
sh("input keyevent 4"); time.sleep(1); tocar("^Privados$"); time.sleep(2)
if buscar("(?i)usar contraseña"): tocar("(?i)usar contraseña"); time.sleep(1)
escribir("^Contraseña$", "clave123"); sh("input keyevent 66"); time.sleep(3); di("con la vieja:", [t for t in textos() if "ncorrecta" in t])
escribir("^Contraseña$", "otra456"); sh("input keyevent 66"); time.sleep(3); casos["cambio"] = bool(buscar("^4 archivos"))
di("== cerrar la app a mitad de sacar todo"); mantener("^How to speak"); tocar("^Todos$"); tocar("^Quitar bloqueo$"); time.sleep(.3); foto("sacando")
f = time.time() + 60
while time.time() < f and len(sumas()) < 4: time.sleep(1.5)
time.sleep(2); foto("privados-vacio"); di("privados al final:", textos())
despues = sumas(); casos["identicos"] = despues == antes and len(antes) == 4
di("idénticos:", casos["identicos"], [k for k in antes if antes.get(k) != despues.get(k)])
di("galería al final:", galeria()); di("interno al final:", sh(f"run-as {PKG} ls files/privados"))
sh("input keyevent 4"); time.sleep(1.5); foto("archivos-final"); di("archivos:", textos())
di("== cerrar la app a mitad de un bloqueo")
mantener("^Inside the mind"); tocar("^Bloquear$"); time.sleep(2)
if buscar("(?i)usar contraseña"): tocar("(?i)usar contraseña"); time.sleep(1)
escribir("^Contraseña$", "otra456"); sh("input keyevent 66")
f = time.time() + 15
while time.time() < f and ".tmp" not in sh(f"run-as {PKG} ls files/privados"): pass
sh(f"am force-stop {PKG}"); di("  al cortar:", sh(f"run-as {PKG} ls -la files/privados").split("\n"), [k for k in sumas()])
ahora = sumas(); casos["corte seguro"] = all(ahora.get(k) == v for k, v in antes.items()); di("  originales intactos:", casos["corte seguro"])
sh(f"am start -W -n {PKG}/.MainActivity"); time.sleep(3); tocar("^Archivos$"); tocar("^Privados$"); time.sleep(2)
if buscar("(?i)usar contraseña"): tocar("(?i)usar contraseña"); time.sleep(1)
escribir("^Contraseña$", "otra456"); sh("input keyevent 66"); time.sleep(3); di("  al abrir:", textos()[:3], sh(f"run-as {PKG} ls files/privados").split())
sh("input keyevent 4"); time.sleep(1)
sh("settings put global ytd_capturas 0"); tocar("^Privados$"); time.sleep(2.5); foto("protegida")
di("RESULTADO", casos)
open("salida/registro.txt", "w").write(registro())
c = adb("logcat", "-d", "-b", "crash"); open("salida/caidas.txt", "w").write(c); di("caídas:", c.count("FATAL EXCEPTION"))
open("salida/logcat.txt", "w").write(adb("logcat", "-d", "-v", "time", "*:W")[-400000:])
