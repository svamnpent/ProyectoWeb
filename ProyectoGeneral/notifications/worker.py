import logging
import os
import smtplib
import ssl
import time
from email.message import EmailMessage
from email.utils import formatdate
from logging.handlers import RotatingFileHandler

import psycopg

ATTEMPT_LIMIT = 8
TLS_MODE = os.environ.get("SMTP_TLS", "none")
SMTP_HOST = os.environ.get("SMTP_HOST", "mailpit")
SMTP_PORT = int(os.environ.get("SMTP_PORT", "1025"))
SMTP_USER = os.environ.get("SMTP_USER", "")
SMTP_PASSWORD = os.environ.get("SMTP_PASSWORD", "")
SMTP_FROM = os.environ.get("SMTP_FROM", "ventas@phantom.local")


def send_receipt(venta, orden, destinatario, total, referencia):
    mensaje = EmailMessage()
    mensaje["From"] = SMTP_FROM
    mensaje["To"] = destinatario
    mensaje["Subject"] = f"Phantom · Confirmación del pedido {orden}"
    mensaje["Message-ID"] = f"<compra-{venta}-{orden}@phantom.local>"
    mensaje["Date"] = formatdate(usegmt=True)
    mensaje.set_content(
        f"Tu pedido {orden} fue confirmado.\n\n"
        f"Total: S/ {total:.2f}\n"
        f"Referencia: {referencia}\n\n"
        "Pago de prueba. Gracias por comprar en Phantom.\n"
    )
    if TLS_MODE == "ssl":
        smtp = smtplib.SMTP_SSL(SMTP_HOST, SMTP_PORT, timeout=5, context=ssl.create_default_context())
    else:
        smtp = smtplib.SMTP(SMTP_HOST, SMTP_PORT, timeout=5)
    try:
        if TLS_MODE == "starttls":
            smtp.starttls(context=ssl.create_default_context())
        if SMTP_USER:
            smtp.login(SMTP_USER, SMTP_PASSWORD)
        smtp.send_message(mensaje)
    finally:
        smtp.close()


def process_pending(connection):
    with connection.transaction():
        row = connection.execute("""
            SELECT venta_id, numero_orden, destinatario, total, referencia_pago, intentos, request_id
            FROM notificaciones_compra
            WHERE estado = 'PENDIENTE' AND siguiente_intento <= now()
            ORDER BY siguiente_intento, venta_id LIMIT 1 FOR UPDATE SKIP LOCKED
            """).fetchone()
        if row is None:
            return False

        venta, orden, destinatario, total, referencia, intentos, request_id = row
        try:
            send_receipt(venta, orden, destinatario, total, referencia)
        except (OSError, smtplib.SMTPException, ValueError) as error:
            intentos += 1
            estado = "FALLIDO" if intentos >= ATTEMPT_LIMIT else "PENDIENTE"
            demora = min(30 * 2 ** (intentos - 1), 3600)
            connection.execute("""
                UPDATE notificaciones_compra
                SET intentos = %s, estado = %s, siguiente_intento = now() + %s * interval '1 second'
                WHERE venta_id = %s
                """, (intentos, estado, demora, venta))
            logging.warning("requestId=%s venta_id=%s estado=%s intento=%s tipo=%s",
                            request_id or "-", venta, estado, intentos, type(error).__name__)
        else:
            connection.execute("""
                UPDATE notificaciones_compra SET estado = 'ENVIADO', enviado_en = now(),
                    intentos = intentos + 1 WHERE venta_id = %s
                """, (venta,))
            logging.info("requestId=%s venta_id=%s estado=ENVIADO", request_id or "-", venta)
        return True


def main():
    handlers = [logging.StreamHandler()]
    if path := os.environ.get("NOTIFICATIONS_LOG_FILE"):
        handlers.append(RotatingFileHandler(path, maxBytes=5_000_000, backupCount=3))
    logging.basicConfig(level=logging.INFO, format="%(asctime)s %(levelname)s %(message)s",
                        handlers=handlers)
    if TLS_MODE not in {"none", "starttls", "ssl"} or SMTP_USER and TLS_MODE == "none":
        raise SystemExit("Configura SMTP_TLS como starttls o ssl para SMTP autenticado")
    while True:
        try:
            with psycopg.connect(connect_timeout=5, autocommit=True) as connection:
                while True:
                    if not process_pending(connection):
                        time.sleep(2)
        except psycopg.Error as error:
            logging.warning("notificaciones_no_disponibles tipo=%s", type(error).__name__)
            time.sleep(5)


if __name__ == "__main__":
    main()
