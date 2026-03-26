# Guía de Dockerización para Proyectos de Microservicios

Documento basado en cómo se dockerizó el proyecto **Coreografía SAGA con Kafka**. Aplica estas prácticas a cualquier proyecto de microservicios con Spring Boot.

---

## Estructura del Proyecto

```
proyecto-raiz/
├── docker-compose.yml        # Orquestador de todos los servicios
├── init.sql                  # Script de inicialización de la BD
├── ms-order/
│   ├── Dockerfile
│   ├── pom.xml
│   └── src/
├── ms-inventory/
│   ├── Dockerfile
│   ├── pom.xml
│   └── src/
├── ms-payment/
│   ├── Dockerfile
│   ├── pom.xml
│   └── src/
└── ms-notification/
    ├── Dockerfile
    ├── pom.xml
    └── src/
```

> [!IMPORTANT]
> Cada microservicio vive en su propia carpeta con su propio `Dockerfile`. El `docker-compose.yml` se ubica en la raíz del proyecto y orquesta todo.

---

## Paso 1 — El Dockerfile (Multi-Stage Build)

Cada microservicio usa el **mismo Dockerfile**. Se emplea un **multi-stage build** para mantener la imagen final liviana.

```dockerfile
# === ETAPA 1: Build ===
FROM maven:3.9.6-eclipse-temurin-17 AS build
WORKDIR /app
COPY pom.xml .
COPY src ./src
RUN mvn clean package -DskipTests

# === ETAPA 2: Runtime ===
FROM eclipse-temurin:17-jre-jammy
WORKDIR /app
COPY --from=build /app/target/*.jar app.jar
ENTRYPOINT ["java", "-jar", "app.jar"]
```

### ¿Por qué Multi-Stage?

| Aspecto | Sin multi-stage | Con multi-stage |
|---|---|---|
| **Tamaño de imagen** | ~800 MB (incluye Maven y JDK) | ~300 MB (solo JRE) |
| **Seguridad** | Herramientas de compilación expuestas | Solo el runtime necesario |
| **Velocidad de despliegue** | Más lenta (imagen pesada) | Más rápida (imagen ligera) |

### Explicación línea a línea

1. `FROM maven:3.9.6-eclipse-temurin-17 AS build` — Imagen con Maven + JDK 17 para compilar.
2. `WORKDIR /app` — Directorio de trabajo dentro del contenedor.
3. `COPY pom.xml .` — Copia las dependencias (se cachea si no cambia).
4. `COPY src ./src` — Copia el código fuente.
5. `RUN mvn clean package -DskipTests` — Compila y empaqueta el JAR (sin tests para agilizar).
6. `FROM eclipse-temurin:17-jre-jammy` — Segunda etapa: solo JRE (no JDK completo).
7. `COPY --from=build /app/target/*.jar app.jar` — Copia el JAR compilado de la etapa anterior.
8. `ENTRYPOINT ["java", "-jar", "app.jar"]` — Comando para arrancar la app.

> [!TIP]
> **Buena práctica:** Agrega un `.dockerignore` en cada microservicio para evitar copiar archivos innecesarios:
> ```
> target/
> .git
> .idea
> *.iml
> .mvn
> ```

---

## Paso 2 — El `application.properties`

Cada microservicio configura Spring Boot para apuntar a los contenedores por **nombre de servicio** (DNS interno de Docker):

```properties
server.port=8081
spring.application.name=ms-order

# Base de datos — usa el nombre del servicio "postgres", NO localhost
spring.datasource.url=jdbc:postgresql://postgres:5432/sagadb
spring.datasource.username=user
spring.datasource.password=password

# Kafka — usa el nombre del servicio "kafka", NO localhost
spring.kafka.bootstrap-servers=kafka:9092
```

> [!IMPORTANT]
> **Regla clave:** Dentro de Docker, los servicios se comunican entre sí usando los **nombres de servicio** definidos en `docker-compose.yml` (ej: `postgres`, `kafka`), **no** `localhost`.

---

## Paso 3 — El `docker-compose.yml`

Este archivo define y conecta todos los contenedores.

### 3.1 Servicios de Infraestructura

#### PostgreSQL

```yaml
postgres:
  image: postgres:15
  container_name: postgres
  environment:
    POSTGRES_DB: sagadb
    POSTGRES_USER: user
    POSTGRES_PASSWORD: password
  ports:
    - "5432:5432"
  volumes:
    - ./init.sql:/docker-entrypoint-initdb.d/init.sql
```

| Concepto | Qué hace |
|---|---|
| `image` | Imagen oficial de Docker Hub |
| `environment` | Variables de entorno que configuran la BD al crear el contenedor |
| `ports` | Mapeo `host:contenedor` — permite acceso externo |
| `volumes` | Monta `init.sql` para crear tablas y datos iniciales automáticamente |

#### Apache Kafka (modo KRaft, sin Zookeeper)

```yaml
kafka:
  image: apache/kafka:3.7.0
  container_name: kafka
  ports:
    - "9092:9092"
    - "9094:9094"
  environment:
    KAFKA_NODE_ID: 1
    KAFKA_PROCESS_ROLES: broker,controller
    KAFKA_LISTENERS: PLAINTEXT://:9092,CONTROLLER://:9093,EXTERNAL://:9094
    KAFKA_ADVERTISED_LISTENERS: PLAINTEXT://kafka:9092,EXTERNAL://localhost:9094
    KAFKA_CONTROLLER_QUORUM_VOTERS: 1@kafka:9093
    KAFKA_CONTROLLER_LISTENER_NAMES: CONTROLLER
    KAFKA_LISTENER_SECURITY_PROTOCOL_MAP: PLAINTEXT:PLAINTEXT,CONTROLLER:PLAINTEXT,EXTERNAL:PLAINTEXT
    KAFKA_OFFSETS_TOPIC_REPLICATION_FACTOR: 1
    KAFKA_TRANSACTION_STATE_LOG_REPLICATION_FACTOR: 1
    KAFKA_TRANSACTION_STATE_LOG_MIN_ISR: 1
    KAFKA_GROUP_INITIAL_REBALANCE_DELAY_MS: 0
  healthcheck:
    test: ["CMD", "opt/kafka/bin/kafka-topics.sh", "--list", "--bootstrap-server", "localhost:9092"]
    interval: 10s
    timeout: 10s
    retries: 5
```

| Concepto | Qué hace |
|---|---|
| **KRaft** | Elimina la necesidad de Zookeeper (más simple) |
| **PLAINTEXT** | Listener interno (para comunicación entre contenedores) |
| **EXTERNAL** | Listener externo (para conectarse desde tu máquina, puerto 9094) |
| **healthcheck** | Docker verifica que Kafka esté listo antes de arrancar servicios dependientes |

#### Kafka UI (Monitoreo)

```yaml
kafka-ui:
  image: provectuslabs/kafka-ui:latest
  container_name: kafka-ui
  ports:
    - "8089:8080"
  environment:
    - KAFKA_CLUSTERS_0_NAME=local
    - KAFKA_CLUSTERS_0_BOOTSTRAPSERVERS=kafka:9092
  depends_on:
    kafka:
      condition: service_healthy
```

Accesible en `http://localhost:8089` para monitorear tópicos y mensajes.

### 3.2 Microservicios

Todos siguen el **mismo patrón**:

```yaml
ms-order:
  build: ./ms-order              # Ruta al Dockerfile
  container_name: ms-order
  ports:
    - "8081:8081"                 # Expone el puerto del microservicio
  environment:
    - SPRING_DATASOURCE_URL=jdbc:postgresql://postgres:5432/sagadb
    - SPRING_KAFKA_BOOTSTRAP_SERVERS=kafka:9092
  depends_on:
    - postgres
    - kafka
```

| Concepto | Qué hace |
|---|---|
| `build` | Ruta relativa a la carpeta con el `Dockerfile` |
| `environment` | **Sobreescribe** las propiedades de `application.properties` usando la convención de Spring Boot (`_` y mayúsculas) |
| `depends_on` | Asegura que la BD y Kafka arranquen **antes** que el microservicio |

> [!NOTE]
> Las variables de entorno en Docker sobreescriben las del `application.properties`. Spring Boot convierte `SPRING_DATASOURCE_URL` → `spring.datasource.url` automáticamente.

### 3.3 La Red

```yaml
networks:
  default:
    name: saga-network
```

Todos los contenedores se unen a la misma red (`saga-network`), lo que permite la comunicación por nombre de servicio.

---

## Paso 4 — El `init.sql`

Script SQL que se ejecuta automáticamente al crear el contenedor de PostgreSQL por primera vez:

```sql
CREATE TABLE IF NOT EXISTS products (
    id SERIAL PRIMARY KEY,
    name VARCHAR(255) NOT NULL,
    stock INTEGER NOT NULL
);

INSERT INTO products (name, stock)
SELECT 'Laptop', 10 WHERE NOT EXISTS (SELECT 1 FROM products WHERE name = 'Laptop');
```

> [!TIP]
> `IF NOT EXISTS` y `WHERE NOT EXISTS` hacen el script **idempotente** — se puede ejecutar múltiples veces sin crear duplicados.

---

## Paso 5 — Comandos para Levantar Todo

```bash
# Construir imágenes y levantar todos los servicios
docker compose up --build

# Levantar en segundo plano (detached)
docker compose up --build -d

# Ver logs de un servicio específico
docker compose logs -f ms-order

# Detener y eliminar contenedores
docker compose down

# Detener y eliminar contenedores + volúmenes (reset completo de BD)
docker compose down -v

# Reconstruir solo un microservicio
docker compose up --build ms-order
```

---

## Checklist para Dockerizar un Nuevo Microservicio

Sigue estos pasos para agregar Docker a cualquier microservicio Spring Boot:

- [ ] **Crear el `Dockerfile`** en la raíz del microservicio con el multi-stage build
- [ ] **Crear `.dockerignore`** para excluir `target/`, `.git`, `.idea`, etc.
- [ ] **Configurar `application.properties`** para usar nombres de servicio Docker en vez de `localhost`
- [ ] **Agregar el servicio al `docker-compose.yml`** con `build`, `ports`, `environment`, y `depends_on`
- [ ] **Configurar servicios de infraestructura** (BD, broker de mensajería, etc.) en el compose
- [ ] **Crear `init.sql`** si se necesitan datos o esquema iniciales
- [ ] **Definir una red** para que todos los servicios se comuniquen
- [ ] **Probar** con `docker compose up --build`

---

## Mapeo de Puertos del Proyecto

| Servicio | Puerto Interno | Puerto Externo (Host) |
|---|---|---|
| PostgreSQL | 5432 | 5432 |
| Kafka (interno) | 9092 | 9092 |
| Kafka (externo) | 9094 | 9094 |
| Kafka UI | 8080 | 8089 |
| ms-order | 8081 | 8081 |
| ms-inventory | 8082 | 8082 |
| ms-payment | 8083 | 8083 |
| ms-notification | 8084 | 8084 |

---

## Errores Comunes y Soluciones

| Error | Causa | Solución |
|---|---|---|
| `Connection refused` a Kafka o Postgres | El microservicio arranca antes que la infra | Verificar `depends_on` y considerar agregar `healthcheck` |
| `Unknown host "postgres"` | No están en la misma red Docker | Definir una red compartida en el compose |
| Build muy lento | Se copia `target/` o `.git` al contexto | Agregar un `.dockerignore` |
| Cambios no se reflejan | Docker cachea la imagen vieja | Usar `docker compose up --build` |
| Puerto ya en uso | Otro servicio usa el mismo puerto en tu máquina | Cambiar la parte izquierda del mapeo (ej: `"5433:5432"`) |
