# ===== ETAPA 1: BUILD =====
FROM eclipse-temurin:17-jdk-alpine AS builder

WORKDIR /app

# Copiar archivos de Maven
COPY pom.xml .
COPY mvnw .
COPY .mvn .mvn

# Descargar dependencias
RUN chmod +x mvnw \
    && ./mvnw dependency:go-offline -B

# Copiar código fuente y compilar
COPY src src
RUN ./mvnw clean package -DskipTests

# ===== ETAPA 2: RUNTIME (JRE, usuario sin privilegios) =====
FROM eclipse-temurin:17-jre-alpine

LABEL maintainer="adrianbastaloguzzo@gmail.com"
LABEL version="1.0.0"
LABEL description="Sintaxis Phone Store API"

# Usuario sin privilegios con UID/GID 1000 para que el bind mount ./uploads
# del host sea escribible (ver docker-compose.yml). Ajustar el dueño del
# directorio en el host: sudo chown -R 1000:1000 uploads
RUN addgroup -S -g 1000 app \
    && adduser -S -D -H -u 1000 -G app app \
    && mkdir -p /app/uploads \
    && chown -R app:app /app

WORKDIR /app

# Copiar el JAR desde la etapa de construcción con el dueño correcto
COPY --from=builder --chown=app:app /app/target/sintaxis-0.0.1-SNAPSHOT.jar app.jar

USER app

EXPOSE 8080

# Liveness liviana sin dependencias extra: la raíz es pública y no depende de la DB.
HEALTHCHECK --interval=30s --timeout=5s --start-period=40s --retries=3 \
    CMD wget -qO- http://localhost:8080/ > /dev/null 2>&1 || exit 1

ENTRYPOINT ["java", "-Dfile.encoding=UTF-8", "-jar", "app.jar"]
