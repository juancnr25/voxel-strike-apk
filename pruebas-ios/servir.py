import http.server,os,re,sys,time,socketserver
class H(http.server.BaseHTTPRequestHandler):
    protocol_version="HTTP/1.1"
    def log_message(self,*a): pass
    def do_GET(self):
        p=self.path.split("?")[0].lstrip("/"); r=os.environ.get("SITIO","/tmp/sitio")+"/"+p
        if p=="lista":
            return self.manda(b"<html><head><title>x</title></head><body>nada</body></html>","text/html")
        if not os.path.isfile(r): self.send_response(404); self.send_header("Content-Length","0"); self.end_headers(); return
        t=os.path.getsize(r); m=re.match(r"bytes=(\d+)-(\d*)",self.headers.get("Range") or ""); a,b=0,t-1
        if m: a=int(m[1]); b=int(m[2]) if m[2] else b
        self.send_response(206 if m else 200); self.send_header("Content-Type",{"mp4":"video/mp4","mp3":"audio/mpeg","mpd":"application/dash+xml","m4s":"video/mp4","jpg":"image/jpeg","html":"text/html"}.get(p.split(".")[-1],"application/octet-stream"))
        self.send_header("Accept-Ranges","bytes"); self.send_header("Content-Length",str(b-a+1))
        if m: self.send_header("Content-Range",f"bytes {a}-{b}/{t}")
        self.end_headers()
        if self.command=="HEAD": return
        ritmo=float(re.search(r"ritmo=(\d+)",self.path)[1])*1e6 if "ritmo=" in self.path else 1e12
        with open(r,"rb") as f:
            f.seek(a)
            while a<=b:
                d=f.read(min(65536,b-a+1)); self.wfile.write(d); a+=len(d); time.sleep(len(d)/ritmo)
    do_HEAD=do_GET
    def manda(self,b,t): self.send_response(200); self.send_header("Content-Type",t); self.send_header("Content-Length",str(len(b))); self.end_headers(); self.wfile.write(b)
class S(socketserver.ThreadingMixIn,http.server.HTTPServer): daemon_threads=True
S(("127.0.0.1",9000),H).serve_forever()
