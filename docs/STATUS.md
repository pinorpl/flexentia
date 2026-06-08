# Estado del proyecto — Flexentia

> Snapshot del estado actual y backlog priorizado.  
> Última actualización: junio 2026 — v1.2

---

## Estado general

**v1.4 — rate limiting por IP en `/api/v1/auth/**` con Redis Token Bucket + auditoría OWASP completada.**

| Módulo | Estado | Tests |
|---|---|---|
| `api-gateway` | ✅ Funcional | — |
| `user-service` | ✅ Funcional | Testcontainers (Postgres) |
| `dynamic-model-service` | ✅ Funcional | 23 tests — Mockito + Testcontainers (Postgres / RabbitMQ / ES) |
| `frontend` (Next.js 15) | ✅ Funcional | — |

### Infraestructura Docker Compose

Todos los contenedores muestran `(healthy)` con `docker compose ps`:
`flexentia-postgres` · `flexentia-rabbitmq` · `flexentia-elasticsearch` · `flexentia-redis` · `flexentia-api-gateway` · `flexentia-user-service` · `flexentia-dynamic-model-service` · `flexentia-frontend`

### Últimas incorporaciones (v1.4 — junio 2026)

- **Rate limiting por IP** en `/api/v1/auth/**` — `RequestRateLimiter` de Spring Cloud Gateway con Redis Token Bucket (5 req/s sostenidos, burst de 20); respuesta 429 con `Retry-After`
- Redis 7 añadido a `docker-compose.yml` como nueva dependencia de infraestructura
- `RateLimitConfig`: `@ConditionalOnBean(ReactiveStringRedisTemplate.class)` — degradación elegante sin Redis (tests sin infraestructura siguen pasando)
- Variables: `REDIS_PASSWORD` en `.env.example`; `RATE_LIMIT_REPLENISH` / `RATE_LIMIT_BURST` configurables por entorno
- `server.forward-headers-strategy: native` para IP real de cliente detrás de proxy/ingress en AKS
- Producción en AKS: añadir rate limiting a nivel NGINX Ingress Controller como segunda capa (Opción C) — ver `DECISIONS.md`

### Últimas incorporaciones (v1.3 — junio 2026)

- **Auditoría de seguridad OWASP Top 10** — revisión SAST completa de los tres microservicios
- **Content-Security-Policy** añadida en `SecurityConfig` del Gateway (junto a X-Content-Type-Options y X-Frame-Options ya presentes)
- **Referrer-Policy: no-referrer** añadida al Gateway
- **Tests de seguridad automatizados** (20 tests en total):
  - `GatewaySecurityIT` (10 tests): JWT ausente/malformado/expirado/firma inválida → 401; rutas públicas; cabeceras HTTP
  - `UserSecurityIT` (5 tests): inyección SQL en username → 400; payload oversized → 400; leakage de credenciales → 401 genérico
  - `DynamicModelSecurityIT` (5 tests): A01 access control (401 sin auth, 403 rol USER en POST ADMIN); payload masivo → no 5xx
- Hallazgos pendientes de hardening: ver backlog

### Últimas incorporaciones (v1.2 — junio 2026)

- **Swagger UI unificado** en Gateway (`http://localhost:8080/swagger-ui.html`) — agrega specs de todos los servicios; soporte Bearer JWT para probar endpoints protegidos
- **Dead Letter Exchange** (`dynamic.dlx.exchange`) + **DLQ** (`dynamic.records.dlq`) en `dynamic-model-service`
- Retry AMQP con backoff exponencial (5 intentos, 2s inicial, ×2 hasta 16s)
- `DynamicRecordIndexer` ahora propaga excepciones (habilita el flujo DLX)
- **Tests de consistencia** (`DynamicRecordConsistencyIT`): happy path, ES temporalmente caído, DLQ

---

## Backlog priorizado

### 🔴 Alta prioridad

| Tarea | Notas |
|---|---|
| **Rate limiting capa C en AKS** | Al desplegar en producción: añadir `nginx.ingress.kubernetes.io/limit-rps: "5"` en el Ingress del gateway como segunda capa de defensa |
| **Cookie httpOnly para JWT** | Migrar de `localStorage` + cookie JS-readable a cookie `httpOnly` via Route Handler — resistencia XSS en producción |
| **GitHub Actions CI** | `mvn verify` + `npm run build` + docker build en PR — prerequisito para cualquier despliegue automatizado |

### 🟡 Media prioridad

| Tarea | Notas |
|---|---|
| **Búsqueda Elasticsearch** | Endpoint `GET /api/v1/dynamic/search?entity=X&q=texto` usando `ElasticsearchOperations` |
| **Paginación en records** | `GET /api/v1/dynamic/records/{name}?page=0&size=20&sort=createdAt,desc` |
| **`UserRegisteredEvent`** | Publicar evento desde `user-service` al registrar un usuario (RabbitMQ) |
| **Reprocesamiento de DLQ** | Endpoint o job que mueva mensajes de `dynamic.records.dlq` de vuelta al exchange principal |

### 🟢 Baja prioridad

| Tarea | Notas |
|---|---|
| **Tests E2E frontend** | Playwright para flujos críticos de auth y creación de entidades |
| **Gestión de roles** | Endpoint ADMIN para promover/degradar usuarios (actualmente todos son ADMIN por defecto) |
| **Transactional Outbox** | Reemplazar publisher best-effort por outbox table + poller/Debezium; garantía at-least-once ante fallos del broker |
| **Multi-tenancy** | Separar schemas o bases de datos por tenant si el producto escala |
