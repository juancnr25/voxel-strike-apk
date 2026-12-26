"""La página de iPhone en el Safari del simulador de iOS, con el motor real corriendo en la Mac."""
import http.server,json,os,re,subprocess,sys,threading,time
A=os.path.dirname(os.path.abspath(__file__)); S=os.path.abspath("salida"); os.makedirs(S,exist_ok=True)
m=open(A+"/ytdl.py").read(); n=m.replace('("Content-Security-Policy",','("X-Prueba",',1); assert n!=m; open(A+"/ytdl.py","w").write(n)
h=open(A+"/pagina.html").read().replace("</body>","""<script>setInterval(async()=>{try{const o=await(await fetch('http://127.0.0.1:9001/orden')).text();if(!o)return;let r;try{r=await(0,eval)(o)}catch(e){r='ERROR '+e}await fetch('http://127.0.0.1:9001/resp',{method:'POST',body:JSON.stringify(r===undefined?null:r)})}catch(e){}},200);window.onerror=(m,u,l,c)=>fetch('http://127.0.0.1:9001/error',{method:'POST',body:m+' '+l+':'+c});window.onunhandledrejection=e=>fetch('http://127.0.0.1:9001/error',{method:'POST',body:'promesa '+e.reason});</script></body>"""); open(A+"/pagina_sim.html","w").write(h)
exec(open(A+"/motor_prueba.py").read().split('if __name__')[0]); E["YTDL_PAGINA"]=A+"/pagina_sim.html"
orden=[""]; resp=[]; errores=[]
class K(http.server.BaseHTTPRequestHandler):
    def log_message(self,*a): pass
    def fin(self,b=b""): self.send_response(200); self.send_header("Access-Control-Allow-Origin","*"); self.send_header("Content-Length",str(len(b))); self.end_headers(); self.wfile.write(b)
    def do_GET(self): b=orden[0]; orden[0]=""; self.fin(b.encode())
    def do_POST(self): b=self.rfile.read(int(self.headers["Content-Length"])).decode(); (errores if self.path=="/error" else resp).append(b); self.fin()
threading.Thread(target=http.server.ThreadingHTTPServer(("127.0.0.1",9001),K).serve_forever,daemon=True).start()
def js(c,s=25):
    resp.clear(); orden[0]=c; t=time.time()
    while not resp:
        if time.time()-t>s: print("SIN RESPUESTA:",c[:80],flush=True); return None
        time.sleep(.05)
    return json.loads(resp[0])
def sim(*a,**k): return subprocess.run(["xcrun","simctl",*a],capture_output=True,text=True,timeout=k.get("t",240)).stdout
n=[0]
T0=time.time()
def foto(q): time.sleep(.9); n[0]+=1; sim("io",D,"screenshot",f"{S}/{n[0]:02d}-{q}.png"); print(f"[{time.time()-T0:.0f} s] {q}",flush=True)
def elegir(pat):
    for r,l in json.loads(sim("list","devices","available","-j"))["devices"].items():
        for d in l:
            if re.search(pat,d["name"]) and "iOS" in r: x=(r.split(".")[-1],d["name"],d["udid"])
    return x
def pag(c,s=20):
    t=time.time()
    while time.time()-t<s:
        if js(f"!!({c})"): return True
        time.sleep(.2)
    print("LA PÁGINA NO LLEGÓ A:",c,flush=True)
def toca(sel): pag(f"document.querySelector({json.dumps(sel)})"); return js(f"(()=>{{const e=document.querySelector({json.dumps(sel)});if(!e)return 'no está';e.click();return 'ok'}})()")
p,U=arrancar(); globals()["U"]=U; esperar(lambda e:e["motor"]["fase"]=="listo",60); f=C+"/Documents/YT_DOWNLOADER/"
os_,nom,D=elegir(sys.argv[1] if len(sys.argv)>1 else r"^iPhone 1\d Pro$"); print(os_,nom,flush=True); sim("boot",D); sim("bootstatus",D,"-b",t=600); time.sleep(8)
def abre():
    for _ in range(6):
        sim("openurl",D,U)
        if js("1+1",20)==2: return True
    return False
print("abre:",abre(),flush=True); sim("launch",D,"com.apple.Preferences"); time.sleep(4); sim("launch",D,"com.apple.mobilesafari"); time.sleep(3); js("document.addEventListener('visibilitychange',()=>fetch('http://127.0.0.1:9001/error',{method:'POST',body:'visible '+!document.hidden,keepalive:true}))"); foto("vacia")
print("iPhone reproduce:",js("(()=>{const v=document.createElement('video');return {ancho:innerWidth,alto:innerHeight,av1:AV1,hevc:v.canPlayType('video/mp4; codecs=\"hvc1.1.6.L93.B0\"'),vp9:v.canPlayType('video/mp4; codecs=\"vp09.00.10.08\"'),idioma:idioma('pt-BR'),agente:navigator.userAgent}})()"))
js("mandar('leer',{texto:'https://www.ted.com/talks/tim_urban_inside_the_mind_of_a_master_procrastinator'})"); foto("leyendo"); esperar(lambda e:e["lectura"]["tipo"] in("video","fallo"),90); foto("video")
i=est()["lectura"].get("info") or {}; c=[x["n"] for x in i.get("calidades",[]) if x["n"]<=480]; print("calidades",[x["etiqueta"] for x in i.get("calidades",[])])
toca(f"[data-a=e_n][data-v='{c[0]}']") if c else 0; toca("[data-a=descargar]"); esperar(lambda e:e["tareas"] and (e["tareas"][0]["progreso"]>.15 or e["tareas"][0]["fase"]=="lista"),90); foto("bajando"); esperar(lambda e:e["tareas"][0]["fase"]=="lista",240); foto("listo")
js("mandar('leer',{texto:'http://127.0.0.1:9000/v1.html'})"); esperar(lambda e:e["lectura"]["tipo"]=="video",60); toca("[data-a=e_corte]"); foto("fragmento"); toca("[data-a=e_corte]"); toca("[data-a=descargar]"); esperar(lambda e:all(t["fase"]=="lista" for t in e["tareas"]),90)
js("mandar('leer',{texto:'http://127.0.0.1:9000/v2.html'})"); esperar(lambda e:e["lectura"]["tipo"]=="video",60); toca("[data-a=e_tipo][data-v=audio]"); esperar(lambda e:e["lectura"]["e"]["tipo"]=="audio",10); toca("[data-a=descargar]"); esperar(lambda e:all(t["fase"]=="lista" for t in e["tareas"]),90)
toca("nav [data-v='1']"); foto("archivos"); toca("[data-a=menu]"); foto("menu"); js("cerrarHoja()")
VER="(async()=>{const v=document.createElement('%s');v.muted=true;v.playsInline=true;v.src='%s';v.style.cssText='position:fixed;left:0;top:200px;width:100%%;z-index:20';document.body.append(v);const e=await new Promise(r=>{v.oncanplay=()=>r('ok');v.onerror=()=>r('error '+v.error.code+' '+v.error.message);setTimeout(()=>r('espera '+v.readyState),12000)});let q='';try{await v.play()}catch(x){q=String(x)}v.currentTime=v.duration*.6;await new Promise(r=>setTimeout(r,2500));const s=[e,q,v.currentTime,v.duration,v.videoWidth,v.readyState];v.remove();return s})()"
for t in est()["tareas"]: print("reproduce en Archivos:",t["contenedor"],t["etiqueta"],js(VER%("video" if t["tipo"]=="video" else "audio","m/"+t["id"]),40),flush=True)
js("(()=>{elegidos=new Set(S.tareas.map(t=>t.id));pintar()})()"); foto("elegidos"); toca("[data-a=bloquear]"); foto("crear")
js("(()=>{for(const i of['k1','k2']){$(i).value='selva88';$(i).dispatchEvent(new Event('input',{bubbles:true}))}})()"); toca("#ok"); esperar(lambda e:len(e["bov"]["items"])==3 and not e["bov"]["trabajo"],90); foto("privados")
ok("carpeta vacía",not [x for x in os.listdir(f) if os.path.isfile(f+x)])
for t in est()["bov"]["items"]: print("reproduce cifrado:",t["contenedor"],t["etiqueta"],js(VER%("video" if t["tipo"]=="video" else "audio","pm/"+t["id"]),40),flush=True)
js("reproducir(S.bov.items[0],true)"); foto("reproductor"); js("cerrarCine()")
toca("[data-a=op_privados]"); foto("opciones"); toca("[data-a=cerrar_ya]"); time.sleep(.6); toca("[data-a=privados]"); foto("puerta")
# ir al inicio y volver: Privados se cierra solo
js("(()=>{$('k').value='selva88';$('k').dispatchEvent(new Event('input',{bubbles:true}))})()"); toca("#ok"); esperar(lambda e:e["bov"]["abierta"],20); print("privados en la página:",js("privados")); sim("launch",D,"com.apple.Preferences"); t0=time.time()
while est()["bov"]["abierta"] and time.time()-t0<15: time.sleep(.2)
ok(f"al salir a otra app se cierra Privados ({time.time()-t0:.1f} s)",not est()["bov"]["abierta"]); sim("launch",D,"com.apple.mobilesafari"); time.sleep(3); foto("vuelta")
js("(()=>{if(!S.bov.abierta){$('k').value='selva88';$('k').dispatchEvent(new Event('input',{bubbles:true}))}})()"); toca("#ok"); esperar(lambda e:e["bov"]["abierta"],20); js("mandar('sacar',{ids:S.bov.items.map(t=>t.id)})"); esperar(lambda e:len(e["tareas"])==3,60); ok("vuelven a Archivos",len([x for x in os.listdir(f) if os.path.isfile(f+x)])==3)
toca("nav [data-v='2']"); foto("ajustes")
# suspensión: iOS congela a-Shell y al volver el servidor se rehace
p.send_signal(signal.SIGSTOP); time.sleep(5); foto("reconectando"); p.send_signal(signal.SIGCONT); time.sleep(3); print("tras la suspensión:",js("[fallas,document.querySelector('#corte').className]"))
print("eventos y errores de la página:",errores)
# iPad
sim("shutdown",D); os_,nom,D=elegir(r"^iPad mini"); print(os_,nom,flush=True); sim("boot",D); sim("bootstatus",D,"-b",t=400); time.sleep(6); print("abre:",abre()); toca("nav [data-v='0']"); foto("ipad"); toca("nav [data-v='1']"); foto("ipad-archivos"); p.kill()
