# Servidor falso SOLO para probar en emulador (imita /chat y /vision del backend de Kira).
import json, base64, http.server
class H(http.server.BaseHTTPRequestHandler):
    def do_POST(self):
        n=int(self.headers.get('Content-Length',0)); d=json.loads(self.rfile.read(n) or b'{}')
        if self.path.endswith('/vision'):
            img=base64.b64decode(d.get('imageBase64','')); open('/workspace/kira-ai/test/captura_recibida.jpg','wb').write(img)
            out={'description':'(prueba) ya vi tu pantalla wey, me llegó una imagen de %d KB 👀'%(len(img)//1024),'provider':'mock'}
        else:
            last=(d.get('messages') or [{}])[-1].get('content','')
            if 'prueba11' in last.lower():
                out={'reply':'[reac:😂] jajaja no mames\nte pasas de lanza wey\n[sticker:jaja]','provider':'mock'}
            elif 'recordatorio' in last.lower():
                out={'reply':'sale, yo te aviso 😈\nACCIONES: [{"tipo":"recordatorio","minutos":1,"texto":"tomar agua"}]','provider':'mock'}
            elif 'ajustes' in last.lower():
                out={'reply':'va, deja lo abro 😈\nACCIONES: [{"tipo":"abrir_app","nombre":"Settings"},{"tipo":"tocar","texto":"Network & internet"}]','provider':'mock'}
            else:
                out={'reply':'jaja qué onda wey 😈 (respuesta de prueba del servidor falso)','provider':'mock'}
        b=json.dumps(out).encode(); self.send_response(200); self.send_header('Content-Type','application/json'); self.send_header('Content-Length',str(len(b))); self.end_headers(); self.wfile.write(b)
        print(self.path, flush=True)
http.server.HTTPServer(('0.0.0.0',8787),H).serve_forever()
