# Operaciones y desarrollo local — Flexentia

> Comandos, variables de entorno, smoke test y pipeline CI/CD.  
> Última actualización: junio 2026 — v1.1

---

## Requisitos

| Herramienta | Versión mínima | Notas |
|---|---|---|
| Docker Desktop | 4.x | Incluye Docker Compose v2 |
| Java JDK | 21 | `JAVA_HOME` debe apuntar a 21, no a 24 |
| Maven | 3.9.x | Opcional: usar el wrapper del proyecto |
| Node.js | 20.x LTS | Para frontend local sin Docker |

> **macOS con Homebrew**: si tenés OpenJDK 24 como default:
> ```bash
> export JAVA_HOME=$(/usr/libexec/java_home -v 21)
> ```

---

## Levantar el stack completo

```bash
# 1. Variables de entorno (obligatorio la primera vez)
cp .env.example .env
# Editar .env: POSTGRES_PASSWORD y RABBITMQ_PASSWORD son requeridas

# 2. Build y arranque
docker compose up -d

# 3. Verificar salud (todos deben mostrar "healthy")
docker compose ps
```

---

## Documentación de la API (Swagger UI)

Con el stack levantado, la documentación interactiva está disponible en:

| URL | Descripción |
|---|---|
| **http://localhost:8080/swagger-ui.html** | **Swagger UI unificado (punto de entrada recomendado)** |
| http://localhost:8081/swagger-ui.html | Swagger UI solo del User Service |
| http://localhost:8082/swagger-ui.html | Swagger UI solo del Dynamic Model Service |

### Cómo autenticarse en Swagger UI

1. Abrí `http://localhost:8080/swagger-ui.html`
2. Seleccioná **"User Service"** en el desplegable de la esquina superior derecha
3. Ejecutá `POST /api/v1/auth/register` o `POST /api/v1/auth/login` → copiá el campo `token` de la respuesta
4. Clic en **"Authorize"** (candado en la barra superior) → pegá el token → **"Authorize"**
5. Seleccioná **"Dynamic Model Service"** en el desplegable → ahora podés probar los endpoints protegidos

---

## Puertos de los servicios

| Servicio | Puerto (host) | URL de salud |
|---|---|---|
| Frontend Next.js | 3000 | http://localhost:3000 |
| API Gateway | 8080 | http://localhost:8080/actuator/health |
| user-service | 8081 | http://localhost:8081/actuator/health |
| dynamic-model-service | 8082 | http://localhost:8082/actuator/health |
| PostgreSQL | 5432 | `psql -h localhost -U flexentia_user -d flexentia_db` |
| RabbitMQ Management | 15672 | http://localhost:15672 |
| Elasticsearch | 9200 | http://localhost:9200/_cluster/health?pretty |
| Redis | 6379 | `redis-cli -a $REDIS_PASSWORD ping` |

---

## Comandos frecuentes

```bash
# Reconstruir un servicio (el context es la RAÍZ del proyecto para los servicios Java)
docker compose build api-gateway && docker compose up -d --no-deps --force-recreate api-gateway

# Ver logs en tiempo real
docker compose logs -f dynamic-model-service

# Compilar y testear un módulo localmente (sin Docker)
JAVA_HOME=$(/usr/libexec/java_home -v 21) mvn test -f dynamic-model-service/pom.xml --no-transfer-progress

# Testear solo una clase (Testcontainers levanta sus propios contenedores)
JAVA_HOME=$(/usr/libexec/java_home -v 21) mvn test -f dynamic-model-service/pom.xml -Dtest="DynamicRecordConsistencyIT"

# Reset completo (borra volúmenes — pierde todos los datos)
docker compose down -v && docker compose up -d
```

---

## Smoke test completo

```bash
# 1. Registrar usuario
TOKEN=$(curl -s -X POST http://localhost:8080/api/v1/auth/register \
  -H "Content-Type: application/json" \
  -d '{"username":"alice","email":"alice@cms.dev","password":"Secret123!"}' | jq -r '.token')

# 2. Verificar claims del JWT (roles debe incluir ADMIN)
echo $TOKEN | cut -d'.' -f2 | base64 -d 2>/dev/null | python3 -m json.tool

# 3. Crear entidad
ENTITY_ID=$(curl -s -X POST http://localhost:8080/api/v1/dynamic/entities \
  -H "Content-Type: application/json" -H "Authorization: Bearer $TOKEN" \
  -d '{"name":"Article","description":"Artículos del blog"}' | jq -r '.id')

# 4. Agregar atributo (campos: attributeName, dataType, required)
curl -s -X POST "http://localhost:8080/api/v1/dynamic/entities/$ENTITY_ID/attributes" \
  -H "Content-Type: application/json" -H "Authorization: Bearer $TOKEN" \
  -d '{"attributeName":"title","dataType":"STRING","required":true}' | jq .

# 5. Crear registro (entityName en el PATH, datos en "properties")
RECORD_ID=$(curl -s -X POST "http://localhost:8080/api/v1/dynamic/records/Article" \
  -H "Content-Type: application/json" -H "Authorization: Bearer $TOKEN" \
  -d '{"properties":{"title":"Mi primer artículo"},"coreRecordId":null}' | jq -r '.id')

# 6. Leer registros
curl -s "http://localhost:8080/api/v1/dynamic/records/Article" \
  -H "Authorization: Bearer $TOKEN" | jq .

# 7. Verificar indexación en Elasticsearch (esperar ~1-2s)
sleep 2
curl -s "http://localhost:9200/dynamic_records/_doc/$RECORD_ID?pretty"

# 8. Verificar DLQ (debe estar vacía en condiciones normales)
# Acceder a http://localhost:15672 → colas → dynamic.records.dlq → Messages: 0
```

---

## Desarrollo frontend (local, sin Docker)

```bash
cd frontend
nvm use       # activa Node 20 desde .nvmrc
npm install
npm run dev   # → http://localhost:3000
# El Route Handler proxy apunta a API_GATEWAY_URL=http://localhost:8080 (desde .env.local)
```

---

## Variables de entorno

| Variable | Servicio | Descripción | Default (dev) |
|---|---|---|---|
| `POSTGRES_PASSWORD` | todos | Contraseña PostgreSQL | *(obligatoria)* |
| `RABBITMQ_PASSWORD` | todos | Contraseña RabbitMQ | *(obligatoria)* |
| `REDIS_PASSWORD` | api-gateway | Contraseña Redis (rate limiting) | *(obligatoria)* |
| `JWT_PRIVATE_KEY` | user-service | PEM PKCS8 clave privada RSA | *(classpath: private-dev.pem)* |
| `APP_JWT_PUBLIC_KEY` | gateway + dynamic | PEM clave pública RSA | *(classpath: public-dev.pem)* |
| `ALLOWED_ORIGINS` | api-gateway | Origen CORS | `http://localhost:3000` |
| `API_GATEWAY_URL` | frontend | URL del gateway (server-side proxy) | `http://localhost:8080` |
| `USER_SERVICE_URL` | api-gateway | URL interna user-service | `http://user-service:8080` |
| `DYNAMIC_SERVICE_URL` | api-gateway | URL interna dynamic-model-service | `http://dynamic-model-service:8080` |
| `RATE_LIMIT_REPLENISH` | api-gateway | Tokens/segundo en `/auth/**` | `5` |
| `RATE_LIMIT_BURST` | api-gateway | Burst máximo de tokens en `/auth/**` | `20` |

---

## Pipeline CI/CD

### Estado actual

CI no implementado. Ver próximos pasos en [`STATUS.md`](STATUS.md).

### Pipeline planificado (GitHub Actions)

```yaml
on: [push, pull_request]
jobs:
  build-and-test:
    - Checkout
    - Set up JDK 21
    - mvn clean verify --no-transfer-progress    # compila + tests unitarios + integración
    - SonarCloud analysis

  docker-build:
    needs: build-and-test
    - docker build cada microservicio
    - Push a container registry (solo en merge a main)

  frontend-build:
    - npm ci && npm run build    # verifica TypeScript + Next.js build
```

### Producción (AKS — planificado)

- Cada microservicio: `Deployment` con ≥2 réplicas.
- Secretos (`POSTGRES_PASSWORD`, `JWT_PRIVATE_KEY`) como `Secret` de Kubernetes.
- Ingress Controller expone el Gateway en HTTPS.
- HPA basado en CPU para `dynamic-model-service`.
- Versionado de API: prefijo `/api/v1/`. Cambios incompatibles → `/api/v2/` manteniendo v1 en deprecación.
