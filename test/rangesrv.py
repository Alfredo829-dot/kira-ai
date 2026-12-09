import http.server, os, re, sys
ROOT='/workspace/kira-ai/test/models'
class H(http.server.BaseHTTPRequestHandler):
    def do_GET(self):
        f=os.path.join(ROOT,os.path.basename(self.path))
        if not os.path.isfile(f): self.send_response(404); self.end_headers(); return
        size=os.path.getsize(f); rng=self.headers.get('Range'); start=0
        if rng:
            m=re.match(r'bytes=(\d+)-',rng); start=int(m.group(1))
            self.send_response(206); self.send_header('Content-Range','bytes %d-%d/%d'%(start,size-1,size))
        else: self.send_response(200)
        self.send_header('Content-Length',str(size-start)); self.send_header('Accept-Ranges','bytes'); self.end_headers()
        with open(f,'rb') as fh:
            fh.seek(start)
            lim=int(os.environ.get('LIMIT','0'))  # corta la descarga a propósito pa probar reanudar
            sent=0
            while True:
                b=fh.read(65536)
                if not b: break
                try: self.wfile.write(b)
                except Exception: break
                sent+=len(b)
                if lim and sent>=lim: break
    def log_message(self,*a): sys.stderr.write(self.headers.get('Range','-')+' '+self.path+'\n')
http.server.ThreadingHTTPServer(('0.0.0.0',8788),H).serve_forever()
