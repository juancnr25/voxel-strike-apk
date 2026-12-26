"""Prueba del motor de iPhone por HTTP, en Linux, con videos locales."""
import json,os,re,shutil,signal,subprocess,sys,time,urllib.request,hashlib
C="/tmp/casa"; subprocess.run(["rm","-rf",C]); os.makedirs(C+"/Documents")
E=dict(os.environ,YTDL_CASA=C,YTDL_NAVEGADOR="0",YTDL_PUERTO="8390",no_proxy="127.0.0.1",NO_PROXY="127.0.0.1")
for k in list(E):
    if k.lower() in("http_proxy","all_proxy"): E.pop(k)
P=os.path.join(os.path.dirname(os.path.abspath(__file__)),"ytdl.py")
import atexit
VIVO=[]
atexit.register(lambda:[x.kill() for x in VIVO if x.poll() is None])
def arrancar(*a):
    p=subprocess.Popen([sys.executable,P,*a],env=E,stdout=open("/tmp/motor.log","a"),stderr=subprocess.STDOUT,cwd="/tmp"); VIVO.append(p)
    for _ in range(100):
        time.sleep(.1)
        try: L=open(C+"/Library/YT_DOWNLOADER/llave").read(); U=f"http://127.0.0.1:8390/{L}/"; O.open(U+"ping",timeout=1).read(); return p,U
        except Exception: pass
    raise SystemExit("no arrancó")
O=urllib.request.build_opener(urllib.request.ProxyHandler({}))
def get(u,h={}): return O.open(urllib.request.Request(u,headers=h),timeout=10)
def est(): return json.loads(get(U+"estado").read())
def post(a,**d): return json.loads(O.open(urllib.request.Request(U+"a/"+a,json.dumps(d).encode(),{"Content-Type":"application/json"}),timeout=30).read())
def esperar(f,s=60,q=""):
    t=time.time()
    while time.time()-t<s:
        e=est(); r=f(e)
        if r: return e
        time.sleep(.15)
    print("AGOTADO",q,json.dumps(est())[:1500]); print(open("/tmp/motor.log").read()[-2500:]); raise SystemExit(1)
ok=lambda n,c: print(("  ok   " if c else "  MAL  ")+n, flush=True) or c
open("/tmp/motor.log","w").close()
if __name__=="__main__":
    p,U=arrancar(); e=esperar(lambda e:e["motor"]["fase"]=="listo",40,"motor"); print(e["motor"])
    # DASH: calidades, unión de video y audio
    post("leer",texto="mira http://127.0.0.1:9000/d/pelicula.mpd ya"); e=esperar(lambda e:e["lectura"]["tipo"] in("video","fallo")); i=e["lectura"].get("info"); print([ (c["etiqueta"],c["bytes"],c["codec"]) for c in i["calidades"]], i["duracion"], e["lectura"]["e"])
    post("elegir",e={"n":480}); post("descargar"); e=esperar(lambda e:e["tareas"] and e["tareas"][0]["fase"] in("lista","error")); t=e["tareas"][0]; print(t["fase"],t["etiqueta"],t["contenedor"],t["bytes"],t["error"],t["detalle"]); print(os.listdir(C+"/Documents/YT_DOWNLOADER"))
    # pausa, lectura durante la descarga, reanudar
    post("leer",texto="http://127.0.0.1:9000/a.mp4?ritmo=4"); esperar(lambda e:e["lectura"]["tipo"]=="video"); post("descargar")
    e=esperar(lambda e:any(t["fase"]=="bajando" and t["progreso"]>.1 for t in e["tareas"])); t=next(t for t in e["tareas"] if t["fase"]=="bajando"); print({k:t[k] for k in("progreso","bajados","bytes","velocidad","faltan")})
    t0=time.time(); post("leer",texto="http://127.0.0.1:9000/b.mp4"); e=esperar(lambda e:e["lectura"]["tipo"]=="video",15,"leer durante"); ok(f"lee otro link mientras baja ({time.time()-t0:.1f} s)",any(t["fase"]=="bajando" for t in e["tareas"]))
    post("elegir",e={"tipo":"audio","audio":"mp3","corte":True,"desde":5,"hasta":12}); post("descargar")
    post("pausar",ids=[t["id"]]); e=esperar(lambda e:next(x for x in e["tareas"] if x["id"]==t["id"])["fase"]=="pausa",20,"pausa"); a=next(x for x in e["tareas"] if x["id"]==t["id"]); print("pausa en",a["progreso"], [ (f,os.path.getsize(os.path.join(r,f))) for r,_,fs in os.walk(C+"/Library/YT_DOWNLOADER/tmp") for f in fs])
    e=esperar(lambda e:sum(x["fase"]=="lista" for x in e["tareas"])==2,60,"mp3"); print([ (x["titulo"],x["fase"],x["contenedor"],x["duracion"],x["bytes"]) for x in e["tareas"]])
    # cierre brusco con la descarga en marcha
    post("reanudar",ids=[t["id"]]); esperar(lambda e:next(x for x in e["tareas"] if x["id"]==t["id"])["fase"]=="bajando"); time.sleep(1.2); p.send_signal(signal.SIGKILL); p.wait()
    p,U=arrancar(); e=esperar(lambda e:e["motor"]["fase"]=="listo",40); a=next(x for x in e["tareas"] if x["id"]==t["id"]); ok(f"tras el corte queda en pausa en {a['progreso']}",a["fase"]=="pausa" and a["progreso"]>0)
    post("reanudar",ids=[t["id"]]); e=esperar(lambda e:next(x for x in e["tareas"] if x["id"]==t["id"])["fase"]=="lista",60,"fin")
    f=C+"/Documents/YT_DOWNLOADER/"; ok("archivo reanudado idéntico en duración", "40.0" in subprocess.run(["ffprobe","-v","error","-show_entries","format=duration","-of","csv=p=0",next(f+x for x in os.listdir(f) if x.startswith("a"))],capture_output=True,text=True).stdout)
    for x in sorted(os.listdir(f)): print("  ",x, subprocess.run(["ffprobe","-v","error","-show_entries","stream=codec_name,height:format=duration:format_tags=title","-of","compact=nk=1:p=0",f+x],capture_output=True,text=True).stdout.replace("\n"," ; "))
    # el mismo título dos veces no pisa el archivo
    post("leer",texto="http://127.0.0.1:9000/a.mp4"); esperar(lambda e:e["lectura"]["tipo"]=="video"); post("descargar"); e=esperar(lambda e:sum(x["fase"]=="lista" for x in e["tareas"])==4,60,"repetido"); ok("no pisa un nombre repetido",len([x for x in os.listdir(f) if x.startswith("a")])==2); print(sorted(os.listdir(f)))
    # errores
    for u in("http://127.0.0.1:9000/nada.mp4","http://127.0.0.1:9000/lista","http://127.0.0.1:1/x"):
        post("leer",texto=u); e=esperar(lambda e:e["lectura"]["tipo"]=="fallo",60); print("  ",u,"→",e["lectura"]["claro"],"|",e["lectura"]["detalle"][:90],"| fotos",e["lectura"]["fotos"])
    post("cerrar_lectura"); n=est()["aviso"]["n"]; post("leer",texto="hola"); print("  aviso:",est()["aviso"])
    # rangos
    e=esperar(lambda e:all(x["mini"] for x in e["tareas"] if x["tipo"]=="video"),40,"miniaturas"); ok("miniaturas sacadas del video",True)
    v=next(x for x in e["tareas"] if x["tipo"]=="video" and x["bytes"]>1e7); r=next(f+n for n in os.listdir(f) if os.path.getsize(f+n)==v["bytes"]); d=open(r,"rb").read()
    q=get(U+"m/"+v["id"],{"Range":"bytes=1000001-1400000"}); ok("rango",q.status==206 and q.read()==d[1000001:1400001] and q.headers["Content-Range"]==f"bytes 1000001-1400000/{len(d)}"); q=get(U+"m/"+v["id"],{"Range":"bytes=-500"}); ok("rango final",q.read()==d[-500:])
    # seguridad
    def cod(u,h={},dd=None):
        try: return O.open(urllib.request.Request(u,dd,h),timeout=5).status
        except urllib.error.HTTPError as x: return x.code
    ok("llave errada",cod("http://127.0.0.1:8390/xx/estado")==404); ok("otro Host",cod(U+"estado",{"Host":"malo.com"})==404); ok("otro origen",cod(U+"a/salir",{"Origin":"https://malo.com"},b"{}")==404)
    # Privados
    antes={x:hashlib.sha256(open(f+x,"rb").read()).hexdigest() for x in os.listdir(f) if os.path.isfile(f+x)}; ids=[x["id"] for x in est()["tareas"]]
    ok("crear",post("crear_clave",clave="clave123")["r"]["ok"]); t0=time.time(); post("bloquear",ids=ids); e=esperar(lambda e:len(e["bov"]["items"])==4 and not e["bov"]["trabajo"],60,"bloquear"); print(f"   {sum(x['bytes'] for x in e['bov']['items'])/1e6:.0f} MB en {time.time()-t0:.1f} s", e["aviso"])
    ok("carpeta vacía",not [x for x in os.listdir(f) if os.path.isfile(f+x)] and not e["tareas"]); pv=C+"/Library/YT_DOWNLOADER/privados/"; print("  ",sorted(os.listdir(pv)))
    ok("ningún título a la vista",subprocess.run(["grep","-rlE","pelicula|MPEG|ftyp|Lavf",C+"/Library/YT_DOWNLOADER","--include=*.bin","--include=*.min","--include=indice","--include=tareas.json","--include=llave.json"],capture_output=True,text=True).stdout=="")
    q=get(U+"pm/"+v["id"],{"Range":"bytes=1000001-1400000"}); ok("rango descifrado",q.read()==d[1000001:1400001]); ok("todo descifrado",get(U+"pm/"+v["id"]).read()==d); ok("miniatura cifrada",get(U+"pmini/"+v["id"]).read()[:3]==b"\xff\xd8\xff")
    post("cerrar_privados"); ok("cerrado no entrega nada",cod(U+"pm/"+v["id"])==404 and cod(U+"pmini/"+v["id"])==404 and est()["bov"]["items"]==[])
    print("   intentos:",[post("abrir_clave",clave="mala")["r"] for _ in range(5)],post("abrir_clave",clave="clave123")["r"])
    j=json.load(open(pv+"llave.json")); j["hasta"]=0; json.dump(j,open(pv+"llave.json","w")); ok("abre tras esperar",post("abrir_clave",clave="clave123")["r"].get("ok")); ok("borra los fallos",json.load(open(pv+"llave.json"))["fallos"]==0)
    ok("cambia la clave",post("cambiar_clave",clave="otra")["r"]["ok"]); post("cerrar_privados"); ok("la vieja ya no",'quedan' in post("abrir_clave",clave="clave123")["r"]); ok("la nueva sí",post("abrir_clave",clave="otra")["r"].get("ok"))
    time.sleep(14); ok("se cierra sola sin la página",not est()["bov"]["abierta"])
    post("abrir_clave",clave="otra"); post("sacar",ids=ids); e=esperar(lambda e:len(e["tareas"])==4 and not e["bov"]["trabajo"],60,"sacar"); ok("vuelven idénticos",{x:hashlib.sha256(open(f+x,"rb").read()).hexdigest() for x in os.listdir(f) if os.path.isfile(f+x)}==antes); print("  ",e["aviso"],os.listdir(pv))
    # corte a mitad de un bloqueo
    post("bloquear",ids=[v["id"]]); 
    while not any(x.endswith(".tmp") for x in os.listdir(pv)): pass
    p.send_signal(signal.SIGKILL); p.wait(); ok("corte: el original sigue",os.path.exists(r)); p,U=arrancar(); post("abrir_clave",clave="otra"); print("  ",os.listdir(pv)); ok("corte: limpia restos",not any(x.endswith((".tmp",".bin")) for x in os.listdir(pv)) or not os.path.exists(r))
    # suspensión de iOS
    p.send_signal(signal.SIGSTOP); time.sleep(4); p.send_signal(signal.SIGCONT); time.sleep(1); ok("tras suspender responde y Privados se cerró",not est()["bov"]["abierta"])
    # segunda copia: pasa el link a la primera
    r2=subprocess.run([sys.executable,P,"http://127.0.0.1:9000/b.mp4"],env=E,capture_output=True,text=True,timeout=30); e=esperar(lambda e:e["lectura"]["tipo"]=="video",30,"segunda"); ok("segunda copia pasa el link",True)
    import base64; r3=subprocess.run([sys.executable,P,"abrir",f"{int(time.time())-900}.aHR0"],env=E,capture_output=True,text=True,timeout=30); ok("pedido viejo se ignora",r3.returncode==0 and r3.stdout=="")
    post("salir"); p.wait(10); ok("cierra bien",p.returncode==0); print(open("/tmp/motor.log").read()[-700:])
