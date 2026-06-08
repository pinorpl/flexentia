# ══════════════════════════════════════════════════════════════════════════════
# user-service — Dockerfile multistage
#
# Contexto de build: RAÍZ del proyecto (no user-service/).
# El pom.xml raíz es necesario para que Maven resuelva el POM padre del módulo.
#
#   docker build -f user-service/Dockerfile -t cms-user-service .
#   docker compose up -d user-service          ← usa esto en el día a día
# ══════════════════════════════════════════════════════════════════════════════

# ── Stage 1: Build ────────────────────────────────────────────────────────────
FROM maven:3.9-eclipse-temurin-21-alpine AS builder
WORKDIR /workspace

# 1. Instalar el POM padre en el repositorio Maven local del builder.
#    -N (non-recursive): solo procesa este POM, no intenta compilar los módulos hijos.
#    Beneficio: la siguiente capa descarga deps de Spring Boot sin necesitar el código fuente.
COPY pom.xml ./
RUN mvn install -N --no-transfer-progress -q

# 2. Pre-descargar dependencias antes de copiar el código fuente.
#    Docker reutiliza esta capa mientras pom.xml no cambie → rebuilds más rápidos.
#    -f en lugar de -pl: apunta directamente al POM sin activar el reactor Maven,
#    evitando que busque api-gateway/ y dynamic-model-service/ (no están en el contexto).
COPY user-service/pom.xml user-service/
RUN mvn dependency:resolve --no-transfer-progress -f user-service/pom.xml -q

# 3. Compilar y empaquetar el JAR ejecutable.
#    Solo esta capa se invalida cuando cambia el código fuente.
COPY user-service/src user-service/src
RUN mvn package --no-transfer-progress -f user-service/pom.xml -DskipTests -q

# ── Stage 2: Runtime ──────────────────────────────────────────────────────────
FROM eclipse-temurin:21-jre-alpine AS runtime

# curl para healthcheck del orquestador (docker compose / Kubernetes liveness probe)
RUN apk add --no-cache curl

# Principio de mínimo privilegio: el proceso no se ejecuta como root
RUN addgroup -S cms && adduser -S cms -G cms
WORKDIR /app

# Solo el JAR — la imagen final no contiene JDK, fuentes ni dependencias del builder
COPY --from=builder /workspace/user-service/target/*.jar app.jar
RUN chown cms:cms app.jar

USER cms

# Puerto interno del contenedor.
# En docker-compose se mapea como 8081 (host) → 8080 (contenedor) via SERVER_PORT.
EXPOSE 8080

# JVM flags orientados a contenedores:
#   UseContainerSupport  → respeta cgroup limits (CPU threads, RAM heap)
#   MaxRAMPercentage=75  → usa el 75% de la RAM asignada al contenedor
#   urandom              → evita bloqueos en /dev/random comunes en entornos cloud/CI
ENTRYPOINT ["java", \
  "-XX:+UseContainerSupport", \
  "-XX:MaxRAMPercentage=75.0", \
  "-Djava.security.egd=file:/dev/./urandom", \
  "-jar", "app.jar"]
