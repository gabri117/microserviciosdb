# MS Inventario - ShopFlow 🛒

**Microservicio de Inventario** | Puerto `8082` | Integrante: Galindo

Gestiona el stock de productos dentro del patrón Saga orquestado de ShopFlow.
Es llamado por el MS Pedidos (orquestador) para reservar y liberar stock.

---

## Estructura del proyecto

```
ms-inventario/
├── src/main/java/com/shopflow/inventario/
│   ├── MsInventarioApplication.java       ← Entry point
│   ├── controller/
│   │   └── InventarioController.java      ← 4 endpoints REST
│   ├── service/
│   │   └── InventarioService.java         ← Lógica de negocio
│   ├── repository/
│   │   └── InventarioRepository.java      ← JPA Repository
│   ├── entity/
│   │   └── Inventario.java                ← Tabla inventario
│   ├── dto/
│   │   └── MovimientoStockRequest.java    ← Body de reservar/liberar
│   ├── config/
│   │   └── DataLoader.java                ← Precarga 5 productos
│   └── exception/
│       ├── ProductoNotFoundException.java ← 404
│       ├── StockInsuficienteException.java← 409
│       └── GlobalExceptionHandler.java    ← Manejo global de errores
├── src/main/resources/
│   └── application.properties
├── Dockerfile
├── docker-compose.yml
└── pom.xml
```

---

## Opción A — Levantar con PostgreSQL local (recomendado para desarrollo)

### 1. Crear la base de datos en Postgres

```sql
CREATE DATABASE inventario_db;
```

### 2. Verificar application.properties

```properties
spring.datasource.url=jdbc:postgresql://localhost:5432/inventario_db
spring.datasource.username=postgres
spring.datasource.password= # cambia si tu password es diferente
```

### 3. Compilar y ejecutar

```bash
mvn clean install
mvn spring-boot:run
```

El DataLoader precargará automáticamente 5 productos al iniciar.

---

## Opción B — Levantar con Docker Compose (Postgres + App)

```bash
# Build y levantar
docker-compose up --build

# Bajar
docker-compose down

# Bajar y limpiar volumen de BD
docker-compose down -v
```

> Postgres estará en el puerto **5433** del host para no chocar con Postgres local.

---

## Opción C — Solo Docker (con Postgres local)

```bash
mvn clean package -DskipTests
docker build -t ms-inventario .
docker run -p 8082:8082 --network=host ms-inventario
```

---

## Endpoints

| Método | Endpoint                    | HTTP OK | Descripción                    |
|--------|-----------------------------|---------|--------------------------------|
| GET    | `/inventario`               | 200     | Lista todos los productos      |
| GET    | `/inventario/{idProducto}`  | 200     | Consulta un producto           |
| POST   | `/inventario/reservar`      | 200     | Resta stock (Paso 2 Saga)      |
| POST   | `/inventario/liberar`       | 200     | **Compensación Saga** (Paso 4b)|

---

## Contratos de API

### POST /inventario/reservar
```json
{
  "idProducto": 2,
  "cantidad": 3
}
```
**Errores posibles:**
- `409 CONFLICT` — Stock insuficiente
- `404 NOT FOUND` — Producto no existe

### POST /inventario/liberar ← Compensación Saga
```json
{
  "idProducto": 2,
  "cantidad": 3
}
```
Este endpoint es llamado por el orquestador cuando el MS Pagos rechaza el pago.
**Es robusto:** si se llama dos veces no lanza error.

---

## Productos precargados (DataLoader)

| ID | Nombre                        | Stock | Precio    |
|----|-------------------------------|-------|-----------|
| 1  | Laptop Dell XPS 15            | 10    | $1,499.99 |
| 2  | Mouse Logitech MX Master      | 25    | $49.99    |
| 3  | Teclado Mecánico RGB          | 15    | $89.99    |
| 4  | Monitor 4K 27 pulgadas        | 8     | $399.99   |
| 5  | Auriculares Sony WH-1000XM5   | 20    | $349.99   |

---

## Reglas de negocio

- Stock < cantidad solicitada → `409 CONFLICT` con mensaje `"Stock insuficiente"`
- Producto no existe → `404 NOT FOUND`
- `/liberar` es idempotente: no falla si se llama dos veces
- El stock nunca puede quedar negativo

---

## Pruebas rápidas con curl

```bash
# Listar todos los productos
curl http://localhost:8082/inventario

# Consultar producto ID 1
curl http://localhost:8082/inventario/1

# Reservar 2 unidades del producto 1
curl -X POST http://localhost:8082/inventario/reservar \
  -H "Content-Type: application/json" \
  -d '{"idProducto": 1, "cantidad": 2}'

# Liberar (compensación Saga) 2 unidades del producto 1
curl -X POST http://localhost:8082/inventario/liberar \
  -H "Content-Type: application/json" \
  -d '{"idProducto": 1, "cantidad": 2}'

# Forzar 409: pedir más stock del disponible
curl -X POST http://localhost:8082/inventario/reservar \
  -H "Content-Type: application/json" \
  -d '{"idProducto": 4, "cantidad": 999}'
```
