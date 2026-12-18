#!/usr/bin/env python3
"""
Krais LAN Ping & Sync Agent (Python 3 stdlib, sin dependencias externas).
Funciona en Linux, Raspberry Pi, macOS, Windows y Termux (Android).

Uso:
  python3 agent/krais_agent.py --port 8787
"""

import argparse
import http.server
import json
import mimetypes
import os
import platform
import re
import socket
import subprocess
import time
import urllib.parse
from pathlib import Path

ROOT_DIR = Path(__file__).resolve().parent.parent
TEAM_FILE = ROOT_DIR / "data" / "team-workspace.json"
HOST_RE = re.compile(r"^[a-zA-Z0-9._:-]{2,253}$")

mimetypes.add_type("application/manifest+json", ".webmanifest")


def get_lan_ips():
    ips = set()
    try:
        s = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
        s.connect(("8.8.8.8", 80))
        ips.add(s.getsockname()[0])
        s.close()
    except Exception:
        pass
    try:
        for info in socket.getaddrinfo(socket.gethostname(), None, socket.AF_INET):
            ip = info[4][0]
            if not ip.startswith("127."):
                ips.add(ip)
    except Exception:
        pass
    return sorted(ips)


def run_icmp_ping(host: str, count: int = 4):
    if not HOST_RE.match(host):
        raise ValueError("Host inválido")
    count = max(1, min(10, int(count)))
    is_win = platform.system().lower().startswith("win")
    samples = []
    resolved_ip = host
    ttl_last = None

    for seq in range(1, count + 1):
        cmd = (
            ["ping", "-n", "1", "-w", "1500", host]
            if is_win
            else ["ping", "-c", "1", "-W", "2", host]
        )
        t0 = time.perf_counter()
        try:
            proc = subprocess.run(cmd, capture_output=True, text=True, timeout=3)
            out = (proc.stdout or "") + "\n" + (proc.stderr or "")
            if proc.returncode == 0:
                m_time = re.search(r"(?:time|tiempo)[=<]\s*([\d.,]+)\s*ms", out, re.I)
                rtt = float(m_time.group(1).replace(",", ".")) if m_time else round((time.perf_counter() - t0) * 1000, 1)
                m_ttl = re.search(r"ttl[=:]\s*(\d+)", out, re.I)
                ttl = int(m_ttl.group(1)) if m_ttl else None
                if ttl is not None:
                    ttl_last = ttl
                m_ip = re.search(r"\b(\d{1,3}(?:\.\d{1,3}){3})\b", out)
                if m_ip:
                    resolved_ip = m_ip.group(1)
                samples.append({"seq": seq, "ok": True, "rttMs": round(rtt, 1), "ttl": ttl, "status": "ICMP Echo Reply"})
            else:
                samples.append({"seq": seq, "ok": False, "rttMs": None, "ttl": None, "status": "Timeout / Unreachable"})
        except subprocess.TimeoutExpired:
            samples.append({"seq": seq, "ok": False, "rttMs": None, "ttl": None, "status": "Timeout"})

    rtts = [s["rttMs"] for s in samples if s["ok"] and s["rttMs"] is not None]
    recv = len(rtts)
    loss = round(((count - recv) / count) * 100)
    return {
        "ok": recv > 0,
        "host": host,
        "resolvedIp": resolved_ip,
        "sent": count,
        "received": recv,
        "lossPct": loss,
        "minMs": min(rtts) if rtts else None,
        "avgMs": round(sum(rtts) / recv, 1) if recv else None,
        "maxMs": max(rtts) if rtts else None,
        "ttl": ttl_last,
        "samples": samples,
    }


def run_tcp_probe(host: str, ports_raw: str):
    if not HOST_RE.match(host):
        raise ValueError("Host inválido")
    ports = []
    for item in (ports_raw or "22,80,443,3389,8080").split(","):
        item = item.strip()
        if item.isdigit():
            p = int(item)
            if 1 <= p <= 65535:
                ports.append(p)
        if len(ports) >= 12:
            break
    if not ports:
        ports = [22, 80, 443, 3389, 8080]

    results = []
    for p in ports:
        t0 = time.perf_counter()
        opened = False
        sock = socket.socket(socket.AF_INET, socket.SOCK_STREAM)
        sock.settimeout(0.8)
        try:
            sock.connect((host, p))
            opened = True
        except Exception:
            opened = False
        finally:
            sock.close()
        ms = round((time.perf_counter() - t0) * 1000, 1)
        results.append({"port": p, "open": opened, "ms": ms})
    return {"ok": True, "host": host, "ports": results}


class KraisHandler(http.server.BaseHTTPRequestHandler):
    def _send_cors_headers(self):
        self.send_header("Access-Control-Allow-Origin", "*")
        self.send_header("Access-Control-Allow-Methods", "GET, PUT, OPTIONS")
        self.send_header("Access-Control-Allow-Headers", "Content-Type")
        self.send_header("Access-Control-Allow-Private-Network", "true")
        self.send_header("Cache-Control", "no-store")

    def _send_json(self, code: int, payload):
        body = json.dumps(payload, ensure_ascii=False).encode("utf-8")
        self.send_response(code)
        self._send_cors_headers()
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def do_OPTIONS(self):
        self.send_response(204)
        self._send_cors_headers()
        self.end_headers()

    def do_PUT(self):
        parsed = urllib.parse.urlparse(self.path)
        if parsed.path != "/api/workspace":
            self._send_json(404, {"error": "Ruta no encontrada"})
            return
        length = int(self.headers.get("Content-Length", "0"))
        raw = self.rfile.read(length)
        try:
            data = json.loads(raw.decode("utf-8"))
        except Exception:
            self._send_json(400, {"error": "JSON inválido"})
            return
        TEAM_FILE.parent.mkdir(parents=True, exist_ok=True)
        TEAM_FILE.write_text(json.dumps(data, ensure_ascii=False, indent=2), encoding="utf-8")
        self._send_json(200, {"ok": True, "saved": True})

    def do_GET(self):
        parsed = urllib.parse.urlparse(self.path)
        query = urllib.parse.parse_qs(parsed.query)

        if parsed.path == "/api/health":
            self._send_json(
                200,
                {
                    "app": "krais-agent",
                    "version": "1.0.0",
                    "platform": f"python-{platform.system().lower()}",
                    "hostname": socket.gethostname(),
                },
            )
            return

        if parsed.path == "/api/ping":
            host = (query.get("host") or [""])[0].strip()
            cnt = int((query.get("count") or ["4"])[0])
            try:
                self._send_json(200, run_icmp_ping(host, cnt))
            except Exception as exc:
                self._send_json(400, {"error": str(exc)})
            return

        if parsed.path == "/api/tcp":
            host = (query.get("host") or [""])[0].strip()
            ports = (query.get("ports") or ["22,80,443,3389,8080"])[0]
            try:
                self._send_json(200, run_tcp_probe(host, ports))
            except Exception as exc:
                self._send_json(400, {"error": str(exc)})
            return

        if parsed.path == "/api/workspace":
            if TEAM_FILE.exists():
                data = json.loads(TEAM_FILE.read_text(encoding="utf-8"))
                self._send_json(200, data)
            else:
                self._send_json(200, {"racks": []})
            return

        rel = "index.html" if parsed.path == "/" else parsed.path.lstrip("/")
        target = (ROOT_DIR / rel).resolve()
        if not str(target).startswith(str(ROOT_DIR.resolve())) or not target.is_file():
            self.send_response(404)
            self.end_headers()
            self.wfile.write(b"404 Not Found")
            return

        mime, _ = mimetypes.guess_type(str(target))
        data = target.read_bytes()
        self.send_response(200)
        self._send_cors_headers()
        self.send_header("Content-Type", mime or "application/octet-stream")
        self.send_header("Content-Length", str(len(data)))
        self.end_headers()
        self.wfile.write(data)

    def log_message(self, fmt, *args):
        print(f"[Krais] {self.address_string()} - {fmt % args}")


def main():
    parser = argparse.ArgumentParser(description="Krais LAN Ping & Sync Agent")
    parser.add_argument("--port", type=int, default=8787)
    parser.add_argument("--host", default="0.0.0.0")
    args = parser.parse_args()

    server = http.server.ThreadingHTTPServer((args.host, args.port), KraisHandler)
    print("\n==========================================================")
    print("  KRAIS LAN AGENT ACTIVO (Python 3)")
    print("==========================================================")
    print(f"  Local : http://127.0.0.1:{args.port}")
    for ip in get_lan_ips():
        print(f"  Celular / LAN : http://{ip}:{args.port}")
    print("  Presiona Ctrl+C para detener.\n")
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        print("\nDeteniendo Krais Agent...")
        server.server_close()


if __name__ == "__main__":
    main()
