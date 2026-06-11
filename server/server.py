#!/usr/bin/env python3
"""
GrinMain Proxy Server
- Serves HTTP proxies via JSON API at /proxies
- Web panel at /admin for managing proxies
- Runs on port 6573
"""

from http.server import HTTPServer, BaseHTTPRequestHandler
import json
import os
import urllib.parse
from datetime import datetime

DATA_FILE = "proxies.json"
HOST = "0.0.0.0"
PORT = 6573

def load_proxies():
    if not os.path.exists(DATA_FILE):
        return []
    with open(DATA_FILE, "r") as f:
        try:
            return json.load(f)
        except:
            return []

def save_proxies(proxies):
    with open(DATA_FILE, "w") as f:
        json.dump(proxies, f, indent=2)

ADMIN_HTML = """<!DOCTYPE html>
<html lang="ru">
<head>
<meta charset="UTF-8">
<meta name="viewport" content="width=device-width, initial-scale=1.0">
<title>GrinMain Proxy — Admin</title>
<style>
  * { box-sizing: border-box; margin: 0; padding: 0; }
  body { background: #1A1A2E; color: #fff; font-family: 'Segoe UI', sans-serif; min-height: 100vh; }
  .header { background: #0F0F1E; padding: 20px 32px; border-bottom: 2px solid #E94560; display: flex; align-items: center; gap: 16px; }
  .header h1 { color: #E94560; font-size: 24px; font-weight: 700; letter-spacing: 1px; }
  .header .badge { background: #00D4AA; color: #000; padding: 4px 12px; border-radius: 20px; font-size: 13px; font-weight: 600; }
  .container { max-width: 900px; margin: 0 auto; padding: 32px 16px; }
  .card { background: #0F3460; border-radius: 12px; padding: 24px; margin-bottom: 24px; border: 1px solid #1a3a5c; }
  .card h2 { color: #00D4AA; margin-bottom: 16px; font-size: 16px; text-transform: uppercase; letter-spacing: 1px; }
  textarea { width: 100%; background: #16213E; border: 1px solid #2A2A4A; color: #fff; padding: 12px; border-radius: 8px; font-family: monospace; font-size: 14px; resize: vertical; min-height: 120px; }
  textarea:focus { outline: none; border-color: #00D4AA; }
  .hint { color: #B0B0C0; font-size: 13px; margin-top: 8px; }
  .btn { padding: 10px 24px; border: none; border-radius: 8px; font-size: 14px; font-weight: 600; cursor: pointer; transition: all 0.2s; }
  .btn-primary { background: #E94560; color: #fff; }
  .btn-primary:hover { background: #c73350; }
  .btn-danger { background: #FF4444; color: #fff; margin-left: 8px; }
  .btn-danger:hover { background: #cc3333; }
  .btn-green { background: #00D4AA; color: #000; }
  .btn-green:hover { background: #00b894; }
  .btns { display: flex; gap: 8px; margin-top: 12px; flex-wrap: wrap; }
  table { width: 100%; border-collapse: collapse; }
  th { background: #16213E; color: #B0B0C0; padding: 10px 12px; text-align: left; font-size: 12px; text-transform: uppercase; }
  td { padding: 10px 12px; border-bottom: 1px solid #1a2a3a; font-size: 14px; }
  tr:hover td { background: #16213E; }
  .tag { display: inline-block; padding: 2px 8px; border-radius: 4px; font-size: 12px; background: #00D4AA22; color: #00D4AA; }
  .no-data { text-align: center; color: #B0B0C0; padding: 32px; }
  .stats { display: grid; grid-template-columns: repeat(3, 1fr); gap: 16px; margin-bottom: 24px; }
  .stat { background: #0F3460; border-radius: 12px; padding: 20px; text-align: center; }
  .stat .num { font-size: 32px; font-weight: 700; color: #E94560; }
  .stat .label { color: #B0B0C0; font-size: 13px; margin-top: 4px; }
  .msg { padding: 12px 16px; border-radius: 8px; margin-bottom: 16px; }
  .msg.success { background: #00D4AA22; border: 1px solid #00D4AA; color: #00D4AA; }
  .msg.error { background: #E9456022; border: 1px solid #E94560; color: #E94560; }
  code { background: #16213E; padding: 2px 6px; border-radius: 4px; font-family: monospace; color: #FFD700; }
</style>
</head>
<body>
<div class="header">
  <h1>⚡ GrinMain Proxy</h1>
  <span class="badge">ADMIN PANEL</span>
</div>
<div class="container">
  {message}
  
  <div class="stats">
    <div class="stat"><div class="num">{count}</div><div class="label">ПРОКСИ</div></div>
    <div class="stat"><div class="num">6573</div><div class="label">ПОРТ СЕРВЕРА</div></div>
    <div class="stat"><div class="num">↑</div><div class="label">СТАТУС</div></div>
  </div>

  <div class="card">
    <h2>➕ Добавить HTTP прокси</h2>
    <p style="color:#B0B0C0; font-size:13px; margin-bottom:12px;">Формат каждой строки: <code>host:port</code> или <code>host:port:user:pass</code></p>
    <form method="POST" action="/admin/add">
      <textarea name="proxies" placeholder="Введите прокси, каждый на новой строке:&#10;192.168.1.1:8080&#10;10.0.0.1:3128:user:pass&#10;proxy.example.com:8888"></textarea>
      <div class="btns">
        <button type="submit" class="btn btn-primary">💾 Добавить прокси</button>
      </div>
    </form>
  </div>

  <div class="card">
    <h2>📋 Список прокси ({count} шт.)</h2>
    {proxy_table}
    <div class="btns" style="margin-top:16px;">
      <form method="POST" action="/admin/clear" style="display:inline;">
        <button type="submit" class="btn btn-danger" onclick="return confirm('Удалить все прокси?')">🗑 Очистить всё</button>
      </form>
    </div>
  </div>

  <div class="card">
    <h2>🔗 API эндпоинты</h2>
    <p style="color:#B0B0C0; font-size:14px; line-height:2;">
      <code>GET /proxies</code> — получить список прокси (JSON)<br>
      <code>GET /admin</code> — эта панель управления<br>
      <code>POST /admin/add</code> — добавить прокси<br>
      <code>POST /admin/clear</code> — очистить список
    </p>
  </div>
</div>
</body>
</html>"""

class Handler(BaseHTTPRequestHandler):
    def log_message(self, fmt, *args):
        print(f"[{datetime.now().strftime('%H:%M:%S')}] {fmt % args}")

    def send_json(self, data, code=200):
        body = json.dumps(data, ensure_ascii=False).encode("utf-8")
        self.send_response(code)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Content-Length", len(body))
        self.send_header("Access-Control-Allow-Origin", "*")
        self.end_headers()
        self.wfile.write(body)

    def send_html(self, html, code=200):
        body = html.encode("utf-8")
        self.send_response(code)
        self.send_header("Content-Type", "text/html; charset=utf-8")
        self.send_header("Content-Length", len(body))
        self.end_headers()
        self.wfile.write(body)

    def redirect(self, url):
        self.send_response(302)
        self.send_header("Location", url)
        self.end_headers()

    def do_GET(self):
        path = urllib.parse.urlparse(self.path).path

        if path == "/proxies":
            proxies = load_proxies()
            self.send_json(proxies)

        elif path in ("/admin", "/admin/"):
            self.render_admin()

        elif path == "/":
            self.redirect("/admin")

        else:
            self.send_json({"error": "Not found"}, 404)

    def do_POST(self):
        path = urllib.parse.urlparse(self.path).path
        length = int(self.headers.get("Content-Length", 0))
        body = self.rfile.read(length).decode("utf-8")
        params = urllib.parse.parse_qs(body)

        if path == "/admin/add":
            raw = params.get("proxies", [""])[0].strip()
            proxies = load_proxies()
            added = 0
            errors = []

            for line in raw.splitlines():
                line = line.strip()
                if not line:
                    continue
                parts = line.split(":")
                if len(parts) >= 2:
                    try:
                        entry = {
                            "host": parts[0],
                            "port": int(parts[1]),
                            "username": parts[2] if len(parts) > 2 else "",
                            "password": parts[3] if len(parts) > 3 else ""
                        }
                        # Avoid duplicates
                        exists = any(p["host"] == entry["host"] and p["port"] == entry["port"] for p in proxies)
                        if not exists:
                            proxies.append(entry)
                            added += 1
                        else:
                            errors.append(f"{line} — дубликат")
                    except ValueError:
                        errors.append(f"{line} — неверный порт")
                else:
                    errors.append(f"{line} — неверный формат")

            save_proxies(proxies)
            msg = f'<div class="msg success">✅ Добавлено {added} прокси.</div>'
            if errors:
                msg += f'<div class="msg error">⚠️ Пропущено: {", ".join(errors)}</div>'
            self.render_admin(msg)

        elif path == "/admin/clear":
            save_proxies([])
            self.render_admin('<div class="msg success">✅ Список очищен.</div>')

        else:
            self.send_json({"error": "Not found"}, 404)

    def render_admin(self, message=""):
        proxies = load_proxies()
        count = len(proxies)

        if proxies:
            rows = ""
            for i, p in enumerate(proxies):
                auth = "✓" if p.get("username") else "—"
                rows += f"""<tr>
                    <td><span class="tag">#{i+1}</span></td>
                    <td>{p['host']}</td>
                    <td>{p['port']}</td>
                    <td>{auth}</td>
                    <td>
                        <form method="POST" action="/admin/delete" style="display:inline;">
                            <input type="hidden" name="index" value="{i}">
                            <button type="submit" class="btn btn-danger" style="padding:4px 12px;font-size:12px;">✕</button>
                        </form>
                    </td>
                </tr>"""
            table = f"""<table>
                <thead><tr><th>#</th><th>Host</th><th>Port</th><th>Auth</th><th>Действие</th></tr></thead>
                <tbody>{rows}</tbody>
            </table>"""
        else:
            table = '<div class="no-data">📭 Список прокси пуст. Добавьте прокси выше.</div>'

        html = ADMIN_HTML.replace("{message}", message)\
                         .replace("{count}", str(count))\
                         .replace("{proxy_table}", table)
        self.send_html(html)

    def do_DELETE(self):
        pass


# Add delete handler
original_post = Handler.do_POST
def new_post(self):
    path = urllib.parse.urlparse(self.path).path
    if path == "/admin/delete":
        length = int(self.headers.get("Content-Length", 0))
        body = self.rfile.read(length).decode("utf-8")
        params = urllib.parse.parse_qs(body)
        try:
            idx = int(params.get("index", ["-1"])[0])
            proxies = load_proxies()
            if 0 <= idx < len(proxies):
                removed = proxies.pop(idx)
                save_proxies(proxies)
                self.render_admin(f'<div class="msg success">✅ Прокси {removed["host"]}:{removed["port"]} удалён.</div>')
            else:
                self.render_admin('<div class="msg error">⚠️ Индекс не найден.</div>')
        except Exception as e:
            self.render_admin(f'<div class="msg error">⚠️ Ошибка: {e}</div>')
    else:
        original_post(self)

Handler.do_POST = new_post

if __name__ == "__main__":
    print(f"""
╔══════════════════════════════════╗
║     GrinMain Proxy Server        ║
╠══════════════════════════════════╣
║  API:   http://0.0.0.0:{PORT}/proxies ║
║  Admin: http://0.0.0.0:{PORT}/admin   ║
╚══════════════════════════════════╝
""")
    server = HTTPServer((HOST, PORT), Handler)
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        print("\nСервер остановлен.")
