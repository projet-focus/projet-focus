# Petit serveur de test : répond la même page neutre à toutes les adresses.
# Les faux sites (instagram.pftest, youtube.pftest…) pointent vers lui via /etc/hosts.
import http.server

PAGE = b"""<!doctype html><html><head><meta name=viewport content="width=device-width"><title>Page de test</title></head>
<body style="font:20px system-ui;padding:20px"><h1>Page de test</h1>
<div id="message-accessories-1"><div class="imageWrapper_x" style="width:200px;height:150px;background:#c33">IMAGE</div></div>
</body></html>"""

class H(http.server.BaseHTTPRequestHandler):
    def do_GET(self):
        self.send_response(200)
        self.send_header("Content-Type", "text/html; charset=utf-8")
        self.end_headers()
        self.wfile.write(PAGE)
    def log_message(self, *a):
        pass

http.server.ThreadingHTTPServer(("0.0.0.0", 80), H).serve_forever()
