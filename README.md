# Flexentia — Microservicios Java + Next.js

Flexentia: plataforma de contenido headless extensible construido sobre microservicios Spring Boot, con modelo de datos dinámico (esquema fijo + JSONB), búsqueda con Elasticsearch y frontend desacoplado en Next.js.

---

## Arquitectura

```
                        ┌─────────────────────────────┐
                        │      Next.js Frontend        │
                        │        (puerto 3000)         │
                        └────────────┬────────────────┘
                                     │ /api/*
                        ┌────────────▼────────────────┐
                        │       API Gateway            │
                        │  Spring Cloud Gateway 8080   │
                        └──────┬──────────────┬───────┘
                               │              │
              ┌────────────────▼──┐     ┌─────▼──────────────────┐
              │   User Service    │     │ Dynamic Model Service   │
              │    puerto 8081    │     │      puerto 8082        │
              └────────┬──────────┘     └────┬──────────┬────────┘
                       │                     │          │
              ┌────────▼─────────────────────▼──┐  ┌───▼──────────┐
              │     PostgreSQL 16 (cms_db)       │  │Elasticsearch │
              │  schemas: user_service /         │  │   8.15       │
              │           model_service          │  └──────────────┘
              └─────────────────────────────────┘
                                 │
                        ┌────────▼────────┐
                        │    RabbitMQ 3   │
                        │  (mensajería)   │
                        └────────────────-┘
```

Arquitectura completa, decisiones de diseño y ADRs: [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md).

---

## Stack tecnológico

| Capa | Tecnología |
|---|---|
| Lenguaje | Java 21 |
| Framework | Spring Boot 3.3 / Spring Cloud 2023.0.3 |
| Gateway | Spring Cloud Gateway (reactive) |
| Persistencia | Spring Data JPA + PostgreSQL 16 + Flyway |
| Mensajería | Spring AMQP + RabbitMQ 3 |
| Búsqueda | Spring Data Elasticsearch 8.15 |
| Seguridad | Spring Security OAuth2 Resource Server (JWT) |
| Frontend | Next.js 15 + React 19 + TypeScript |
| Contenedores | Docker / Docker Compose |
| CI | GitHub Actions + SonarCloud |

---

## Requisitos previos

| Herramienta | Versión mínima |
|---|---|
| Java (JDK) | 21 (Temurin recomendado) |
| Maven | 3.9.x |
| Docker Desktop | 4.x |
| Docker Compose | v2.x (`docker compose` sin guion) |
| Node.js | 20 LTS (solo si ejecutás el frontend fuera de Docker) |

> **macOS con Homebrew:** si tenés OpenJDK 24 instalado, Maven puede tomarlo por defecto.
> Forzá Java 21 antes de ejecutar Maven:
> ```bash
> export JAVA_HOME=$(/usr/libexec/java_home -v 21)
> ```
> Recomendado: añadirlo al `.zshrc` o usar [jenv](https://www.jenv.be/).

---

## Desarrollo local

### Con Docker Compose (recomendado)

Levanta toda la infraestructura y los microservicios de una vez:

```bash
# 1. Configurar variables de entorno
cp .env.example .env
# Editar .env y asignar contraseñas — nunca subir .env a Git

# 2. Levantar todo
docker compose up -d

# 3. Verificar estado
docker compose ps
```

Todos los servicios deben estar `healthy` antes de interactuar con la API.

**Reconstruir un servicio específico:**

```bash
docker compose build user-service
docker compose up -d --no-deps user-service
```

---

### Sin Docker (ejecución manual)

Primero levantá PostgreSQL, RabbitMQ y Elasticsearch con Docker:

```bash
docker compose up -d postgres rabbitmq elasticsearch
```

Luego ejecutá cada microservicio en terminales separadas:

```bash
# Terminal 1 — API Gateway (puerto 8080)
export POSTGRES_PASSWORD=<valor_de_.env>
export RABBITMQ_PASSWORD=<valor_de_.env>
mvn spring-boot:run -pl api-gateway

# Terminal 2 — User Service (puerto 8081)
mvn spring-boot:run -pl user-service

# Terminal 3 — Dynamic Model Service (puerto 8082)
mvn spring-boot:run -pl dynamic-model-service

# Terminal 4 — Frontend (puerto 3000)
cd frontend && npm install && npm run dev
```

---

## Documentación de la API

Con el stack levantado, accedé a la documentación interactiva en:

**[http://localhost:8080/swagger-ui.html](http://localhost:8080/swagger-ui.html)** — Swagger UI unificado (Gateway)

Desde ahí podés seleccionar entre "User Service" y "Dynamic Model Service" en el desplegable, registrarte/loguearte para obtener un JWT, y probar todos los endpoints directamente desde el navegador.

Para instrucciones detalladas de uso: [docs/OPERATIONS.md](docs/OPERATIONS.md#documentación-de-la-api-swagger-ui).

---

### Endpoints disponibles

| Servicio | URL | Notas |
|---|---|---|
| Frontend | http://localhost:3000 | |
| API Gateway | http://localhost:8080 | Punto de entrada de la API |
| API Gateway health | http://localhost:8080/actuator/health | |
| User Service health | http://localhost:8081/actuator/health | directo (dev) |
| Dynamic Model health | http://localhost:8082/actuator/health | directo (dev) |
| RabbitMQ Management | http://localhost:15672 | user/pass de `.env` |
| Elasticsearch | http://localhost:9200/_cluster/health | |

---

## Ejecución de pruebas

```bash
# Todos los módulos Java (unit + integración con Testcontainers)
mvn clean verify

# Solo tests unitarios (más rápido, sin Docker)
mvn clean test

# Módulo específico
mvn clean verify -pl user-service

# Frontend
cd frontend && npm test
```

Los tests de integración usan **Testcontainers** — Docker debe estar corriendo.

---

## CI/CD

El pipeline está definido en [`.github/workflows/ci.yml`](.github/workflows/ci.yml) y se ejecuta en cada push y PR hacia `main` y `develop`.

| Job | Cuándo corre | Qué hace |
|---|---|---|
| `build-and-test` | Siempre | Compila, ejecuta todos los tests, genera reporte JaCoCo |
| `sonarcloud` | Push a `main`/`develop` | Análisis de calidad y cobertura en SonarCloud |
| `build-docker-images` | Siempre (tras build-and-test) | Construye todas las imágenes Docker |

**Configurar SonarCloud** (repositorio público = gratuito):
1. Ir a [sonarcloud.io](https://sonarcloud.io) → _Analyze new project_ → seleccionar este repo.
2. Copiar el token generado.
3. En GitHub: _Settings → Secrets and variables → Actions_, agregar:
   - `SONAR_TOKEN` → token de SonarCloud
   - `SONAR_ORGANIZATION` → slug de la organización en SonarCloud

<!-- Badge SonarCloud — reemplazar ORG y PROJECT_KEY cuando estén configurados en sonarcloud.io -->
<!-- [![Quality Gate](https://sonarcloud.io/api/project_badges/measure?project=ORG_flexentia&metric=alert_status)](https://sonarcloud.io/dashboard?id=ORG_flexentia) -->

---

## Decisiones de diseño destacadas

- **Modelo de datos híbrido**: columnas fijas para campos indexables + columna `JSONB` para atributos dinámicos por content type, sin migraciones al agregar campos nuevos.
- **Bounded contexts independientes**: `user_service` y `model_service` son schemas PostgreSQL separados, cada uno con sus propias migraciones Flyway.
- **Elasticsearch para búsqueda**: los eventos de creación/actualización de contenido se publican en RabbitMQ; un consumer actualiza el índice de Elasticsearch de forma asíncrona.

Más detalles, ADRs y trade-offs: [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md).

---

## Estructura del proyecto

```
.
├── .github/workflows/ci.yml        # Pipeline CI/CD
├── pom.xml                          # POM raíz (multi-módulo Maven)
├── docker-compose.yml               # Orquestación local completa
├── .env.example                     # Plantilla de variables de entorno
├── api-gateway/                     # Spring Cloud Gateway (puerto 8080)
├── user-service/                    # Gestión de usuarios (puerto 8081)
├── dynamic-model-service/           # Modelo dinámico + Elasticsearch (8082)
├── frontend/                        # Next.js 15 (puerto 3000)
└── docs/
    └── ARCHITECTURE.md              # Arquitectura detallada y decisiones
```

---

## Cómo contribuir

1. Hacé un fork del repositorio y creá una rama desde `develop`:
   ```bash
   git checkout -b feature/mi-feature develop
   ```
2. Leé [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) para entender las convenciones del proyecto.
3. Escribí o actualizá los tests correspondientes.
4. Verificá que todo pase antes de abrir el PR:
   ```bash
   mvn clean verify
   ```
5. Abrí un Pull Request hacia `develop` con una descripción clara del cambio.

---

## Licencia

Distribuido bajo la licencia **Apache 2.0**. Ver [`LICENSE`](LICENSE) para el texto completo.
