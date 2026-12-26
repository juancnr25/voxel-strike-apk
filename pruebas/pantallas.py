"""Recorre la página de iPhone en Chromium con el motor real y saca capturas."""
import sys
import os
exec(open(os.path.join(os.path.dirname(os.path.abspath(__file__)),"motor_prueba.py")).read().split('if __name__')[0])
from playwright.sync_api import sync_playwright
W,H=(int(x) for x in (sys.argv[1] if len(sys.argv)>1 else "393x740").split("x")); D="/tmp/cap"; subprocess.run(["rm","-rf",D]); os.makedirs(D)
p,U=arrancar(); globals()["U"]=U
n=[0]
with sync_playwright() as pw:
    b=getattr(pw,os.environ.get('NAVEGADOR','chromium')).launch(); c=b.new_context(viewport={"width":W,"height":H},device_scale_factor=2,has_touch=True,is_mobile=True,locale="es-PE",bypass_csp=True); g=c.new_page()
    er=[]; g.on("pageerror",lambda e:er.append(str(e))); g.on("console",lambda m:er.append(m.text) if m.type=="error" else None)
    def foto(q): g.wait_for_timeout(350); n[0]+=1; g.screenshot(path=f"{D}/{n[0]:02d}-{q}.png")
    def t(sel): g.locator(sel).first.tap()
    g.goto(U); g.wait_for_timeout(900); foto("vacia"); esperar(lambda e:e["motor"]["fase"]=="listo",40)
    g.locator("#link").fill("http://127.0.0.1:9000/d/pelicula.mpd"); g.wait_for_selector(".portada",timeout=20000); g.wait_for_timeout(500); foto("video")
    t("[data-a=e_tipo][data-v=audio]"); foto("audio"); t("[data-a=e_tipo][data-v=video]"); t("[data-a=e_n][data-v='480']"); g.wait_for_timeout(200); assert est()["lectura"]["e"]["n"]==480
    t("[data-a=descargar]"); esperar(lambda e:e["tareas"] and e["tareas"][0]["fase"]=="lista"); foto("lista")
    g.locator("#link").fill("http://127.0.0.1:9000/v1.html"); g.wait_for_selector("[data-a=e_corte]"); t("[data-a=e_corte]"); g.wait_for_selector("#rango"); g.locator("#t_hasta").fill("0:22"); g.locator("#t_hasta").blur(); g.wait_for_timeout(300); foto("fragmento"); print(est()["lectura"]["e"]); t("[data-a=e_corte]"); g.wait_for_timeout(200)
    t("[data-a=descargar]"); g.wait_for_selector("#enc"); g.locator("#link").fill("http://127.0.0.1:9000/v2.html"); g.wait_for_selector("[data-a=e_tipo]"); t("[data-a=e_tipo][data-v=audio]"); g.wait_for_timeout(300); t("[data-a=descargar]"); g.wait_for_selector("text=En cola"); g.wait_for_timeout(1300); foto("bajando")
    t("[data-a=pausar]"); esperar(lambda e:any(x["fase"]=="pausa" for x in e["tareas"])); g.wait_for_timeout(600); foto("pausa"); t("[data-a=reanudar]")
    esperar(lambda e:all(x["fase"]=="lista" for x in e["tareas"]),60); g.wait_for_timeout(600)
    g.locator("#link").fill("http://127.0.0.1:9000/nada.mp4"); g.wait_for_selector("[data-a=releer]"); foto("fallo"); t("[data-a=cerrar_lectura]")
    t("nav [data-v='1']"); g.wait_for_timeout(700); foto("archivos"); t("[data-a=menu]"); g.wait_for_timeout(300); foto("menu"); g.locator(".velo").tap(position={"x":120,"y":20}); g.wait_for_timeout(200)
    g.locator(".velo").count() and g.evaluate("cerrarHoja()")
    # mantener presionado
    r=g.locator(".item").first.bounding_box(); g.mouse.move(r["x"]+90,r["y"]+30); g.mouse.down(); g.wait_for_timeout(600); g.mouse.up(); g.wait_for_timeout(200); foto("elegidos"); print("elegidos:",g.locator("#cab h1").inner_text())
    t("[data-a=todos]"); t("[data-a=bloquear]"); g.wait_for_selector("#k1"); g.wait_for_timeout(500); foto("crear"); g.locator("#k1").fill("selva88"); g.locator("#k2").fill("selva8"); print("nota:",g.locator("#nota").inner_text(), g.locator("#ok").is_disabled()); g.locator("#k2").fill("selva88"); foto("crear2"); t("#ok"); g.wait_for_selector("[data-a=op_privados]"); g.wait_for_timeout(900); foto("privados")
    t(".item"); g.wait_for_selector("#cine video, #cine audio"); g.wait_for_timeout(1500); foto("cine"); m=g.evaluate("(()=>{const m=document.querySelector('#cine video,#cine audio');m.currentTime=3;return new Promise(r=>setTimeout(()=>r([m.readyState,m.currentTime,m.duration,m.error&&m.error.code]),900))})()"); print("reproductor:",m); t("[data-a=cerrar_cine]")
    t("[data-a=op_privados]"); g.wait_for_timeout(300); foto("op"); t("[data-a=cerrar_ya]"); g.wait_for_selector("[data-a=privados]"); print("tras cerrar:",g.locator("#vista h1").inner_text(), est()["bov"]["abierta"]); foto("archivos-vacio")
    t("[data-a=privados]"); g.wait_for_selector("#k"); g.wait_for_timeout(500); foto("puerta"); g.locator("#k").fill("mal"); t("#ok"); g.wait_for_timeout(900); foto("errada"); g.locator("#k").fill("selva88"); g.keyboard.press("Enter"); g.wait_for_selector("[data-a=op_privados]"); g.wait_for_timeout(300)
    t("[data-a=menu]"); t(".hoja [data-a=sacar]"); g.wait_for_timeout(1200); foto("sacado"); g.evaluate("history.back()"); g.wait_for_timeout(500); print("atrás:",g.locator("#vista h1").inner_text())
    # la página se recarga sola al volver a a-Shell
    g.reload(); g.wait_for_timeout(700); print("tras recargar:",g.locator("#vista h1").inner_text()); foto("archivos2")
    t("[data-a=menu]"); t(".hoja [data-a=borrar]"); g.wait_for_timeout(300); foto("borrar"); t("[data-a=confirmar]"); g.wait_for_timeout(500); print("tareas:",len(est()["tareas"]))
    t("nav [data-v='2']"); foto("ajustes"); t("[data-a=pref]"); t("[data-a=a_calidad]"); g.wait_for_timeout(300); foto("calidad"); t(".hoja [data-v='720']"); g.wait_for_timeout(400); print(est()["prefs"]); t("[data-a=registro]"); g.wait_for_selector("#reg"); foto("registro"); g.evaluate("cerrarHoja()"); t("[data-a=salir]"); g.wait_for_timeout(900); foto("salir"); print("código",p.wait(10))
    print("errores:",er)
