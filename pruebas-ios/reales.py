"""Descargas reales con el motor de iPhone."""
import os
exec(open(os.path.join(os.path.dirname(os.path.abspath(__file__)),"motor_prueba.py")).read().split('if __name__')[0])
p,U=arrancar(); globals()["U"]=U; esperar(lambda e:e["motor"]["fase"]=="listo",60)
f=C+"/Documents/YT_DOWNLOADER/"
def baja(n,u,e=None,max=720):
    t0=time.time(); antes={t["id"] for t in est()["tareas"]}; post("leer",texto=u)
    try: s=esperar(lambda x:x["lectura"]["tipo"] in("video","fallo","lista"),90,n)
    except SystemExit: print("MAL",n,"no respondió"); post("cerrar_lectura"); return
    l=s["lectura"]
    if l["tipo"]=="fallo": print("NO  ",n,"→",l["claro"],"|",l["detalle"][:160],flush=True); post("cerrar_lectura"); return
    if l["tipo"]=="lista": print("LISTA",n,l["info"]["titulo"],len(l["info"]["entradas"]),l["info"]["entradas"][0]); post("elegir",e={"marcados":[0,1],"res":360}); post("descargar")
    else:
        i=l["info"]; print("     ",n,"|",i["titulo"][:60],"|",i["autor"][:30],"|",i["duracion"],"s |",[(c["etiqueta"],c["codec"],round(c["bytes"]/1e6,1)) for c in i["calidades"]],"| idiomas",len(i["idiomas"]),"| subs",i["subs"],flush=True)
        c=[x["n"] for x in i["calidades"] if x["n"] and x["n"]<=max and x["codec"]<3]; post("elegir",e=e or ({"n":c[0]} if c else {})); post("descargar")
    s=esperar(lambda x:all(t["fase"] in("lista","error") for t in x["tareas"]) and len(x["tareas"])>len(antes),240,n)
    for t in s["tareas"]:
        if t["id"] not in antes: print("ok  " if t["fase"]=="lista" else "MAL ",n,"→",t["fase"],t["etiqueta"],t["contenedor"],f"{t['bytes']/1e6:.1f} MB",t["duracion"],"s",t["error"],t["detalle"][:200],f"{time.time()-t0:.0f} s",flush=True)
baja("TED","https://www.ted.com/talks/tim_urban_inside_the_mind_of_a_master_procrastinator",max=360)
baja("TED fragmento con subtítulos","https://www.ted.com/talks/derek_sivers_how_to_start_a_movement",{"subs":True,"corte":True,"desde":10,"hasta":25})
baja("archive.org","https://archive.org/details/Popeye_forPresident",max=480)
baja("Dailymotion","https://www.dailymotion.com/video/x5kesuj",{"tipo":"audio","audio":"mp3"})
baja("TikTok","https://www.tiktok.com/@scout2015/video/6718335390845095173")
baja("Vimeo","https://vimeo.com/76979871")
baja("Twitter","https://twitter.com/SpaceX/status/1732824684683784516")
baja("Reddit","https://www.reddit.com/r/videos/comments/6rrwyj/")
baja("SoundCloud","https://soundcloud.com/ethmusic/lostin-powers-she-so-heavy",{"tipo":"audio","audio":"m4a"})
baja("YouTube","https://www.youtube.com/watch?v=jNQXAC9IVRw")
baja("Bandcamp lista","https://davidtengrc.bandcamp.com/album/animal-crossing-lofi")
for x in sorted(os.listdir(f)):
    if os.path.isfile(f+x): print("  ",x,"|",subprocess.run(["ffprobe","-v","error","-show_entries","stream=codec_name,height:format=duration","-of","compact=nk=1:p=0",f+x],capture_output=True,text=True).stdout.replace("\n"," ; "))
print("\n".join(post("registro")["r"]["registro"][-60:])[:6000]); p.kill()
