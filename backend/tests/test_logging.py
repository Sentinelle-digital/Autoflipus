import json
import logging

from app.core.logging import JsonFormatter


def test_json_formatter_includes_structured_extra_fields():
    record = logging.LogRecord(
        "app.test",
        logging.INFO,
        __file__,
        1,
        "scrape_run_finished",
        (),
        None,
    )
    record.event = "scrape_run"
    record.source = "2dehands"
    record.duration_ms = 12.5
    record.payload = {"created": 2}

    formatted = JsonFormatter().format(record)
    payload = json.loads(formatted)
    assert payload["message"] == "scrape_run_finished"
    assert payload["level"] == "INFO"
    assert payload["logger"] == "app.test"
    assert payload["event"] == "scrape_run"
    assert payload["source"] == "2dehands"
    assert payload["duration_ms"] == 12.5
    assert payload["payload"] == {"created": 2}
    assert payload["timestamp"].endswith("Z")


def test_json_formatter_survives_non_serialisable_extra_values():
    record = logging.LogRecord("app.test", logging.WARNING, __file__, 1, "msg", (), None)
    record.custom = object()
    payload = json.loads(JsonFormatter().format(record))
    assert isinstance(payload["custom"], str)
