# Laboratorio 17 — Despliegue de Tienda UTP

La misma aplicación de la semana 16, publicada en un solo origen: Nginx sirve Angular y reenvía `/api` a Spring Boot. MySQL queda en la red interna de Compose.

El navegador entra por http://localhost:8088. No usa `ng serve` ni el puerto 8080.

## Arranque

```bash
cd "Laboratorio 17/raul_zambrano/tienda-fullstack"
cp .env.example .env
# Edite .env. JWT_SECRET_BASE64 sale de: openssl rand -base64 32
docker compose config --quiet
docker compose up -d --build
```

Cuentas del perfil `lab`: `admin` / `Admin123*` y `usuario` / `Usuario123*`. Sin ese perfil, esas cuentas no se crean.

`docker compose down -v` borra el volumen de MySQL. Para reiniciar sin perder datos use `docker compose restart`.

Reconstruir solo la interfaz, por ejemplo tras cambiar el texto de bienvenida:

```bash
docker compose build frontend
docker compose up -d frontend
```

MySQL no se reconstruye porque sus datos viven en el volumen `mysql_data`, no en la imagen del frontend.
