#!/usr/bin/env python3
import json
import time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer


class StubHandler(BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"

    def do_GET(self):
        if self.path == "/fleet/live/stream":
            self.send_response(200)
            self.send_header("Content-Type", "text/event-stream")
            self.send_header("Cache-Control", "no-cache")
            self.send_header("Connection", "close")
            self.end_headers()
            try:
                self.wfile.write(
                    b"id: 1\nevent: vehicle-update\ndata: path=/fleet/live/stream\n\n"
                )
                self.wfile.flush()
                time.sleep(5)
                self.wfile.write(
                    b"id: 2\nevent: vehicle-update\ndata: path=/fleet/live/stream\n\n"
                )
                self.wfile.flush()
            except BrokenPipeError:
                pass
            return

        if self.path.startswith("/fleet/"):
            body = json.dumps({"path": self.path}).encode()
            self.send_response(200)
            self.send_header("Content-Type", "application/json")
            self.send_header("Content-Length", str(len(body)))
            self.end_headers()
            self.wfile.write(body)
            return

        self.send_response(404)
        self.send_header("Content-Length", "0")
        self.end_headers()

    def log_message(self, format, *args):
        pass


ThreadingHTTPServer(("0.0.0.0", 8080), StubHandler).serve_forever()
