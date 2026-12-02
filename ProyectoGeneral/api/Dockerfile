# Etapa 1: Compilación con Maven y Java 21
FROM maven:3.9-eclipse-temurin-21-alpine AS build
WORKDIR /app

COPY pom.xml .
RUN mvn dependency:go-offline -B

COPY src ./src
RUN mvn clean package -DskipTests

# Etapa 2: Imagen de ejecución con Java 21
FROM eclipse-temurin:21-jre-alpine
WORKDIR /app

# Ejecutar como usuario sin privilegios
RUN addgroup -S app && adduser -S app -G app && mkdir -p /var/log/phantom /var/lib/phantom/media && chown app:app /var/log/phantom /var/lib/phantom/media
COPY --from=build /app/target/*.jar app.jar
USER app

EXPOSE 8080

# Zona horaria de Perú para la JVM (logs y fechas)
ENTRYPOINT ["java", "-Duser.timezone=America/Lima", "-Djava.awt.headless=true", "-XX:MaxRAMPercentage=75", "-jar", "app.jar"]
