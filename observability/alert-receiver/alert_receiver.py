import json
import signal
import threading
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

ALERTS = []
LOCK = threading.Lock()


class AlertHandler(BaseHTTPRequestHandler):
    def do_POST(self):
        if self.path != "/alerts":
            self.send_response(404)
            self.end_headers()
            return
        length = int(self.headers.get("Content-Length", "0"))
        try:
            payload = json.loads(self.rfile.read(length) or b"{}")
        except json.JSONDecodeError:
            self.send_response(400)
            self.end_headers()
            return
        with LOCK:
            ALERTS.append(payload)
            print(json.dumps(payload), flush=True)
        body = b'{"status":"ok"}'
        self.send_response(200)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def do_GET(self):
        if self.path != "/alerts":
            self.send_response(404)
            self.end_headers()
            return
        with LOCK:
            body = json.dumps(ALERTS).encode("utf-8")
        self.send_response(200)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def log_message(self, format, *args):
        return


def main():
    port = int(__import__("os").getenv("ALERT_RECEIVER_PORT", "5001"))
    server = ThreadingHTTPServer(("0.0.0.0", port), AlertHandler)
    stopped = threading.Event()
    signal.signal(signal.SIGTERM, lambda *_: stopped.set())
    signal.signal(signal.SIGINT, lambda *_: stopped.set())
    threading.Thread(target=server.serve_forever, daemon=True).start()
    try:
        while not stopped.wait(1):
            pass
    finally:
        server.shutdown()
        server.server_close()


if __name__ == "__main__":
    main()
