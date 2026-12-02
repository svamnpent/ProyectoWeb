"""Pasarela simulada. El servicio valida y autoriza operaciones de prueba."""
import hashlib
import hmac
import json
import logging
import os
import re
import socket
import threading
import uuid
from collections import Counter
from http import HTTPStatus
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from logging.handlers import RotatingFileHandler

AUTHORIZATION_PATH = "/internal/v1/authorizations"
SCENARIOS = {"APROBADO", "RECHAZADO", "INDISPONIBLE"}
REQUEST_ID_PATTERN = re.compile(r"[0-9a-f]{32}")
MAX_AMOUNT = 9_999_999_999


class PaymentServer(ThreadingHTTPServer):
    def __init__(self, address, token):
        super().__init__(address, PaymentHandler)
        self.token = token.encode()
        self.outcomes = Counter(dict.fromkeys(
            ("aprobado", "rechazado", "indisponible", "invalido", "no_autorizado"), 0))
        self.lock = threading.Lock()

    def record(self, outcome):
        with self.lock:
            self.outcomes[outcome] += 1

    def metrics(self):
        with self.lock:
            values = [
                f'phantom_payment_authorizations_total{{outcome="{name}"}} {count}'
                for name, count in self.outcomes.items()
            ]
        return "\n".join([
            "# HELP phantom_payment_authorizations_total Intentos de autorización de la pasarela simulada.",
            "# TYPE phantom_payment_authorizations_total counter",
            *values,
            "",
        ])


class PaymentHandler(BaseHTTPRequestHandler):
    def setup(self):
        super().setup()
        self.connection.settimeout(5)
        self.request_id = uuid.uuid4().hex

    def do_GET(self):
        if self.path == "/health":
            self.send_json(HTTPStatus.OK, {"status": "UP"})
        elif self.path == "/metrics":
            self.send_bytes(HTTPStatus.OK, self.server.metrics().encode(),
                            "text/plain; version=0.0.4; charset=utf-8")
        else:
            self.send_json(HTTPStatus.NOT_FOUND, {"codigo": "NO_ENCONTRADO"})

    def do_POST(self):
        client_request_id = self.headers.get("X-Request-ID", "")
        if REQUEST_ID_PATTERN.fullmatch(client_request_id):
            self.request_id = client_request_id
        if self.path != AUTHORIZATION_PATH:
            self.send_json(HTTPStatus.NOT_FOUND, {"codigo": "NO_ENCONTRADO"})
            return

        expected = b"Bearer " + self.server.token
        if not hmac.compare_digest(self.headers.get("Authorization", "").encode(), expected):
            self.respond(HTTPStatus.UNAUTHORIZED, "no_autorizado", {"codigo": "NO_AUTORIZADO"})
            return

        if self.headers.get_content_type() != "application/json":
            self.respond(HTTPStatus.UNSUPPORTED_MEDIA_TYPE, "invalido", {"codigo": "JSON_REQUERIDO"})
            return

        try:
            size = int(self.headers.get("Content-Length", "0"))
            if not 1 <= size <= 4096:
                raise ValueError("Tamaño inválido")
            solicitud = json.loads(self.rfile.read(size))
            operacion, importe, escenario = validate(solicitud)
        except (ValueError, socket.timeout):
            self.respond(HTTPStatus.BAD_REQUEST, "invalido", {"codigo": "SOLICITUD_INVALIDA"})
            return

        if escenario == "INDISPONIBLE":
            self.respond(HTTPStatus.SERVICE_UNAVAILABLE, "indisponible",
                         {"codigo": "PASARELA_NO_DISPONIBLE"})
            return

        referencia = None
        if escenario == "APROBADO":
            # Una operación repetida obtiene la misma referencia sin efectos externos.
            datos = f"{operacion}:PEN:{importe}".encode()
            referencia = "SIM-" + hashlib.sha256(datos).hexdigest()[:32]
        self.respond(HTTPStatus.OK, escenario.lower(), {
            "operacion": str(operacion),
            "importeCentavos": importe,
            "moneda": "PEN",
            "estado": escenario,
            "referencia": referencia,
        })

    def respond(self, status, outcome, payload):
        self.server.record(outcome)
        logging.log(logging.WARNING if status >= 400 or outcome == "rechazado" else logging.INFO,
                    "requestId=%s resultado=%s status=%d", self.request_id, outcome, status)
        self.send_json(status, payload)

    def send_json(self, status, payload):
        self.send_bytes(status, json.dumps(payload).encode(), "application/json")

    def send_bytes(self, status, payload, content_type):
        self.send_response(status)
        self.send_header("Content-Type", content_type)
        self.send_header("Content-Length", str(len(payload)))
        self.send_header("X-Request-ID", self.request_id)
        self.end_headers()
        self.wfile.write(payload)

    def log_message(self, *_args):
        # El acceso operativo se registra con campos controlados y sin cuerpos ni tokens.
        return


def validate(body):
    if not isinstance(body, dict) or set(body) != {"operacion", "importeCentavos", "moneda", "escenario"}:
        raise ValueError("Campos inválidos")
    importe, escenario, operacion = body["importeCentavos"], body["escenario"], body["operacion"]
    if (
        type(importe) is not int or not 1 <= importe <= MAX_AMOUNT
        or body["moneda"] != "PEN"
        or not isinstance(escenario, str) or escenario not in SCENARIOS
        or not isinstance(operacion, str)
    ):
        raise ValueError("Datos de pago inválidos")
    return uuid.UUID(operacion), importe, escenario


if __name__ == "__main__":
    handlers = [logging.StreamHandler()]
    if filename := os.environ.get("PAYMENTS_LOG_FILE"):
        handlers.append(RotatingFileHandler(filename, maxBytes=5_000_000, backupCount=3))
    logging.basicConfig(level=logging.INFO, format="%(asctime)s %(levelname)s %(message)s",
                        handlers=handlers)
    token = os.environ.get("PAYMENTS_INTERNAL_TOKEN", "")
    if len(token) < 32:
        raise SystemExit("Define PAYMENTS_INTERNAL_TOKEN con al menos 32 caracteres")
    with PaymentServer(("0.0.0.0", 8092), token) as server:
        logging.info("Servicio de pagos de desarrollo iniciado")
        server.serve_forever()
