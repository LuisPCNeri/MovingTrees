import urllib.request

from simulator.metrics import Metrics, MetricsServer


def test_render_uses_prometheus_text_format_and_escapes_labels():
    metrics = Metrics()
    metrics.inc("simulator_events_published_total", event_type="battery")
    metrics.set("simulator_vehicles", 3)

    rendered = metrics.render()

    assert "# TYPE simulator_events_published_total counter" in rendered
    assert 'simulator_events_published_total{event_type="battery"} 1' in rendered
    assert "# TYPE simulator_vehicles gauge" in rendered
    assert "simulator_vehicles 3" in rendered


def test_counts_and_gauges_are_tracked_independently_per_label_set():
    metrics = Metrics()
    metrics.inc("requests", event_type="battery")
    metrics.inc("requests", event_type="gps", amount=2)
    metrics.inc("requests", event_type="battery")

    assert metrics.value("requests", event_type="battery") == 2
    assert metrics.value("requests", event_type="gps") == 2
    assert metrics.value("requests") is None


def test_metrics_server_serves_metrics_endpoint():
    metrics = Metrics()
    metrics.set("simulator_up", 1)
    server = MetricsServer(metrics, 0)
    server.start()
    port = server._server.server_address[1]
    try:
        with urllib.request.urlopen(f"http://127.0.0.1:{port}/metrics") as response:
            body = response.read().decode("utf-8")
        assert response.status == 200
        assert "simulator_up 1" in body
    finally:
        server.stop()
