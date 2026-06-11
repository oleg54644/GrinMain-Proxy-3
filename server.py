#!/usr/bin/env python3
"""
GrinMain Proxy Server
Принимает HTTP прокси, конвертирует в SOCKS5 и раздаёт клиентам.

Запуск:
    pip install flask requests pysocks
    python server.py
"""

import asyncio
import json
import logging
import socket
import struct
import threading
from datetime import datetime
from flask import Flask, jsonify, request

logging.basicConfig(
    level=logging.INFO,
    format="%(asctime)s [%(levelname)s] %(message)s"
)
log = logging.getLogger("GrinMainServer")

app = Flask(__name__)

# ─── Storage ──────────────────────────────────────────────────────────────────

# In-memory list of proxies: {"host": "1.2.3.4", "port": 8080}
_proxies: list[dict] = []
_socks5_servers: list[dict] = []  # converted SOCKS5 entries {"host":..,"port":..}
_lock = threading.Lock()

# ─── SOCKS5 bridge ────────────────────────────────────────────────────────────

class Socks5Bridge:
    """
    Starts a local SOCKS5 server that forwards traffic through an HTTP proxy.
    One instance per HTTP proxy converted.
    """

    def __init__(self, http_host: str, http_port: int, local_port: int):
        self.http_host = http_host
        self.http_port = http_port
        self.local_port = local_port
        self._server_thread: threading.Thread | None = None
        self._running = False

    def start(self):
        self._running = True
        self._server_thread = threading.Thread(target=self._run, daemon=True)
        self._server_thread.start()
        log.info(f"SOCKS5 bridge started on port {self.local_port} "
                 f"-> HTTP {self.http_host}:{self.http_port}")

    def stop(self):
        self._running = False

    def _run(self):
        try:
            srv = socket.socket(socket.AF_INET, socket.SOCK_STREAM)
            srv.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
            srv.bind(("0.0.0.0", self.local_port))
            srv.listen(64)
            srv.settimeout(1.0)

            while self._running:
                try:
                    client, addr = srv.accept()
                    threading.Thread(
                        target=self._handle_client,
                        args=(client,),
                        daemon=True
                    ).start()
                except socket.timeout:
                    continue
        except Exception as e:
            log.error(f"Bridge error on port {self.local_port}: {e}")

    def _handle_client(self, client: socket.socket):
        try:
            # SOCKS5 greeting
            data = client.recv(2)
            if len(data) < 2 or data[0] != 0x05:
                client.close()
                return

            nmethods = data[1]
            client.recv(nmethods)
            # Accept "no auth"
            client.sendall(b"\x05\x00")

            # SOCKS5 request
            header = client.recv(4)
            if len(header) < 4 or header[1] != 0x01:  # CONNECT only
                client.sendall(b"\x05\x07\x00\x01" + b"\x00" * 6)
                client.close()
                return

            atyp = header[3]
            if atyp == 0x01:   # IPv4
                addr_raw = client.recv(4)
                host = socket.inet_ntoa(addr_raw)
            elif atyp == 0x03: # domain
                length = client.recv(1)[0]
                host = client.recv(length).decode()
            else:
                client.close()
                return

            port_raw = client.recv(2)
            port = struct.unpack("!H", port_raw)[0]

            # Connect through HTTP CONNECT tunnel
            upstream = socket.socket(socket.AF_INET, socket.SOCK_STREAM)
            upstream.settimeout(10)
            upstream.connect((self.http_host, self.http_port))

            connect_req = (
                f"CONNECT {host}:{port} HTTP/1.1\r\n"
                f"Host: {host}:{port}\r\n"
                f"Proxy-Connection: Keep-Alive\r\n\r\n"
            ).encode()
            upstream.sendall(connect_req)

            resp = b""
            while b"\r\n\r\n" not in resp:
                chunk = upstream.recv(512)
                if not chunk:
                    break
                resp += chunk

            if b"200" not in resp:
                client.sendall(b"\x05\x01\x00\x01" + b"\x00" * 6)
                client.close()
                upstream.close()
                return

            # Success
            client.sendall(b"\x05\x00\x00\x01\x00\x00\x00\x00\x00\x00")

            # Bidirectional pipe
            def forward(src, dst):
                try:
                    while True:
                        data = src.recv(4096)
                        if not data:
                            break
                        dst.sendall(data)
                except Exception:
                    pass
                finally:
                    try: src.close()
                    except: pass
                    try: dst.close()
                    except: pass

            t1 = threading.Thread(target=forward, args=(client, upstream), daemon=True)
            t2 = threading.Thread(target=forward, args=(upstream, client), daemon=True)
            t1.start()
            t2.start()
            t1.join()
            t2.join()

        except Exception as e:
            log.debug(f"Client handler error: {e}")
            try: client.close()
            except: pass


# ─── Proxy management ─────────────────────────────────────────────────────────

_bridges: dict[str, Socks5Bridge] = {}
_next_port = 20000


def add_http_proxy(host: str, port: int) -> dict:
    """Convert an HTTP proxy to SOCKS5 bridge and register it."""
    global _next_port
    key = f"{host}:{port}"

    with _lock:
        # Check duplicate
        existing = next((p for p in _proxies if p["host"] == host and p["port"] == port), None)
        if existing:
            return {"status": "exists", "proxy": existing}

        socks5_port = _next_port
        _next_port += 1

        bridge = Socks5Bridge(host, port, socks5_port)
        bridge.start()
        _bridges[key] = bridge

        entry = {
            "id": len(_proxies) + 1,
            "http_host": host,
            "http_port": port,
            "socks5_host": "127.0.0.1",
            "socks5_port": socks5_port,
            "added_at": datetime.utcnow().isoformat()
        }
        _proxies.append(entry)

    return {"status": "added", "proxy": entry}


# ─── REST API ─────────────────────────────────────────────────────────────────

@app.route("/proxies", methods=["GET"])
def get_proxies():
    """
    Returns the proxy list.
    Default format: plain text "socks5_host:socks5_port" per line
    ?format=json → JSON array
    """
    fmt = request.args.get("format", "text")
    with _lock:
        proxies_copy = list(_proxies)

    if fmt == "json":
        return jsonify(proxies_copy)

    # Plain text: "host:port" per line (SOCKS5 addresses)
    lines = [f"{p['socks5_host']}:{p['socks5_port']}" for p in proxies_copy]
    return "\n".join(lines), 200, {"Content-Type": "text/plain"}


@app.route("/proxies", methods=["POST"])
def upload_proxy():
    """
    Upload one or more HTTP proxies.
    Body JSON: {"host": "1.2.3.4", "port": 8080}
    or list: [{"host":..,"port":..}, ...]
    Also accepts plain text body: "host:port\nhost:port\n..."
    """
    results = []

    content_type = request.content_type or ""
    if "application/json" in content_type:
        data = request.get_json(force=True)
        if isinstance(data, dict):
            data = [data]
        for item in data:
            host = item.get("host", "").strip()
            port = int(item.get("port", 0))
            if host and port:
                results.append(add_http_proxy(host, port))
    else:
        # Plain text "host:port"
        body = request.get_data(as_text=True).strip()
        for line in body.splitlines():
            line = line.strip()
            if ":" in line:
                parts = line.split(":")
                host = parts[0].strip()
                try:
                    port = int(parts[1].strip())
                    results.append(add_http_proxy(host, port))
                except ValueError:
                    results.append({"status": "error", "line": line})

    return jsonify({"results": results}), 201


@app.route("/proxies/<int:proxy_id>", methods=["DELETE"])
def delete_proxy(proxy_id):
    """Remove a proxy by ID."""
    with _lock:
        proxy = next((p for p in _proxies if p["id"] == proxy_id), None)
        if not proxy:
            return jsonify({"error": "Not found"}), 404

        key = f"{proxy['http_host']}:{proxy['http_port']}"
        bridge = _bridges.pop(key, None)
        if bridge:
            bridge.stop()

        _proxies.remove(proxy)

    return jsonify({"status": "deleted"}), 200


@app.route("/status", methods=["GET"])
def status():
    with _lock:
        count = len(_proxies)
    return jsonify({
        "status": "running",
        "proxies": count,
        "server": "GrinMain Proxy Server v1.0"
    })


# ─── Entry point ──────────────────────────────────────────────────────────────

if __name__ == "__main__":
    HOST = "0.0.0.0"
    PORT = 6573

    log.info(f"GrinMain Proxy Server starting on {HOST}:{PORT}")
    log.info("Endpoints:")
    log.info("  GET  /proxies         — list proxies (SOCKS5 host:port lines)")
    log.info("  GET  /proxies?format=json — list proxies as JSON")
    log.info("  POST /proxies         — add HTTP proxy (JSON or plain text)")
    log.info("  DELETE /proxies/<id>  — remove proxy")
    log.info("  GET  /status          — server status")

    app.run(host=HOST, port=PORT, threaded=True)
