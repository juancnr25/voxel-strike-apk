"""Videos distintos con el mismo título: cada uno debe quedar en su propio archivo."""
import http.server, json, os, re, socketserver, threading, time as _t
os.makedirs("/tmp/w", exist_ok=True)
import subprocess as sp
def ff(*a): sp.run(["ffmpeg", "-v", "error", "-y", *a], check=True)
for n, color, seg in ((1, "red", 8), (2, "blue", 14)):
    ff("-f", "lavfi", "-i", f"color={color}:size=640x360:rate=25", "-f", "lavfi", "-i", f"sine=frequency={n*300}", "-t", str(seg), "-c:v", "libx264", "-pix_fmt", "yuv420p", "-c:a", "aac", f"/tmp/w/r{n}.mp4")
ff("-f", "lavfi", "-i", "testsrc2=size=1280x720:rate=30", "-f", "lavfi", "-i", "sine", "-t", "30", "-c:v", "libx264", "-preset", "ultrafast", "-b:v", "6M", "-pix_fmt", "yuv420p", "-c:a", "aac", "/tmp/w/r3.mp4")
for n, t, u in ((1, "Video by prueba", "r1.mp4"), (2, "Video by prueba", "r2.mp4"), (3, "Descarga lenta", "r3.mp4?lento")):
    open(f"/tmp/w/p{n}.html", "w").write('<html><head><title>%s</title><script type="application/ld+json">{"@context":"https://schema.org","@type":"VideoObject","name":"%s","contentUrl":"http://127.0.0.1:9000/%s","uploadDate":"2026-01-01"}</script></head></html>' % (t, t, u))
class H(http.server.BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"
    def log_message(self, *a): pass
    def do_GET(self):
        r = "/tmp/w/" + self.path.split("?")[0].lstrip("/")
        if not os.path.isfile(r): self.send_response(404); self.send_header("Content-Length", "0"); self.end_headers(); return
        t = os.path.getsize(r); m = re.match(r"bytes=(\d+)-(\d*)", self.headers.get("Range") or ""); a, b = (int(m[1]), int(m[2]) if m[2] else t - 1) if m else (0, t - 1)
        self.send_response(206 if m else 200); self.send_header("Content-Type", "text/html" if r.endswith("html") else "video/mp4"); self.send_header("Accept-Ranges", "bytes"); self.send_header("Content-Length", str(b - a + 1))
        if m: self.send_header("Content-Range", f"bytes {a}-{b}/{t}")
        self.end_headers()
        if self.command == "HEAD": return
        with open(r, "rb") as f:
            f.seek(a)
            while a <= b:
                d = f.read(min(65536, b - a + 1)); a += len(d)
                try: self.wfile.write(d)
                except OSError: return
                if "lento" in self.path: _t.sleep(len(d) / 1.2e6)
    do_HEAD = do_GET
class S(socketserver.ThreadingMixIn, http.server.HTTPServer): daemon_threads = True
threading.Thread(target=S(("127.0.0.1", 9000), H).serve_forever, daemon=True).start()
exec(open("pruebas/probar.py").read().split("casos = {}")[0])
di(adb("reverse", "tcp:9000", "tcp:9000"))
D = "/sdcard/Download/YT_DOWNLOADER"
def tareas(): time.sleep(1); return json.loads(adb("exec-out", f"run-as {PKG} cat files/tareas.json"))
def seg(f):
    adb("pull", f"{D}/{f}", "/tmp/x.bin"); return round(float(sp.run(["ffprobe", "-v", "error", "-show_entries", "format=duration", "-of", "csv=p=0", "/tmp/x.bin"], capture_output=True, text=True).stdout or 0))
def archivos(): return sorted(x for x in sh(f"ls -1 {D}").splitlines() if x and x != "tmp")
def ver(q): l = archivos(); di(q, [(f, seg(f)) for f in l], [(t["fase"], os.path.basename(t["archivo"]), t["duracion"], t["error"]) for t in tareas()], "tmp:", sh(f"ls {D}/tmp").split())
casos = {}; P = "http://127.0.0.1:9000/p%d.html"
ciclo("uno", P % 1, listo=60, fotos=()); ciclo("dos", P % 2, listo=60, fotos=()); ver("dos videos")
casos["dos archivos"] = archivos() == ["Video by prueba (2).mp4", "Video by prueba.mp4"] and seg("Video by prueba.mp4") == 8 and seg("Video by prueba (2).mp4") == 14
casos["cada tarea con el suyo"] = {os.path.basename(t["archivo"]): t["duracion"] for t in tareas()} == {"Video by prueba.mp4": 8, "Video by prueba (2).mp4": 14}
ciclo("repetido", P % 1, listo=40, fotos=()); ver("el mismo otra vez"); casos["no repite el mismo"] = len(archivos()) == 2 and len(tareas()) == 2
ciclo("audio1", P % 1, antes=audio, listo=60, fotos=()); ciclo("audio2", P % 2, antes=audio, listo=60, fotos=()); ver("audios"); casos["audios"] = seg("Video by prueba.mp3") == 8 and seg("Video by prueba (2).mp3") == 14
casos["pausa"] = ciclo("lento", P % 3, listo=90, fotos=(3,), pausa=True); ver("tras pausar y seguir"); casos["pausa"] = casos["pausa"] and seg("Descarga lenta.mp4") == 30
# Lo que dejaba la 4.1.4: la segunda tarea apuntando al archivo de la primera
time.sleep(1); sh(f"am force-stop {PKG}"); l = tareas(); uno = next(t for t in l if t["archivo"].endswith("/Video by prueba.mp4"))
for t in l:
    if t["archivo"].endswith("(2).mp4"): t["archivo"] = uno["archivo"]; t["duracion"] = 8
sp.run(["adb", "shell", f"run-as {PKG} sh -c 'cat > files/tareas.json'"], input=json.dumps(l).encode()); sh(f"rm '{D}/Video by prueba (2).mp4'")
sh(f"am start -W -n {PKG}/.MainActivity"); time.sleep(5); foto("reparado"); di(textos()); ver("reparado"); casos["avisa el que faltaba"] = bool(buscar("mismo título que otro"))
tocar("^Reintentar$"); casos["reintenta"] = esperar("^Listo$", 60) == "Listo"; foto("reintentado"); ver("reintentado")
casos["recuperado"] = seg("Video by prueba [360p].mp4") == 14 and seg("Video by prueba.mp4") == 8 and len({t["archivo"] for t in tareas()}) == len(tareas())
tocar("^Archivos$"); time.sleep(1.5); foto("archivos"); di(textos())
antes = sumas(); tocar("^Opciones de Video by prueba"); time.sleep(.8); tocar("^Bloquear con contraseña$"); time.sleep(1.5)
escribir("^Contraseña$", "7391"); escribir("^Repite la contraseña$", "7391"); sh("input keyevent 66"); time.sleep(4)
if buscar("^Usar contraseña$"): tocar("^Usar contraseña$"); time.sleep(1.5)
foto("privados"); di(textos()); casos["bloquea uno solo"] = len(archivos()) == 4
adb("push", "/tmp/w/r1.mp4", f"{D}/Video by prueba [360p].mp4")   # otro video ocupó su nombre mientras estaba bloqueado
tocar("^Opciones de Video by prueba"); time.sleep(.8); tocar("Quitar bloqueo"); time.sleep(3); d = sumas(); di(antes, d); casos["vuelve idéntico"] = len(antes) == 5 and set(antes.values()) <= set(d.values()) and len(d) == 6; ver("fin")
sh("input keyevent 4"); time.sleep(1); tocar("^Descargar$")
casos["tiktok"] = ciclo("tiktok", "https://www.tiktok.com/@scout2015/video/6718335390845095173", listo=90, fotos=())
casos["ted"] = ciclo("ted", "https://www.ted.com/talks/derek_sivers_how_to_start_a_movement", antes=menor, listo=120, fotos=()); ver("reales")
casos["sin restos"] = sh(f"ls {D}/tmp").split() == []
casos["registro sin títulos"] = "Video by" not in registro()
di("RESULTADO", casos, "TODO BIEN" if all(casos.values()) else "HAY FALLAS")
open("salida/registro.txt", "w").write(registro()); c = adb("logcat", "-d", "-b", "crash"); open("salida/caidas.txt", "w").write(c); di("caídas:", c.count("FATAL EXCEPTION"))
