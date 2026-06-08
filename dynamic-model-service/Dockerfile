# ══════════════════════════════════════════════════════════════════════════════
# dynamic-model-service — Dockerfile multistage
#
# Contexto de build: RAÍZ del proyecto (no dynamic-model-service/).
# El pom.xml raíz es necesario para que Maven resuelva el POM padre del módulo.
#
#   docker build -f dynamic-model-service/Dockerfile -t cms-dynamic-model-service .
#   docker compose up -d dynamic-model-service   ← modo habitual
# ══════════════════════════════════════════════════════════════════════════════

# ── Stage 1: Build ────────────────────────────────────────────────────────────
FROM maven:3.9-eclipse-temurin-21-alpine AS builder
WORKDIR /workspace

# 1. Instalar POM padre en caché local de Maven.
#    --mount=type=cache: BuildKit monta un volumen persistente en /root/.m2 que
#    sobrevive entre builds (las descargas de Maven se acumulan en el host).
#    -N: non-recursive, no resuelve módulos hijos.
COPY pom.xml ./
RUN --mount=type=cache,target=/root/.m2 \
    mvn install -N --no-transfer-progress -q

# 2. Pre-descargar dependencias del módulo (solo scope compile + runtime).
#    -DincludeScope=runtime excluye las dependencias de test (Testcontainers, etc.)
#    que no se necesitan en el JAR de producción ni en mvn package -DskipTests.
#    -f evita activar el reactor Maven (no busca user-service/ ni api-gateway/).
COPY dynamic-model-service/pom.xml dynamic-model-service/
RUN --mount=type=cache,target=/root/.m2 \
    mvn dependency:resolve --no-transfer-progress -f dynamic-model-service/pom.xml \
    -DincludeScope=runtime -q

# 3. Compilar y empaquetar. Solo se invalida cuando cambia el código fuente.
COPY dynamic-model-service/src dynamic-model-service/src
RUN --mount=type=cache,target=/root/.m2 \
    mvn package --no-transfer-progress -f dynamic-model-service/pom.xml -DskipTests -q

# ── Stage 2: Runtime ──────────────────────────────────────────────────────────
FROM eclipse-temurin:21-jre-alpine AS runtime

RUN apk add --no-cache curl

# Principio de mínimo privilegio
RUN addgroup -S cms && adduser -S cms -G cms
WORKDIR /app

COPY --from=builder /workspace/dynamic-model-service/target/*.jar app.jar
RUN chown cms:cms app.jar

USER cms

EXPOSE 8080

ENTRYPOINT ["java", \
  "-XX:+UseContainerSupport", \
  "-XX:MaxRAMPercentage=75.0", \
  "-Djava.security.egd=file:/dev/./urandom", \
  "-jar", "app.jar"]
