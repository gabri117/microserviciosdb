# 🛍️ ShopFlow — Microservices Monorepo

> Sistema de gestión de pedidos basado en una arquitectura de **microservicios desacoplados** utilizando el patrón **Choreography Saga** con Apache Kafka y Docker.

---

## 📦 Descripción General

**ShopFlow** es un proyecto académico que simula el backend de una tienda en línea. Un cliente realiza un pedido y el sistema, de forma automática y asíncrona, coordina el inventario, el pago y las notificaciones sin un orquestador central — cada microservicio reacciona a los eventos del anterior.

---

## 🏗️ Arquitectura

El sistema sigue el patrón **Choreography-Based Saga**: los microservicios se comunican entre sí mediante **eventos en Apache Kafka**, garantizando el desacoplamiento total. Si algún paso falla, se ejecutan compensaciones automáticas (rollbacks).

```
Cliente
  │
  │ REST POST /pedidos
  ▼
┌─────────────┐  order-created   ┌────────────────┐  inventory-reserved  ┌─────────────┐
│  ms-pedidos │ ───────────────► │  ms-inventario │ ──────────────────►  │  ms-pagos   │
│  (port 8081)│                  │  (port 8082)   │                      │  (port 8083)│
└──────▲──────┘                  └────────────────┘                      └──────┬──────┘
       │ notification-sent            inventory-failed ▲          payment-failed │  payment-processed
       │                              payment-failed   │                         │
       │                                               │                         ▼
  ─────┘                                               │               ┌──────────────────┐
                                                       └────────────── │ ms-notificaciones│
                                                                       │   (port 8084)    │
                                                                       └──────────────────┘
```

### 📋 Topics de Kafka

| Topic                  | Publicado por      | Consumido por                       | Descripción                             |
|------------------------|--------------------|-------------------------------------|-----------------------------------------|
| `order-created`        | `ms-pedidos`       | `ms-inventario`                     | Orden creada → reservar stock           |
| `inventory-reserved`   | `ms-inventario`    | `ms-pagos`                          | Stock reservado → procesar pago         |
| `inventory-failed`     | `ms-inventario`    | `ms-pedidos`                        | Stock insuficiente → cancelar orden     |
| `payment-processed`    | `ms-pagos`         | `ms-notificaciones`                 | Pago exitoso → enviar notificación      |
| `payment-failed`       | `ms-pagos`         | `ms-pedidos`, `ms-inventario`       | Pago fallido → rollback de stock        |
| `notification-sent`    | `ms-notificaciones`| `ms-pedidos`                        | Notificación enviada → marcar COMPLETED |

---

## 🗂️ Estructura del Monorepo

```
microservicios/
├── 📁 pedidosgabriel/               ← ms-pedidos  (Orquestador REST, puerto 8081)
├── 📁 Venta_boletas_inventario-main/ ← ms-inventario (solo Kafka, puerto 8082)
├── 📁 ms-pagos-main/                ← ms-pagos     (solo Kafka, puerto 8083)
├── 📁 ms-notificaciones-main/       ← ms-notificaciones (solo Kafka, puerto 8084)
├── 🐳 docker-compose.yml            ← Orquestación de toda la infraestructura
├── 🗃️  init.sql                     ← Script de inicialización de la base de datos
├── 📖 CHOREOGRAPHY_ARCHITECTURE.md  ← Guía detallada del patrón de coreografía
└── 📖 DOCKER_GUIDE.md               ← Guía de dockerización del proyecto
```

---

## 🔬 Microservicios

### 🛒 ms-pedidos — `pedidosgabriel/` — Puerto `8081`

- **Rol:** Punto de entrada al sistema. Es el **único microservicio con endpoints REST**.
- **Responsabilidad:** Recibir la solicitud del cliente, persistir el pedido en estado `PENDIENTE`, y publicar el evento `order-created` en Kafka.
- **Escucha:** `inventory-failed`, `payment-failed`, `notification-sent` para actualizar el estado del pedido.
- **Base de datos:** PostgreSQL (`sagadb`)

**Endpoints:**

| Método | Endpoint         | Descripción                            |
|--------|------------------|----------------------------------------|
| `POST` | `/pedidos`       | Crea un pedido e inicia la Saga        |
| `GET`  | `/pedidos`       | Lista todos los pedidos y sus estados  |
| `GET`  | `/pedidos/{id}`  | Consulta el estado de un pedido        |

**Body de ejemplo:**
```json
{
  "idProducto": 1,
  "producto": "Laptop Gamer",
  "cantidad": 2,
  "precioTotal": 299.99,
  "emailCliente": "cliente@ejemplo.com"
}
```

---

### 📦 ms-inventario — `Venta_boletas_inventario-main/` — Puerto `8082`

- **Rol:** Gestión de stock de productos. **Sin endpoints REST expuestos externamente.**
- **Responsabilidad:** Escuchar `order-created` → reservar stock → publicar `inventory-reserved` o `inventory-failed`.
- **Compensación:** Escucha `payment-failed` → devuelve el stock reservado (rollback).

**Productos precargados (DataLoader):**

| ID | Nombre                      | Stock | Precio    |
|----|-----------------------------|-------|-----------|
| 1  | Laptop Dell XPS 15          | 10    | $1,499.99 |
| 2  | Mouse Logitech MX Master    | 25    | $49.99    |
| 3  | Teclado Mecánico RGB        | 15    | $89.99    |
| 4  | Monitor 4K 27"              | 8     | $399.99   |
| 5  | Auriculares Sony WH-1000XM5 | 20    | $349.99   |

---

### 💳 ms-pagos — `ms-pagos-main/` — Puerto `8083`

- **Rol:** Procesamiento de pagos. **Sin endpoints REST expuestos externamente.**
- **Responsabilidad:** Escuchar `inventory-reserved` → procesar el pago → publicar `payment-processed` o `payment-failed`.
- El campo `paymentFlag` en el `OrderEvent` controla si el pago se aprueba o rechaza (útil para testing).

---

### 🔔 ms-notificaciones — `ms-notificaciones-main/` — Puerto `8084`

- **Rol:** Envío de notificaciones al cliente. **Sin endpoints REST expuestos externamente.**
- **Responsabilidad:** Escuchar `payment-processed` → enviar notificación → publicar `notification-sent`.
- Implementa **reintentos automáticos** (hasta 3 intentos) en caso de fallo.

---

## ⚙️ Flujos de la Saga

### ✅ Flujo Exitoso (Happy Path)

```
Cliente → POST /pedidos → ms-pedidos (PENDIENTE)
  → [order-created] → ms-inventario (reserva stock)
  → [inventory-reserved] → ms-pagos (procesa pago)
  → [payment-processed] → ms-notificaciones (envía email)
  → [notification-sent] → ms-pedidos (COMPLETADO ✅)
```

### ❌ Fallo en Inventario

```
  → [inventory-failed] → ms-pedidos (CANCELADO ❌)
```
No se necesitan compensaciones adicionales, ningún paso posterior se ejecutó.

### ❌ Fallo en Pago (con Compensación)

```
  → [payment-failed] → ms-pedidos (CANCELADO ❌)
                     → ms-inventario (rollback stock 🔄)
```

---

## 🐳 Levantar el Proyecto con Docker

### Prerrequisitos

- 🐳 [Docker Desktop](https://www.docker.com/products/docker-desktop/) instalado y corriendo.
- ☕ Java 21+
- 🔨 Maven 3.9+

### 🚀 Iniciar todos los servicios

Desde la raíz del proyecto (`c:\bdi\microservicios`):

```bash
docker-compose up --build
```

> ⏳ La primera vez puede tardar varios minutos mientras se descargan las imágenes y se compilan los JARs.

### 🔴 Detener los servicios

```bash
# Solo detener
docker-compose down

# Detener y limpiar volúmenes (reinicia la BD)
docker-compose down -v
```

### 🌐 URLs de los Servicios

| Servicio           | URL                                  |
|--------------------|--------------------------------------|
| ms-pedidos (API)   | http://localhost:8081/pedidos        |
| ms-inventario      | http://localhost:8082 (interno)      |
| ms-pagos           | http://localhost:8083 (interno)      |
| ms-notificaciones  | http://localhost:8084 (interno)      |
| **Kafka UI**       | http://localhost:8089                |
| PostgreSQL         | `localhost:5432` / DB: `sagadb`      |

---

## 🧪 Prueba Rápida (curl)

Crear un pedido con el flujo exitoso:

```bash
curl -X POST http://localhost:8081/pedidos \
  -H "Content-Type: application/json" \
  -d "{\"idProducto\": 1, \"producto\": \"Laptop\", \"cantidad\": 1, \"precioTotal\": 299.99, \"emailCliente\": \"test@mail.com\"}"
```

Listar todos los pedidos:

```bash
curl http://localhost:8081/pedidos
```

> 💡 Para simular diferente escenarios, modifica los campos `cantidad` y `precioTotal` en el JSON. El campo `paymentFlag` en la lógica interna determina el resultado del pago.

---

## 🛠️ Stack Tecnológico

| Tecnología         | Versión   | Uso                               |
|--------------------|-----------|-----------------------------------|
| Java               | 21        | Lenguaje principal                |
| Spring Boot        | 3.x       | Framework de microservicios       |
| Apache Kafka       | 3.7.0     | Bus de eventos asíncronos         |
| PostgreSQL         | 15        | Base de datos relacional          |
| Docker / Compose   | Latest    | Contenedorización e infraestructura |
| Lombok             | Latest    | Reducción de boilerplate           |
| Spring Data JPA    | 3.x       | Persistencia de datos             |

---

## 📚 Documentación Adicional

- 📖 [`CHOREOGRAPHY_ARCHITECTURE.md`](./CHOREOGRAPHY_ARCHITECTURE.md) — Guía completa del patrón Choreography Saga, estructura de carpetas, configuración de Kafka y cómo replicar el patrón.
- 📖 [`DOCKER_GUIDE.md`](./DOCKER_GUIDE.md) — Guía de dockerización: Dockerfiles, docker-compose y buenas prácticas.

---

## 🧩 Evento Compartido: `OrderEvent`

Todos los microservicios manejan la misma estructura de datos para comunicarse:

```java
public class OrderEvent {
    private Long orderId;
    private Long productId;
    private Integer quantity;
    private Double totalPrice;
    private String emailCliente;
    private Boolean paymentFlag;       // Simula éxito/fallo de pago
    private Boolean notificationFlag;  // Simula éxito/fallo de notificación
    private Integer retryCount;        // Para reintentos de notificación
    private String status;             // PENDING | COMPLETED | CANCELLED
}
```

> ⚠️ Cada microservicio tiene su **propia copia** de `OrderEvent` en su paquete `event/`. Esto garantiza el desacoplamiento total: ningún MS depende del código de otro.

---

*Proyecto académico — ShopFlow Team* 🎓
