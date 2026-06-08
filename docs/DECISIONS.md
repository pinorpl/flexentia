# Decisiones técnicas — Flexentia

> Registro de decisiones de diseño y arquitectura. Cada fila responde: **qué** se eligió, **qué** se descartó, y **por qué**. Leer antes de proponer refactors o cambios de librería.
>
> Última actualización: junio 2026 — v1.1

---

## Seguridad y autenticación

| Decisión | Alternativa descartada | Motivo |
|---|---|---|
| JWT RS256 (asimétrico) | HS256 (simétrico) | El Gateway solo necesita la clave pública; la privada nunca sale de `user-service` |
| `JwtAuthFilter` GlobalFilter en Gateway (orden -1) | `oauth2ResourceServer` en cada servicio | Un único punto de validación; los servicios downstream confían en `X-User-*` headers |
| `ServerHttpRequestDecorator` para añadir headers en `JwtAuthFilter` | `exchange.mutate().request(req -> req.header(...))` | A orden -1, las cabeceras Netty son read-only (`UnsupportedOperationException`). `new HttpHeaders() + addAll()` crea una copia mutable explícita que el decorator expone via `getHeaders()` |
| `onErrorResume` type-aware en `JwtAuthFilter` | `onErrorResume` genérico (sin filtro de tipo) | Sin filtro de tipo, cualquier error downstream (403, 500) se convierte en 401, ocultando el error real. Solo `JwtException` genera 401; el resto se re-lanza para que Gateway reenvíe con su código real |
| `roles` como JSONB array en tabla `users` | Tabla separada `user_roles` con JOIN | Simplicidad en esta etapa; sin join para leer roles. Migrar a tabla relacional si se requieren roles dinámicos por tenant |
| JWT en `localStorage` + cookie no-httpOnly | Cookie `httpOnly` | Simplicidad en MVP. **Pendiente** migrar a `httpOnly` via Route Handler para resistencia XSS en producción |

---

## Persistencia

| Decisión | Alternativa descartada | Motivo |
|---|---|---|
| Un schema PostgreSQL por servicio (`user_service`, `dynamic_model`) | Una base de datos por servicio | Simplifica infraestructura local; la separación lógica es suficiente en esta etapa |
| `@JdbcTypeCode(SqlTypes.JSON)` para columnas JSONB | `hypersistence-utils` | Hibernate 6 lo soporta nativamente; sin dependencias externas |
| `properties JSONB` en `dynamic_record` | Tabla columnar por tipo de dato | Permite atributos arbitrarios sin DDL por entidad; validación de tipos en capa de aplicación (enum `DataType`) |

---

## Mensajería y consistencia

| Decisión | Alternativa descartada | Motivo |
|---|---|---|
| Publisher best-effort en `RecordEventPublisher` | Transactional Outbox | Estado canónico en PostgreSQL; la indexación ES es eventual. Simplifica implementación en esta etapa. Ver sección DLX para el mecanismo de recuperación. |
| `TypePrecedence.INFERRED` en `Jackson2JsonMessageConverter` | `TypePrecedence.TYPE_ID` (default) | Con INFERRED, el listener deserializa al tipo del parámetro (`DynamicRecordMessage`) ignorando `__TypeId__`. Desacopla el DTO del consumer del evento del dominio |
| Dead Letter Exchange + DLQ | Requeue infinito / best-effort con swallow | El indexer ahora propaga excepciones; Spring AMQP reintenta con backoff exponencial (5 intentos, 2s inicial, ×2 hasta 16s). Al agotar, `AmqpRejectAndDontRequeueException` → DLX → DLQ |
| `@ConditionalOnBean(ConnectionFactory.class)` en `RabbitTemplate` | Configuración incondicional | En tests, `RabbitAutoConfiguration` se excluye; sin esta condición el contexto falla al arrancar |
| `@ConditionalOnProperty` en `DynamicRecordIndexer` | `@ConditionalOnBean(ElasticsearchOperations.class)` | `@ConditionalOnBean` en `@Component` evalúa ANTES de que la autoconfiguración registre sus beans → siempre false. `@ConditionalOnProperty` evalúa el entorno correctamente |

### Topología AMQP (dynamic-model-service)

```
POST /records/{entityName}
        │
        ▼
   PostgreSQL  ← estado canónico (escritura síncrona)
        │
        ▼  publicación best-effort
  dynamic.updates (exchange Topic)
        │  routing key: dynamic.record.#
        ▼
  dynamic.records.queue  ──► DynamicRecordIndexer ──► Elasticsearch
        │ x-dead-letter-exchange
        ▼  (tras 5 intentos fallidos)
  dynamic.dlx.exchange ──► dynamic.records.dlq
```

**Evolución futura**: reemplazar el publisher best-effort por **Transactional Outbox**:
- Insertar evento en tabla `outbox` dentro de la misma transacción PostgreSQL
- Poller separado (o CDC con Debezium) publica a RabbitMQ
- Garantía at-least-once incluso ante fallos del broker

---

## Build y despliegue

| Decisión | Alternativa descartada | Motivo |
|---|---|---|
| `-f module/pom.xml` en Dockerfiles | `-pl module` con reactor Maven | `-pl` activa el reactor y falla si los módulos hermanos no están en el contexto del build |
| `output: "standalone"` en `next.config.ts` | `output: "export"` | Standalone incluye solo los archivos necesarios para producción; reduce tamaño de imagen. Requiere Node.js runtime (no es estático dado el Route Handler proxy) |
| **Route Handler** como proxy de API (Next.js) | `next.config.ts` rewrites | `next.config.ts` se evalúa en BUILD TIME: la URL del gateway quedaría hardcodeada en el bundle. El Route Handler lee `API_GATEWAY_URL` en cada request → configurable via Docker env vars |
| Healthcheck frontend con Node.js one-liner | `wget -qO- http://localhost:3000/` | BusyBox `wget` retorna código de salida no-cero en redirects (307). Node.js siempre disponible en la imagen; verifica el status code explícitamente |

---

## Spring y framework

| Decisión | Alternativa descartada | Motivo |
|---|---|---|
| Un único constructor público en `@Component` | Constructor package-private de test | Spring 6 requiere `@Autowired` explícito con múltiples constructores |
| `@ImportAutoConfiguration(FlywayAutoConfiguration.class)` en tests | Flyway en perfil de test | `@DataJpaTest` carga solo el slice JPA; Flyway debe activarse explícitamente para crear el schema antes de `hibernate.ddl-auto=validate` |

---

*Agregar una fila cada vez que se tome una decisión no obvia. Si una decisión queda obsoleta, tacharla y anotar qué la reemplazó.*
