# Convenciones de código — Flexentia

> Reglas de estilo, estructura y testing que aplican a todos los módulos Java y al frontend.  
> Última actualización: junio 2026 — v1.1

---

## Java

### Principios generales

- **SOLID sin sobreingeniería**: crear una interfaz solo si tiene más de un implementador previsto o si aísla un boundary (puerto hexagonal).
- **Records para DTOs e inmutables**: `RegisterRequest`, `AuthResponse`, `JwtProperties`, `RecordCreatedEvent`, etc.
- **`@ConfigurationProperties` en lugar de `@Value`**: tipado, validado, documentado en IDE.
- **Un único constructor público por `@Component`**: Spring 6 requiere `@Autowired` explícito con múltiples constructores.
- **Imports explícitos**: nunca `import com.foo.*`.
- **Comentarios orientados al porqué**, no al qué. Sin Javadoc de relleno.
- **Lombok**: solo `@Slf4j`, `@Getter`, `@Builder`, `@RequiredArgsConstructor`. Evitar `@Data` en entidades JPA (genera `hashCode`/`equals` problemáticos con relaciones lazy).

### Estructura de paquetes (hexagonal pragmático)

```
com.flexentia.<servicio>
├── domain/          # Entidades, value objects, interfaces de puertos, excepciones
│                    # SIN dependencias de Spring ni frameworks externos
├── application/     # Casos de uso (@Service), DTOs, orquestación
│                    # Depende de domain. No depende de infrastructure.
└── infrastructure/  # Adaptadores: JPA, Web, Config, Security, Messaging, Elasticsearch
                     # Depende de domain y application.
```

### Value objects

- Inmutables (record o clase final con constructor que valida).
- Validación en el constructor; lanza excepción del dominio, nunca de infraestructura.
- `toString()` de objetos sensibles (`Password`) → `[PROTECTED]`.

---

## Tests

### Pirámide

| Tipo | Herramientas | Qué cubre |
|---|---|---|
| Unitario | JUnit 5 + Mockito (`STRICT_STUBS`) | Lógica de dominio y aplicación; un solo componente en foco |
| Integración con slice | `@DataJpaTest` + `@ImportAutoConfiguration(FlywayAutoConfiguration.class)` | Repositorios y persistencia; Flyway debe activarse explícitamente |
| Integración con contenedores | `@SpringBootTest` + Testcontainers + Awaitility | Flujos end-to-end: Postgres / RabbitMQ / Elasticsearch |
| E2E frontend | Playwright (pendiente) | Flujos críticos de auth y creación de entidades |

### Reglas Mockito

- **`STRICT_STUBS`** es el modo por defecto: stub solo lo que la ruta de ejecución del test realmente invoca. Un stub innecesario falla el test.
- No mockear lo que se puede instanciar fácilmente (value objects, DTOs).
- Usar `@SpyBean` solo para tests de integración que necesiten interceptar un bean real específico; resetear con `Mockito.reset(spy)` en `@AfterEach`.

### Testcontainers

- Los contenedores declarados `static @Container` se comparten en toda la clase (levanta una vez, no por test).
- `@ServiceConnection` en PostgreSQL evita `@DynamicPropertySource` manual.
- RabbitMQ y Elasticsearch siempre necesitan `@DynamicPropertySource` (no tienen `@ServiceConnection` en Spring Boot 3.3).
- Configurar `ES_JAVA_OPTS: -Xms256m -Xmx256m` para evitar OOM en entornos de CI.

### Convención de nombres de tests

```
<método>_<condición>_<resultado esperado>()
// Ejemplos:
handleRecordCreated_repositoryThrows_propagates()
createRecord_missingRequired_returns400()
shouldIndexRecordSuccessfullyAndBeConsistent()   // para ITs narrativos
```

---

## Frontend (Next.js / TypeScript)

- **App Router** exclusivamente; no usar Pages Router.
- **Server Components** por defecto; Client Components (`"use client"`) solo cuando se necesite estado o eventos del browser.
- **Route Handler** (`src/app/api/[...proxy]/route.ts`) como proxy hacia el gateway. Lee `API_GATEWAY_URL` en runtime (no hardcodear en `next.config.ts`).
- Tokens en `localStorage` + cookie `flexentia_token` no-httpOnly para Edge Middleware. **Pendiente**: migrar a `httpOnly`.
- TypeScript strict mode activo.
