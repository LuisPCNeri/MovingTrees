import threading
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

HELP = {
    "simulator_up": "Whether the simulator metrics endpoint is serving.",
    "simulator_vehicles": "Number of vehicles simulated by this process.",
    "simulator_publish_rate": "Configured aggregate telemetry publish rate per second.",
    "simulator_fault_probability": "Configured fault probability per vehicle tick.",
    "simulator_loop_iterations_total": "Simulator scheduling loop iterations.",
    "simulator_events_published_total": "Telemetry events accepted by the MQTT client.",
    "simulator_event_validation_failures_total": "Telemetry events rejected before publishing.",
}


def _escape_label(value):
    return str(value).replace("\\", "\\\\").replace("\n", "\\n").replace('"', '\\"')


class Metrics:
    def __init__(self):
        self._lock = threading.Lock()
        self._counters = {}
        self._gauges = {}

    def inc(self, name, amount=1, **labels):
        key = self._key(labels)
        with self._lock:
            self._counters[(name, key)] = self._counters.get((name, key), 0) + amount

    def set(self, name, value, **labels):
        key = self._key(labels)
        with self._lock:
            self._gauges[(name, key)] = value

    def value(self, name, **labels):
        key = self._key(labels)
        with self._lock:
            if (name, key) in self._counters:
                return self._counters[(name, key)]
            return self._gauges.get((name, key))

    def render(self):
        lines = []
        with self._lock:
            counters = list(self._counters.items())
            gauges = list(self._gauges.items())
        for name in sorted({entry[0][0] for entry in counters + gauges}):
            metric_type = (
                "counter"
                if any(entry[0][0] == name for entry in counters)
                else "gauge"
            )
            if name in HELP:
                lines.append(f"# HELP {name} {HELP[name]}")
            lines.append(f"# TYPE {name} {metric_type}")
            samples = [
                (key, value)
                for (metric, key), value in counters + gauges
                if metric == name
            ]
            for labels, value in sorted(samples):
                if labels:
                    lines.append(f"{name}{{{labels}}} {value}")
                else:
                    lines.append(f"{name} {value}")
        return "\n".join(lines) + "\n"

    @staticmethod
    def _key(labels):
        if not labels:
            return ""
        return ",".join(
            f'{key}="{_escape_label(value)}"' for key, value in sorted(labels.items())
        )


class MetricsServer:
    def __init__(self, metrics, port, host="0.0.0.0"):
        self.metrics = metrics
        self.port = port
        self.host = host
        self._server = None
        self._thread = None

    def start(self):
        metrics = self.metrics

        class Handler(BaseHTTPRequestHandler):
            def do_GET(self):
                if self.path != "/metrics":
                    self.send_response(404)
                    self.end_headers()
                    return
                body = metrics.render().encode("utf-8")
                self.send_response(200)
                self.send_header("Content-Type", "text/plain; version=0.0.4; charset=utf-8")
                self.send_header("Content-Length", str(len(body)))
                self.end_headers()
                try:
                    self.wfile.write(body)
                except BrokenPipeError:
                    pass

            def log_message(self, format, *args):
                return

        self._server = ThreadingHTTPServer((self.host, self.port), Handler)
        self._thread = threading.Thread(target=self._server.serve_forever, daemon=True)
        self._thread.start()
        self.metrics.set("simulator_up", 1)

    def stop(self):
        if self._server is None:
            return
        self.metrics.set("simulator_up", 0)
        self._server.shutdown()
        self._server.server_close()
        if self._thread is not None:
            self._thread.join(timeout=5)
        self._server = None
        self._thread = None
