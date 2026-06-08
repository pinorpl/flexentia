# Arquitectura — Flexentia

> Para comandos y setup: [`OPERATIONS.md`](OPERATIONS.md) · Para decisiones de diseño: [`DECISIONS.md`](DECISIONS.md) · Para estado y backlog: [`STATUS.md`](STATUS.md) · Para convenciones: [`CONVENTIONS.md`](CONVENTIONS.md) · Para patrones: [`PATTERNS.md`](PATTERNS.md)
>
> Última actualización: junio 2026 — v1.1

---

## 1. Objetivo

Flexentia extensible para **gestión de usuarios y entidades de contenido dinámicas**.

- Registro, autenticación y gestión de usuarios con JWT RS256.
- Definición de modelos de contenido personalizados en runtime (sin modificar código).
- Almacenamiento de registros dinámicos en JSONB + búsqueda full-text via Elasticsearch.
- Frontend desacoplado (Next.js 15) que consume la API del Gateway.

---

## 2. Stack tecnológico

### Backend

| Capa | Tecnología | Versión |
|---|---|---|
| Lenguaje | Java | 21 (LTS) |
| Framework base | Spring Boot | 3.3.5 |
| API Gateway | Spring Cloud Gateway (WebFlux) | 2023.0.3 |
| Persistencia | Spring Data JPA + Hibernate 6 + Flyway 10 | — |
| Mensajería | Spring AMQP (RabbitMQ) | — |
| Búsqueda | Spring Data Elasticsearch | 8.15.x |
| Seguridad | Spring Security + OAuth2 Resource Server + Nimbus JOSE | — |
| Resiliencia | Resilience4j (Circuit Breaker reactivo en Gateway) | — |
| Mapeo | MapStruct 1.6.2 + Lombok | — |
| Build | Maven multi-módulo 3.9.x | — |

### Infraestructura

| Servicio | Imagen Docker | Puerto (host) |
|---|---|---|
| PostgreSQL | `postgres:16-alpine` | 5432 |
| RabbitMQ | `rabbitmq:3-management-alpine` | 5672 / 15672 |
| Elasticsearch | `docker.elastic.co/elasticsearch/elasticsearch:8.15.3` | 9200 |

### Frontend

| Tecnología | Versión | Notas |
|---|---|---|
| Next.js | 15 | App Router, `output: "standalone"` |
| React | 19 | — |
| TypeScript | 5.x | strict mode |
| Node.js | 20 LTS | Runtime mínimo |

> **Proxy de API**: Route Handler (`src/app/api/[...proxy]/route.ts`) lee `API_GATEWAY_URL` en cada request (runtime, no build-time). Ver [`DECISIONS.md`](DECISIONS.md) para el motivo.

### Producción (target): Azure Kubernetes Service (AKS)

---

## 3. Diagrama de contenedores (C4 Level 2)

```mermaid
graph TB
    Browser["🌐 Browser\nUsuario / Administrador"]

    subgraph docker ["🐳 Docker Compose / Kubernetes"]
        Frontend["Frontend\nNext.js 15 · React 19\n:3000"]
        Gateway["API Gateway\nSpring Cloud Gateway WebFlux\n:8080\n─────────────────\nJwtAuthFilter (orden -1)\nCORS · Circuit Breaker\nEnrutamiento"]
        UserSvc["user-service\nSpring Boot 3 · Tomcat\n:8081\n─────────────────\nRegistro · Login\nJWT RS256 · BCrypt"]
        DynSvc["dynamic-model-service\nSpring Boot 3 · Tomcat\n:8082\n─────────────────\nEntidades dinámicas\nRegistros JSONB\nDLX + DLQ"]

        subgraph infra ["Infraestructura"]
            PG[("PostgreSQL 16\n:5432\nschema: user_service\nschema: dynamic_model")]
            RMQ["RabbitMQ 3\n:5672 · :15672\nexchange: dynamic.updates\ncola: dynamic.records.queue\ndlx: dynamic.dlx.exchange\ndlq: dynamic.records.dlq"]
            ES[("Elasticsearch 8.15\n:9200\níndice: dynamic_records")]
        end
    end

    Browser -->|"HTTPS :3000"| Frontend
    Frontend -->|"HTTP /api/v1/*\nRoute Handler server-side proxy"| Gateway
    Gateway -->|"/api/v1/auth/**\n+ X-User-* headers"| UserSvc
    Gateway -->|"/api/v1/dynamic/**\n+ X-User-* headers"| DynSvc
    UserSvc -->|"JDBC · schema user_service"| PG
    DynSvc  -->|"JDBC · schema dynamic_model"| PG
    DynSvc  -->|"Publica RecordCreatedEvent\nAMQP best-effort"| RMQ
    RMQ     -->|"Consume dynamic.records.queue"| DynSvc
    DynSvc  -->|"Indexa DynamicRecordDocument\nHTTP :9200"| ES
```

---

## 4. Flujo de autenticación (JWT RS256)

```mermaid
sequenceDiagram
    actor U as Usuario
    participant FE as Frontend
    participant RH as Route Handler\n/api/[...proxy]
    participant GW as API Gateway\nJwtAuthFilter
    participant US as user-service
    participant PG as PostgreSQL

    Note over U,PG: Registro / Login

    U->>FE: POST {username, email, password}
    FE->>RH: fetch /api/v1/auth/register
    RH->>GW: POST /api/v1/auth/register
    Note over GW: Ruta pública — salta validación JWT
    GW->>US: POST /api/v1/auth/register
    US->>PG: INSERT INTO user_service.users\n(password_hash=BCrypt, roles=["USER","ADMIN"])
    US->>US: JwtTokenProvider.generateToken()\nRS256 · claims: sub·username·email·roles·exp
    US-->>GW: 201 {token, tokenType, expiresIn}
    GW-->>FE: 201
    FE->>FE: localStorage + cookie flexentia_token

    Note over U,PG: Request protegido

    U->>FE: Navega /dashboard
    FE->>RH: fetch + Authorization: Bearer token
    RH->>GW: GET /api/v1/dynamic/entities + Bearer
    GW->>GW: JwtAuthFilter (orden -1)\n① ruta pública? No\n② decode() — verifica RS256 + exp\n③ ServerHttpRequestDecorator (headers mutables)\n   X-User-Id · X-Username · X-User-Email
    GW->>DynSvc: GET /api/v1/dynamic/entities + X-User-*
    DynSvc-->>FE: 200 [{id, name, ...}]
```

---

## 5. Flujo de creación de registro dinámico

```mermaid
sequenceDiagram
    participant GW as API Gateway
    participant DMS as dynamic-model-service
    participant PG as PostgreSQL
    participant RMQ as RabbitMQ
    participant IDX as DynamicRecordIndexer
    participant ES as Elasticsearch

    GW->>DMS: POST /api/v1/dynamic/records/{entityName}
    DMS->>DMS: Valida entityName + properties contra AttributeDefinitions
    DMS->>PG: INSERT dynamic_record (properties JSONB) — estado canónico
    DMS->>RMQ: Publish RecordCreatedEvent\nexchange: dynamic.updates\nrouting_key: dynamic.record.created
    DMS-->>GW: 201 {id, entityName, properties}

    Note over RMQ,ES: Indexación asíncrona (best-effort + retry + DLX)

    RMQ-->>IDX: Consume dynamic.records.queue
    alt indexado exitoso
        IDX->>ES: save(DynamicRecordDocument)
    else fallo (max 5 reintentos, backoff 2s×2 hasta 16s)
        IDX-->>RMQ: NACK requeue=false → dynamic.dlx.exchange → dynamic.records.dlq
    end
```

---

## 6. Bounded Contexts

### 6.1 Gestión de Identidad — `user-service` (:8081)

> **OpenAPI**: expone su especificación en `http://localhost:8081/v3/api-docs`. Tag: `Auth`.

```
com.flexentia.user
├── domain/     # User, Email (VO), Password (VO), UserRepository (puerto)
├── application/# AuthService: register(), login() · DTOs (records)
└── infrastructure/
    ├── config/       # SecurityConfig, JwtProperties
    ├── persistence/  # UserJpaRepository, UserRepositoryAdapter
    ├── security/     # JwtTokenProvider (Nimbus JOSE, RS256)
    └── web/          # AuthController, GlobalExceptionHandler
```

Flyway migrations: `V1__create_users_schema_and_table.sql` · `V2__add_roles_to_users.sql`

### 6.2 Modelado de Contenido Dinámico — `dynamic-model-service` (:8082)

> **OpenAPI**: expone su especificación en `http://localhost:8082/v3/api-docs`. Tags: `Entities`, `Records`.

```
com.flexentia.dynamicmodel
├── domain/     # EntityDefinition, AttributeDefinition, DynamicRecord
│               # Puertos: EntityDefinitionRepository, DynamicRecordRepository
├── application/# EntityDefinitionService, DynamicRecordService
│               # event/ RecordCreatedEvent · dto/ *Request / *Response
└── infrastructure/
    ├── config/         # SecurityConfig (JWT resource server), RabbitMQConfig
    ├── persistence/    # JPA repos + adaptadores hexagonales
    ├── messaging/      # RecordEventPublisher · DynamicRecordIndexer (@RabbitListener)
    ├── elasticsearch/  # DynamicRecordDocument · DynamicRecordElasticRepository
    └── web/            # EntityDefinitionController · DynamicRecordController
```

**DTOs clave**:
- `CreateAttributeRequest`: `attributeName` (String) · `dataType` (STRING|NUMBER|BOOLEAN|DATE) · `required` (boolean)
- `CreateRecordRequest`: `properties` (Map<String,Object>) · `coreRecordId` (UUID, opcional)
- URL de records: `POST /api/v1/dynamic/records/{entityName}` — entityName en el path

**Consistencia y tolerancia a fallos**:
- PostgreSQL es el estado canónico. Elasticsearch es proyección eventual.
- DLX configurado: tras 5 reintentos fallidos el mensaje va a `dynamic.records.dlq`.
- Tests: `DynamicRecordConsistencyIT` cubre happy path, ES temporalmente caído y DLQ.
- Ver topología AMQP completa en [`DECISIONS.md`](DECISIONS.md#topología-amqp-dynamic-model-service).

Flyway migrations: `V1__create_dynamic_model_schema.sql`

### 6.3 API Gateway — `api-gateway` (:8080)

> **Swagger UI unificado**: `http://localhost:8080/swagger-ui.html` — agrega las specs de todos los servicios downstream. Las rutas `/user-service/v3/api-docs` y `/dynamic-service/v3/api-docs` son proxiadas por el Gateway a cada servicio.

```
com.flexentia.gateway
├── config/  # JwtProperties · GatewayProperties · JwtDecoderConfig · SecurityConfig
├── filter/  # JwtAuthFilter (GlobalFilter orden -1)
└── web/     # FallbackController (/fallback/503)
```

**Comportamiento crítico de `JwtAuthFilter`**:
1. Rutas en `app.gateway.public-paths` → pasa sin validar
2. Sin `Authorization: Bearer` → 401 inmediato
3. `jwtDecoder.decode()` lanza `JwtException` → 401 (otros errores se re-lanzan con su código real)
4. JWT válido → `ServerHttpRequestDecorator` con `new HttpHeaders() + addAll()` (mutable) → añade `X-User-Id`, `X-Username`, `X-User-Email`

---

## 7. Modelo de datos

```mermaid
erDiagram
    USER {
        UUID    id            PK
        VARCHAR username      UK
        VARCHAR email         UK
        VARCHAR password_hash
        JSONB   roles
        JSONB   properties
        TIMESTAMP created_at
    }
    ENTITY_DEFINITION {
        UUID      id          PK
        VARCHAR   name        UK
        TEXT      description
        TIMESTAMP created_at
    }
    ATTRIBUTE_DEFINITION {
        UUID    id                   PK
        UUID    entity_definition_id FK
        VARCHAR attribute_name
        VARCHAR data_type
        BOOLEAN required
    }
    DYNAMIC_RECORD {
        UUID      id                   PK
        UUID      entity_definition_id FK
        UUID      core_record_id
        JSONB     properties
        TIMESTAMP created_at
    }

    ENTITY_DEFINITION ||--o{ ATTRIBUTE_DEFINITION : "define"
    ENTITY_DEFINITION ||--o{ DYNAMIC_RECORD       : "contiene"
```

Índice Elasticsearch `dynamic_records`: `id` (UUID del record en PG) · `entityName` · `coreRecordId` · `properties` (Object) · `indexedAt`.

---

## 8. Seguridad

### Claims del JWT

```json
{
  "sub":      "<UUID del usuario>",
  "username": "alice",
  "email":    "alice@cms.dev",
  "roles":    ["USER", "ADMIN"],
  "iss":      "flexentia",
  "iat":      1780080194,
  "exp":      1780083794
}
```

### Rutas públicas (sin JWT, configuradas en `app.gateway.public-paths`)

`/api/v1/auth/**` · `/actuator/health` · `/actuator/info` · `/fallback/**`

### Autorización en `dynamic-model-service`

`JwtGrantedAuthoritiesConverter`: `authoritiesClaimName("roles")` + `authorityPrefix("ROLE_")`

```
GET  /api/v1/dynamic/**  → authenticated()
POST /api/v1/dynamic/**  → hasRole("ADMIN")
```

Todos los usuarios registrados tienen `["USER","ADMIN"]` por defecto.

### OWASP

| Amenaza | Mitigación |
|---|---|
| Inyección | Parámetros JPA vinculados · validación en value objects |
| Exposición de datos | `password_hash` nunca en respuestas · `Password.toString()` = `[PROTECTED]` |
| Auth rota | BCrypt factor 10 · JWT con exp · sin estado en servidor |
| Enumeración | `InvalidCredentialsException` con mensaje genérico |
| CORS | `ALLOWED_ORIGINS` configurable · solo origen del frontend en producción |
| Secretos | Variables de entorno / Kubernetes Secrets · `.env` en `.gitignore` |

---

*Ver también:*
- [`DECISIONS.md`](DECISIONS.md) — por qué se tomaron las decisiones de diseño
- [`OPERATIONS.md`](OPERATIONS.md) — cómo levantar, comandos, smoke test, variables
- [`STATUS.md`](STATUS.md) — estado actual y backlog priorizado
- [`CONVENTIONS.md`](CONVENTIONS.md) — convenciones de código y tests
- [`PATTERNS.md`](PATTERNS.md) — catálogo de patrones implementados
