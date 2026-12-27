"""Resuelve códigos reales de YouTube con el node limitado de a-Shell y compara con los resultados que publica yt-dlp."""
import importlib.util, os, sys, time, subprocess, shutil, collections
A=os.path.dirname(os.path.abspath(__file__)); os.makedirs("/tmp/fake",exist_ok=True); shutil.copy(A+"/node_ashell","/tmp/fake/node"); os.chmod("/tmp/fake/node",0o755)
os.environ["NODE_REAL"]=shutil.which("node"); os.environ["PATH"]="/tmp/fake:"+os.environ["PATH"]; os.environ["YTDL_CASA"]="/tmp/casa4"; os.makedirs("/tmp/casa4/Documents",exist_ok=True)
sys.path.insert(0,A); sys.argv=["x"]; import ytdl as m; m.carpetas(); m.preparar_motor(); print(m.app.motor)
subprocess.run(["curl","-fsSL","https://raw.githubusercontent.com/yt-dlp/yt-dlp/master/test/test_jsc/test_ejs_integration.py","-o","/tmp/vect.py"],check=True)
s=importlib.util.spec_from_file_location("vect","/tmp/vect.py"); v=importlib.util.module_from_spec(s); sys.modules["vect"]=v; s.loader.exec_module(v)
import yt_dlp
from yt_dlp.extractor.youtube.jsc._builtin.node import NodeJCP
from yt_dlp.extractor.youtube.pot._director import YoutubeIEContentProviderLogger
y=yt_dlp.YoutubeDL(m.opciones(m.argumentos_base(True))); ie=y.get_info_extractor("Youtube"); ie.initialize()
j=NodeJCP(ie,YoutubeIEContentProviderLogger(ie,"prueba"),None); j.is_dev=True; print("disponible:",j.is_available())
por=collections.OrderedDict()
for q,r in zip(v.requests,v.responses): por.setdefault(q.input.player_url,[]).append((q,r))
bien=0; n=0
for u,l in list(por.items())[-14:]:
    t=time.time(); x=[]; m.app.motor["node"]="v26"
    try: x=list(j.bulk_solve([q for q,_ in l])); b=[a==r for a,(_,r) in zip(x,l)]
    except Exception as e: b=[repr(e)[:200]]
    n+=1; bien+=all(z is True for z in b); print(u[30:],b,f"{time.time()-t:.1f} s",[str(getattr(a,'error',''))[:200] for a in x if getattr(a,'error',None)] if b!=[] else "",flush=True)
print("JAVASCRIPT",bien,"de",n)
