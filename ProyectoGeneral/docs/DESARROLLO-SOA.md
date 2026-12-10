# Phantom en desarrollo

La tienda Angular consulta la API Spring Boot a través de Nginx. La API conserva catálogo, cuentas, inventario, ventas y auditoría en PostgreSQL. La autorización de pagos se ejecuta en un servicio HTTP independiente, accesible desde la red interna de Compose. El formulario de pago admite tarjetas ficticias. El navegador envía únicamente el identificador de la tarjeta de prueba a la API.

## Arranque

Con Docker y Docker Compose v2, desde la carpeta que contiene `docker-compose.yml`:

```bash
cp .env.example .env
docker compose up -d --build --wait --wait-timeout 300
docker compose ps
```

En PowerShell usa `Copy-Item .env.example .env`. Si ya tienes un `.env`, conserva los parámetros de PostgreSQL y añade `PAYMENTS_INTERNAL_TOKEN` y `GRAFANA_PASSWORD` según el ejemplo. Deja el mismo nombre de proyecto en Compose para reutilizar el volumen de datos. Flyway aplica las migraciones pendientes, incluida V7 para la cola de correo.

| Componente | Dirección local predeterminada |
| --- | --- |
| Tienda | [localhost:4200](http://localhost:4200) |
| Swagger | [localhost:8080/swagger-ui/index.html](http://localhost:8080/swagger-ui/index.html) |
| Salud de la API | [localhost:8080/actuator/health](http://localhost:8080/actuator/health) |
| Grafana | [localhost:3000](http://localhost:3000) |
| Prometheus | [localhost:9090/targets](http://localhost:9090/targets) |
| Alertmanager | [localhost:9093](http://localhost:9093) |
| Bandeja de pruebas (Mailpit) | [localhost:8025](http://localhost:8025) |
| Adminer | [localhost:8081](http://localhost:8081) |

Grafana utiliza `GRAFANA_USER` y `GRAFANA_PASSWORD`. Los puertos publicados escuchan en la interfaz local. El navegador se comunica con la API desde el mismo origen que la tienda. La pasarela, Loki y Alloy se consultan desde la red interna.

## Prueba desde la tienda

1. Crea una cuenta o inicia sesión y agrega un producto con stock.
2. En el carrito, usa **Cargar datos de prueba** para completar el formulario con una tarjeta ficticia.
3. Prueba Visa terminada en 0002 para un rechazo, o la terminada en 0119 para la indisponibilidad. El pedido se confirma solo con una tarjeta aprobada.
4. Prueba Visa terminada en 4242 o Mastercard terminada en 4444. Verifica la referencia `SIM-…` en el pedido y busca la confirmación en la bandeja de Mailpit.

Para probar una caída real del servicio local, ejecuta `docker compose stop payments`, repite una compra de prueba y vuelve a iniciarlo con `docker compose start payments`. El mismo intento puede reenviarse tras recuperar el servicio.

## Contrato del checkout

`POST /api/v1/pagos/checkout` requiere JWT. La siguiente solicitud supone que el producto 4 cuesta S/ 14,95 y se compran dos unidades.

```json
{
  "clave": "0e1c25a7-918d-4cb4-9c58-9fd677ab7947",
  "tarjetaPrueba": "VISA_PRUEBA",
  "totalMostradoCentavos": 2990,
  "detalles": [{"productoId": 4, "cantidad": 2}]
}
```

El comprador se obtiene del JWT. Los identificadores admitidos son `VISA_PRUEBA`, `MASTERCARD_PRUEBA`, `VISA_RECHAZADA` y `VISA_INDISPONIBLE`. El campo `escenario` sigue disponible para clientes de desarrollo anteriores. Una solicitud usa uno de los dos campos. La API agrupa líneas repetidas, bloquea los productos y calcula el total de PEN con los precios de PostgreSQL. Compara ese valor con el total mostrado al usuario y, si coinciden, solicita la autorización interna. Venta, descuento de stock e idempotencia se confirman en una transacción. Un rechazo, un cambio de precio o un problema de conexión revierte esos cambios. La venta conserva el importe y la referencia de la autorización.

| HTTP | Resultado |
| --- | --- |
| 201 | Venta nueva con referencia de pago simulada |
| 200 | Reintento del mismo pedido con la misma clave y los mismos datos |
| 400 | Validación, importe inválido o stock insuficiente |
| 401 | Sesión requerida o vencida |
| 402 | Pago simulado rechazado |
| 404 | Producto inexistente, o checkout deshabilitado |
| 409 | Cambió el total, la clave corresponde a otros datos o el pedido fue anulado |
| 503 | Pasarela temporalmente indisponible |

El módulo `exception` devuelve `status`, `codigo`, `message`, `requestId` y, para validación de campos, `detalles`. El carrito conserva la clave al reintentar el mismo pedido tras una falla de conexión o una respuesta 5xx. PostgreSQL impide que la misma clave para el mismo usuario cree una segunda venta.

La venta manual se registra por el back office. El checkout bloquea la antigua ruta pública de venta directa en este entorno. Un pedido con pago simulado puede anularse desde el back office, lo que repone el stock y conserva la clave del intento para impedir que se vuelva a usar. Para ejecutar la API fuera de Compose junto con la pasarela local, configura `PAYMENTS_ENABLED=true`, `PAYMENTS_URL` y el mismo `PAYMENTS_INTERNAL_TOKEN` en ambos servicios.

## Confirmación de compra por correo

La API registra la notificación en PostgreSQL en la misma transacción que confirma la compra. El servicio `notifications` toma solo pedidos confirmados y reintenta las fallas de SMTP, con un máximo de ocho intentos. Un reenvío del checkout con la misma clave conserva una sola notificación. Si SMTP acepta un mensaje justo antes de una interrupción del trabajador, puede repetirse el envío. El mensaje usa un identificador estable para facilitar la deduplicación.

Mailpit captura los mensajes de desarrollo dirigidos al correo de la cuenta y los muestra en [localhost:8025](http://localhost:8025). Para entregar a una bandeja real, configura `SMTP_HOST`, `SMTP_PORT`, `SMTP_FROM`, `SMTP_USER`, `SMTP_PASSWORD` y `SMTP_TLS` en `.env`. Usa `starttls` o `ssl` según tu proveedor. Recrea el servicio con `docker compose up -d --no-deps --force-recreate notifications`.

## Imágenes optimizadas del catálogo

En **Back office → Productos**, abre un producto, elige **Subir imagen para optimizar** y guarda el formulario. Se aceptan JPEG y PNG de hasta 5 MB y 16 megapíxeles. La API genera variantes JPEG de 192, 384, 768 y 1200 píxeles, mantiene la proporción dentro de un fondo cuadrado y devuelve la URL para el producto.

La tienda ofrece las variantes al navegador con `srcset`, carga las imágenes del catálogo bajo demanda y prioriza la primera y la del detalle. Nginx sirve los archivos con caché de un año porque la ruta cambia al cambiar la imagen. Las URL externas siguen disponibles. Para obtener variantes y caché de Nginx, carga la imagen desde el back office.

## Diagnóstico

Si el inicio de sesión responde `403 Invalid CORS request` desde la misma dirección de la tienda, verifica que `gateway/nginx.conf` tenga `proxy_set_header Host $http_host;`. Este ajuste conserva el puerto de la tienda al reenviar la solicitud a Spring. Si corriges el archivo con Compose ya en marcha, vuelve a crear el gateway con `docker compose up -d --no-deps --force-recreate gateway`.

- Abre **Phantom | SOA desarrollo** en Grafana. Los paneles muestran disponibilidad, códigos HTTP, latencia p95, errores del checkout y resultados de la pasarela. Prometheus necesita al menos dos muestras para mostrar las tasas.
- Pega la referencia visible en el carrito en **Referencia de soporte** del tablero para localizar la solicitud en los registros de Nginx, la API y la pasarela. También puedes consultar los registros desde **Explore → Loki**.
- En **Prometheus → Targets**, confirma que `api` y `payments` estén en **UP**. En **Alertmanager** puedes consultar o silenciar alertas de desarrollo. El receptor local carece de integraciones de mensajería.
- Para aislar problemas de arranque, ejecuta `docker compose logs --tail 100 api payments notifications mailpit prometheus loki alloy grafana`.

Referencias de configuración de observabilidad [Grafana Alloy](https://grafana.com/docs/alloy/latest/reference/components/loki/) y [Prometheus](https://prometheus.io/docs/prometheus/latest/configuration/configuration/).
