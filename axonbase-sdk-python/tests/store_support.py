"""Shared helpers for the tests that need a running AxonBase server.

Set ``AXON_TEST_URL`` (for example ``ws://127.0.0.1:8000/rpc/ws``) to run them. When the server runs in a
container, set ``AXON_TEST_EMBED_HOST=host.docker.internal`` so it can reach the fake embedding provider.
"""

import hashlib
import json
import os
import re
import threading
import uuid
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

import pytest

DIMENSIONS = 32
URL = os.getenv("AXON_TEST_URL", "")
needs_server = pytest.mark.skipif(not URL, reason="AXON_TEST_URL is required")


def words_vector(text: str) -> list[float]:
    """Deterministic bag of words: texts that share words are close."""
    vector = [0.0] * DIMENSIONS
    vector[0] = 0.01
    for word in re.findall(r"\w+", text.lower()):
        slot = 1 + int(hashlib.md5(word.encode()).hexdigest(), 16) % (DIMENSIONS - 1)
        vector[slot] += 1.0
    return vector


def connection() -> dict:
    return {"url": URL, "password": os.getenv("AXON_TEST_PASSWORD") or None,
            "namespace": "tests", "database": "sdk"}


def new_table(prefix: str = "t") -> str:
    return f"{prefix}_{uuid.uuid4().hex[:12]}"


class _Provider(BaseHTTPRequestHandler):
    def do_POST(self):  # noqa: N802
        body = json.loads(self.rfile.read(int(self.headers["Content-Length"])))
        texts = body["input"] if isinstance(body["input"], list) else [body["input"]]
        data = [{"index": i, "embedding": words_vector(t)} for i, t in enumerate(texts)]
        payload = json.dumps({"data": data}).encode()
        self.send_response(200)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(payload)))
        self.end_headers()
        self.wfile.write(payload)

    def log_message(self, *args):
        pass


def start_provider() -> tuple[ThreadingHTTPServer, str]:
    """A local ``/v1/embeddings`` provider, so database-side embeddings are tested without a paid API."""
    server = ThreadingHTTPServer(("0.0.0.0", 0), _Provider)
    threading.Thread(target=server.serve_forever, daemon=True).start()
    host = os.getenv("AXON_TEST_EMBED_HOST", "127.0.0.1")
    return server, f"http://{host}:{server.server_address[1]}/v1/embeddings"
