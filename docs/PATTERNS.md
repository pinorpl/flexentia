# Patrones de diseño — Flexentia

> Catálogo de todos los patrones implementados en la v1.0 del proyecto.
> Útil como referencia al extender el sistema o incorporar nuevos desarrolladores.
>
> Última actualización: mayo 2026

---

## Índice

1. [Patrones arquitecturales](#1-patrones-arquitecturales)
2. [Patrones DDD tácticos](#2-patrones-ddd-tácticos)
3. [Patrones GoF (Gang of Four)](#3-patrones-gof-gang-of-four)
4. [Patrones de integración y mensajería](#4-patrones-de-integración-y-mensajería)
5. [Patrones de seguridad](#5-patrones-de-seguridad)
6. [Patrones DevOps / Infraestructura](#6-patrones-devops--infraestructura)
7. [Patrones frontend](#7-patrones-frontend)

---

## 1. Patrones arquitecturales

### Microservices

**Descripción:** El sistema se divide en servicios independientes con responsabilidad única, desplegados como contenedores separados, que se comunican via HTTP (síncrono) o mensajes (asíncrono).

**Dónde:**
- `user-service` → identidad y autenticación
- `dynamic-model-service` → modelado de contenido dinámico
- `api-gateway` → entrada única, auth, enrutamiento

**Por qué:** Permite escalar, desplegar y evolucionar cada dominio de forma independiente. Aislamiento de fallos: un crash de `dynamic-model-service` no afecta el login.

---

### API Gateway

**Descripción:** Un único punto de entrada para todos los clientes. Centraliza autenticación, CORS, circuit breaking y enrutamiento.

**Dónde:** `api-gateway` (Spring Cloud Gateway). Todas las requests del frontend pasan por `:8080`.

**Por qué:** Los microservicios no necesitan implementar CORS ni validar JWT. El gateway actúa como fachada de toda la API.

```
Browser → :3000 (Next.js)
             └─► Route Handler proxy
                      └─► :8080 API Gateway
                               ├─► :8081 user-service
                               └─► :8082 dynamic-model-service
```

---

### Hexagonal Architecture (Ports & Adapters)

**Descripción:** Cada microservicio organiza su código en tres capas concéntricas: `domain` (núcleo puro), `application` (casos de uso) e `infrastructure` (adaptadores a frameworks externos). El dominio no depende de ningún framework.

**Dónde:** `user-service` y `dynamic-model-service`.

```
domain/          ← sin dependencias de Spring/JPA/etc.
application/     ← depende de domain, no de infrastructure
infrastructure/  ← depende de domain y application; contiene Spring beans
```

**Por qué:** El dominio es testeable sin contexto Spring. Los adaptadores (JPA, HTTP, RabbitMQ) son reemplazables sin tocar la lógica de negocio.

---

### Bounded Context (DDD)

**Descripción:** Cada microservicio es un bounded context con su propio lenguaje ubicuo, modelo de datos y esquema PostgreSQL aislado.

**Dónde:**
- `user_service` schema → solo sabe de usuarios, credenciales y roles
- `dynamic_model` schema → solo sabe de entidades dinámicas y registros

**Por qué:** Evita el modelo de datos "dios". Cada equipo/servicio puede evolucionar su schema sin coordinación.

---

### Event-Driven Architecture

**Descripción:** Los servicios se comunican de forma asíncrona mediante eventos de dominio publicados en un message broker. El productor no conoce al consumidor.

**Dónde:** `dynamic-model-service` publica `RecordCreatedEvent` en RabbitMQ; el mismo servicio tiene un consumer `DynamicRecordIndexer` que indexa en Elasticsearch.

**Por qué:** Desacopla la persistencia principal (PostgreSQL) de la indexación de búsqueda (Elasticsearch). Si Elasticsearch está caído, los registros se siguen guardando.

---

### CQRS-lite (Command Query Responsibility Segregation)

**Descripción:** Las operaciones de escritura (commands) van a PostgreSQL como fuente de verdad. Las consultas de búsqueda (queries full-text) van a Elasticsearch.

**Dónde:** `dynamic-model-service`.
- Writes: `DynamicRecordRepository` → PostgreSQL
- Search reads: `DynamicRecordElasticRepository` → Elasticsearch (pendiente de exponer endpoint)

**Por qué:** Permite optimizar cada store para su caso de uso: PostgreSQL para consistencia ACID, Elasticsearch para búsqueda full-text y agregaciones.

---

### Backend for Frontend (BFF)

**Descripción:** El frontend tiene su propio backend ligero (Route Handler de Next.js) que actúa como proxy hacia el API Gateway. El browser nunca conoce la URL interna del gateway.

**Dónde:** `frontend/src/app/api/[...proxy]/route.ts`

**Por qué:** Evita CORS. Mantiene `API_GATEWAY_URL` como variable de entorno server-side (nunca en el bundle del browser). Permite transformar respuestas del gateway antes de enviarlas al cliente en el futuro.

> **Decisión crítica:** el proxy es un Route Handler (evaluado en runtime) y NO una rewrite de `next.config.ts` (que se evalúa en build-time y bakea la URL en el bundle Docker).

---

### Circuit Breaker

**Descripción:** Si un servicio downstream falla reiteradamente, el circuit breaker "abre" y devuelve una respuesta de fallback en lugar de acumular timeouts.

**Dónde:** `api-gateway` con Resilience4j. Cada ruta tiene su propio CB:
```yaml
filters:
  - name: CircuitBreaker
    args:
      name: user-service
      fallbackUri: forward:/fallback/503
```

**Por qué:** Protege al gateway de fallos en cascada. El cliente recibe `503` rápido en lugar de esperar timeouts acumulados.

---

### Schema-per-Service

**Descripción:** En lugar de una base de datos por servicio, se usa un schema PostgreSQL por servicio dentro de la misma instancia de base de datos.

**Dónde:** `user_service` y `dynamic_model` schemas en la base `flexentia_db`.

**Por qué:** Simplifica la infraestructura local sin sacrificar el aislamiento lógico. Flyway de cada servicio gestiona solo su propio schema. En producción se puede migrar a DBs separadas sin cambiar el código.

---

## 2. Patrones DDD tácticos

### Aggregate Root

**Descripción:** Entidad raíz que controla el acceso a todas las entidades de su agregado. Garantiza invariantes del dominio.

**Dónde:** `User` en `user-service/domain/model/User.java`.
- Acceso solo a través del builder (no hay setters públicos)
- Constructor `PROTECTED` para JPA, `PRIVATE` para uso normal → solo el builder crea instancias

---

### Value Object

**Descripción:** Objetos inmutables definidos por su valor (no por identidad). Encapsulan validación y reglas del dominio en el constructor.

**Dónde:**
- `Email` → valida formato con regex. `record Email(String value)`.
- `Password` → exige ≥8 chars, ≥1 letra, ≥1 dígito. `toString()` devuelve `[PROTECTED]`.

**Por qué:** La validación vive en el dominio, no en los controllers. Un `Email` que existe ya es válido.

---

### Repository (puerto de dominio)

**Descripción:** Interfaz en el dominio que define las operaciones de persistencia necesarias, sin ninguna dependencia de JPA o Spring.

**Dónde:** `UserRepository` en `user-service/domain/repository/`.
- Método: `save(User)`, `findByUsername(String)`, `existsByEmail(String)`, etc.
- Implementación (adaptador): `UserRepositoryAdapter` en `infrastructure/persistence/`

**Por qué:** `AuthService` depende del puerto, no de Spring Data. Testeable con mocks sin base de datos.

---

### Application Service

**Descripción:** Orquesta casos de uso coordinando entidades de dominio, repositorios y servicios de infraestructura. No contiene lógica de negocio propia.

**Dónde:**
- `AuthService` → `register()`, `login()`
- `EntityService` → `createEntity()`, `addAttribute()`, `findAll()`, `findById()`
- `RecordService` → `create()`, `findByEntityName()`

---

### Domain Event

**Descripción:** Un evento que representa algo que ocurrió en el dominio. Desacopla la reacción del hecho.

**Dónde:** `RecordCreatedEvent` — publicado por `RecordEventPublisher` al crear un `DynamicRecord`. Consumido por `DynamicRecordIndexer` para indexar en Elasticsearch.

```java
record RecordCreatedEvent(
    UUID recordId,
    String entityName,
    Map<String, Object> properties,
    UUID coreRecordId
) {}
```

---

## 3. Patrones GoF (Gang of Four)

### Decorator

**Descripción:** Añade comportamiento a un objeto sin modificar su clase, envolviéndolo en otro objeto que delega.

**Dónde:** `JwtAuthFilter` en `api-gateway`.

```java
// Problema: las cabeceras Netty son read-only a orden -1
// Solución: decorator con HttpHeaders mutable
ServerHttpRequest decoratedRequest = new ServerHttpRequestDecorator(exchange.getRequest()) {
    @Override
    public HttpHeaders getHeaders() {
        return enrichedHeaders;  // nueva instancia mutable con X-User-* añadidos
    }
};
```

**Por qué:** `exchange.mutate().request(req -> req.header(...))` lanza `UnsupportedOperationException` porque las cabeceras Netty son inmutables a este nivel de la cadena. El Decorator permite intercept `getHeaders()` con una copia mutable.

---

### Builder

**Descripción:** Construye objetos complejos paso a paso. Lombok `@Builder` genera el builder automáticamente.

**Dónde:** `User`, `EntityDefinition`, `DynamicRecord` y DTOs de response.

```java
User user = User.builder()
    .username(request.username())
    .email(email.value())
    .passwordHash(encoder.encode(password.rawValue()))
    .roles(List.of("USER", "ADMIN"))   // @Builder.Default si hay valor por defecto
    .properties(new HashMap<>())
    .build();
```

> **Trampa**: con `@Builder`, los campos con valor por defecto deben marcarse con `@Builder.Default`. Sin esto, el builder ignora el valor de inicialización del campo.

---

### Adapter

**Descripción:** Convierte la interfaz de una clase en otra que el cliente espera.

**Dónde:** `UserRepositoryAdapter` — adapta el puerto `UserRepository` del dominio a `UserJpaRepository` de Spring Data.

```java
// Puerto (dominio — sin Spring)
public interface UserRepository {
    User save(User user);
    Optional<User> findByUsername(String username);
}

// Adaptador (infrastructure — con Spring Data)
@Repository
public class UserRepositoryAdapter implements UserRepository {
    private final UserJpaRepository jpaRepository;
    // ... convierte entre User (dominio) y UserJpaEntity si fuera necesario
}
```

---

### Chain of Responsibility

**Descripción:** Cada handler procesa la request o la pasa al siguiente en la cadena.

**Dónde:** Filter chain de Spring Cloud Gateway. `JwtAuthFilter` (orden -1) → filtros de ruta de Spring Cloud Gateway (orden 0..N) → downstream service.

---

### Strategy

**Descripción:** Define una familia de algoritmos, encapsula cada uno y los hace intercambiables.

**Dónde:** `PasswordEncoder` — la interfaz de Spring Security, implementada con `BCryptPasswordEncoder`. Inyectada en `AuthService` sin conocer la implementación concreta.

**Por qué:** En producción se puede cambiar el algoritmo de hash (argon2, scrypt) sin modificar `AuthService`.

---

### Factory Method

**Descripción:** Define una interfaz para crear objetos, pero deja que las subclases o métodos de configuración decidan qué clase instanciar.

**Dónde:** `JwtDecoderConfig` — bean `@Bean` que construye y configura `NimbusReactiveJwtDecoder` con la clave pública RSA cargada desde el classpath o variable de entorno.

---

### Proxy

**Descripción:** Un objeto que controla el acceso a otro objeto, interceptando las llamadas.

**Dónde:** Route Handler de Next.js (`/api/[...proxy]/route.ts`) — recibe todas las requests `POST|GET|PUT|PATCH|DELETE /api/*` del browser, las reenvía al API Gateway añadiendo el JWT, y devuelve la respuesta.

---

## 4. Patrones de integración y mensajería

### Publish-Subscribe

**Descripción:** El productor publica un mensaje a un exchange sin conocer quién lo consume. Los consumidores se suscriben a colas bindeadas al exchange.

**Dónde:**
- Exchange: `dynamic.updates` (TopicExchange durable)
- Routing key: `dynamic.record.created`
- Cola: `dynamic.records.queue` (durable)
- Producer: `RecordEventPublisher`
- Consumer: `DynamicRecordIndexer` (`@RabbitListener`)

---

### Content-Based Router

**Descripción:** Enruta mensajes/requests a distintos destinos según su contenido (path, headers, etc.).

**Dónde:** api-gateway `application.yml` — enruta por path pattern:
```yaml
- Path=/api/v1/auth/**      → user-service
- Path=/api/v1/dynamic/**   → dynamic-model-service
```

---

### Competing Consumers

**Descripción:** Múltiples consumidores leen de la misma cola para distribuir la carga.

**Dónde:** Cola `dynamic.records.queue` declarada como durable. En producción con múltiples instancias de `dynamic-model-service`, RabbitMQ distribuye los mensajes entre ellas.

---

### Best-Effort Delivery (vs Transactional Outbox)

**Descripción:** El productor publica el evento sin garantía transaccional. Si RabbitMQ no está disponible, el evento se pierde (pero el record ya fue guardado en PostgreSQL).

**Dónde:** `RecordEventPublisher` — no relanza la excepción si el publish falla.

**Cuándo migrar a Transactional Outbox:** Si la consistencia eventual no es aceptable (los registros deben aparecer en búsqueda inmediatamente o nunca). Requiere una tabla `outbox` en PostgreSQL y un proceso de relay.

---

## 5. Patrones de seguridad

### Bearer Token Authentication

**Descripción:** El cliente envía el token JWT en el header `Authorization: Bearer <token>` en cada request.

**Dónde:** Todas las requests autenticadas hacia el API Gateway.

---

### Asymmetric Key Signing (RS256)

**Descripción:** El emisor del token firma con clave privada. Los verificadores usan solo la clave pública. La clave privada nunca sale del servicio emisor.

**Dónde:**
- `user-service` firma con `private-dev.pem` (PKCS8, RSA 2048)
- `api-gateway` y `dynamic-model-service` verifican con `public-dev.pem`

**Por qué sobre HS256:** En un sistema con múltiples servicios, HS256 requeriría compartir el secreto — cualquier servicio podría emitir tokens. Con RS256 solo `user-service` puede emitir.

---

### Claims-Based Identity

**Descripción:** La identidad del usuario se transporta como claims dentro del JWT. Los downstream no necesitan consultar la base de datos para saber quién es el usuario.

**Claims del JWT:**
```json
{
  "sub":      "UUID del usuario",
  "username": "alice",
  "email":    "alice@cms.dev",
  "roles":    ["USER", "ADMIN"],
  "iss":      "flexentia",
  "iat":      1780080194,
  "exp":      1780083794
}
```

El gateway extrae claims y los propaga como headers HTTP `X-User-Id`, `X-Username`, `X-User-Email` hacia los downstream.

---

### Role-Based Access Control (RBAC)

**Descripción:** Las operaciones se autorizan según los roles del usuario, no por su identidad.

**Dónde:** `dynamic-model-service SecurityConfig`:
```java
.requestMatchers(HttpMethod.GET,  "/api/v1/dynamic/**").authenticated()
.requestMatchers(HttpMethod.POST, "/api/v1/dynamic/**").hasRole("ADMIN")
```

`JwtGrantedAuthoritiesConverter` lee el claim `roles` del JWT y añade prefijo `ROLE_`.

---

### Route Guard (frontend)

**Descripción:** Middleware que intercepta la navegación y redirige al login si el usuario no está autenticado.

**Dónde:** `frontend/src/middleware.ts` — Edge Middleware de Next.js. Lee la cookie `flexentia_token` (no-httpOnly para que el middleware del edge la pueda leer). Si no existe y la ruta es protegida → redirect `/login?next=<path>`.

---

## 6. Patrones DevOps / Infraestructura

### Multi-Stage Docker Build

**Descripción:** El Dockerfile usa múltiples stages para separar el entorno de build del entorno de runtime. La imagen final solo contiene lo necesario para ejecutar.

**Dónde:** Todos los Dockerfiles del proyecto.

```dockerfile
# Stage 1: deps (descarga de dependencias Maven/npm — cacheable)
# Stage 2: builder (compilación / npm run build)
# Stage 3: runner (solo el artefacto final + runtime mínimo)
```

**Por qué:** Imágenes más pequeñas (sin JDK, sin node_modules de dev), menor superficie de ataque, builds más rápidos por cache de capas.

---

### Health Check Pattern

**Descripción:** Cada servicio expone un endpoint de salud que Docker / Kubernetes consulta periódicamente para determinar si está listo para recibir tráfico.

**Dónde:**
- Spring services: `GET /actuator/health` (Spring Boot Actuator)
- Frontend: `node -e "require('http').get('http://localhost:3000/login', r => process.exit(r.statusCode >= 500 ? 1 : 0))"` (Node.js nativo, evita dependencia de wget/curl)

> **Trampa**: BusyBox `wget` retorna código de salida no-cero en redirects HTTP 307 → usar Node.js one-liner en la imagen `node:alpine`.

---

### Twelve-Factor App

**Descripción:** Metodología para construir aplicaciones cloud-native: configuración via env vars, logs a stdout, procesos stateless, etc.

**Dónde:** Todo el proyecto.

| Factor | Implementación |
|---|---|
| Config | Todas las variables sensibles via env vars (`.env`, docker-compose, Kubernetes Secrets) |
| Logs | Todos los servicios escriben a stdout (Spring logging, Next.js console) |
| Processes | Servicios stateless; el estado vive en PostgreSQL/RabbitMQ/Elasticsearch |
| Port binding | Cada servicio expone su puerto via `SERVER_PORT` configurable |
| Dev/prod parity | Docker Compose en dev usa las mismas imágenes que producción (AKS) |

---

## 7. Patrones frontend

### Proxy Pattern (Route Handler)

Ya documentado en [Backend for Frontend](#backend-for-frontend-bff) y [Proxy GoF](#proxy).

### Container/Presentation Component

**Descripción:** Separación entre componentes que obtienen datos (containers/pages) y componentes que los renderizan (presentación).

**Dónde:** Pages de Next.js (`dashboard/entities/page.tsx`) actúan como containers — llaman a la API y mantienen estado. Los elementos HTML internos son presentación pura.

### Session Storage Pattern

**Descripción:** El JWT se almacena en `localStorage` para persistir entre recargas y en una cookie no-httpOnly para que el Edge Middleware lo pueda leer.

**Dónde:** `frontend/src/lib/auth.ts` — `setToken()`, `getToken()`, `clearSession()`.

> **Pendiente de mejora:** migrar a cookie `httpOnly` gestionada por Route Handler para resistencia XSS. Ver próximos pasos en `ARCHITECTURE.md`.

---

## Resumen por capa

```
┌─────────────────────────────────────────────────────────┐
│  Patrones Arquitecturales                               │
│  Microservices · API Gateway · Hexagonal · BFF          │
│  Event-Driven · CQRS-lite · Circuit Breaker             │
│  Bounded Context · Schema-per-Service                   │
├─────────────────────────────────────────────────────────┤
│  DDD Tácticos                                           │
│  Aggregate Root · Value Object · Repository Port        │
│  Application Service · Domain Event                     │
├─────────────────────────────────────────────────────────┤
│  GoF                                                    │
│  Decorator · Builder · Adapter · Strategy               │
│  Factory Method · Chain of Responsibility · Proxy       │
├─────────────────────────────────────────────────────────┤
│  Integración / Mensajería                               │
│  Publish-Subscribe · Content-Based Router               │
│  Competing Consumers · Best-Effort Delivery             │
├─────────────────────────────────────────────────────────┤
│  Seguridad                                              │
│  Bearer Token · RS256 · Claims-Based Identity           │
│  RBAC · Route Guard                                     │
├─────────────────────────────────────────────────────────┤
│  DevOps / Infra                                         │
│  Multi-Stage Build · Health Check · Twelve-Factor       │
└─────────────────────────────────────────────────────────┘
```

---

*Ver también: `docs/ARCHITECTURE.md` para diagramas, decisiones técnicas y estado del proyecto.*
