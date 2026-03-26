# Arquitectura de Coreografía basada en Eventos (Choreography-Based Saga)

Guía de referencia para replicar este patrón en otros proyectos.

---

## 1. Concepto General

En el patrón **Choreography Saga**, **no existe un orquestador central**. Cada microservicio:

1. **Escucha** eventos de Kafka en topics específicos.
2. **Ejecuta** su lógica de negocio.
3. **Publica** un nuevo evento al siguiente topic de la cadena (éxito o fallo).

El flujo se propaga como una cadena de reacciones: cada servicio reacciona al evento del anterior.

```
┌──────────┐  order-created   ┌──────────────┐  inventory-reserved  ┌────────────┐  payment-processed  ┌─────────────────┐  notification-sent  ┌──────────┐
│ ms-order │ ──────────────►  │ ms-inventory │ ────────────────────► │ ms-payment │ ──────────────────► │ ms-notification │ ───────────────────► │ ms-order │
│(PENDING) │                  │              │                      │            │                     │                 │                     │(COMPLETED)│
└──────────┘                  └──────────────┘                      └────────────┘                     └─────────────────┘                     └───────────┘
```

---

## 2. Topics de Kafka

| Topic                  | Publicado por        | Consumido por                    | Descripción                              |
|------------------------|----------------------|----------------------------------|------------------------------------------|
| `order-created`        | `ms-order`           | `ms-inventory`                   | Orden creada, solicitar reserva de stock  |
| `inventory-reserved`   | `ms-inventory`       | `ms-payment`                     | Stock reservado, proceder con pago        |
| `inventory-failed`     | `ms-inventory`       | `ms-order`                       | Stock insuficiente, cancelar orden        |
| `payment-processed`    | `ms-payment`         | `ms-notification`                | Pago exitoso, enviar notificación         |
| `payment-failed`       | `ms-payment`         | `ms-order`, `ms-inventory`       | Pago falló, cancelar orden y rollback stock |
| `notification-sent`    | `ms-notification`    | `ms-order`                       | Notificación enviada, marcar como COMPLETED |

---

## 3. Flujo Exitoso (Happy Path)

```mermaid
sequenceDiagram
    participant Client
    participant Order as ms-order
    participant Inventory as ms-inventory
    participant Payment as ms-payment
    participant Notification as ms-notification

    Client->>Order: POST /orders (REST)
    Order->>Order: Guardar orden (PENDING)
    Order-->>Inventory: Kafka: order-created
    Inventory->>Inventory: Reservar stock
    Inventory-->>Payment: Kafka: inventory-reserved
    Payment->>Payment: Procesar pago
    Payment-->>Notification: Kafka: payment-processed
    Notification->>Notification: Enviar notificación
    Notification-->>Order: Kafka: notification-sent
    Order->>Order: Actualizar estado → COMPLETED
```

## 4. Flujos de Compensación (Rollback)

### 4.1 Fallo en Inventario
```
ms-inventory publica → inventory-failed
ms-order escucha    → actualiza orden a CANCELLED
```
No hay compensaciones adicionales porque ningún paso posterior se ejecutó.

### 4.2 Fallo en Pago
```
ms-payment publica  → payment-failed
ms-order escucha    → actualiza orden a CANCELLED
ms-inventory escucha → rollback del stock (devuelve la cantidad reservada)
```

### 4.3 Fallo en Notificación
`ms-notification` implementa **reintentos internos** (hasta 3 intentos). Si todos fallan, el flujo se detiene sin compensación adicional (la notificación es el último paso).

---

## 5. Evento Compartido: `OrderEvent`

Todos los microservicios manejan la **misma estructura de evento**, cada uno con su propia copia de la clase en su paquete `event`:

```java
public class OrderEvent {
    private Long orderId;
    private Long productId;
    private Integer quantity;
    private Boolean paymentFlag;      // Simula éxito/fallo de pago
    private Boolean notificationFlag; // Simula éxito/fallo de notificación
    private Integer retryCount;       // Controla reintentos de notificación
    private String status;            // PENDING, COMPLETED, CANCELLED, REJECTED
}
```

> [!IMPORTANT]
> Cada microservicio tiene **su propia copia** de `OrderEvent` en su paquete `event`. No comparten una librería común. Esto mantiene el desacoplamiento total entre servicios.

---

## 6. Estructura de Carpetas por Microservicio

### 6.1 `ms-order` — El único con `controller/`

```
ms-order/src/main/java/com/umg/ms_order/
├── controller/
│   └── OrderController.java      ← Endpoint REST (POST /orders)
├── event/
│   ├── OrderEvent.java           ← DTO del evento
│   └── OrderEventListener.java   ← Escucha: inventory-failed, payment-failed, notification-sent
├── model/
│   └── Order.java                ← Entidad JPA
├── repository/
│   └── OrderRepository.java      ← JPA Repository
├── service/
│   └── OrderService.java         ← Lógica: crear orden + publicar evento + actualizar estado
└── MsOrderApplication.java
```

**¿Por qué solo `ms-order` tiene controller?**
Porque es el **punto de entrada** del sistema. El cliente interactúa únicamente con este servicio vía REST. Los demás servicios son **puramente reactivos**: solo responden a eventos de Kafka.

### 6.2 `ms-inventory` — Sin controller

```
ms-inventory/src/main/java/com/umg/ms_inventory/
├── event/
│   ├── OrderEvent.java              ← DTO del evento (copia local)
│   └── InventoryEventListener.java  ← Escucha: order-created, payment-failed
├── model/
│   └── Product.java                 ← Entidad JPA
├── repository/
│   └── ProductRepository.java       ← JPA Repository
├── service/
│   └── InventoryService.java        ← Lógica: reservar stock + rollback
└── MsInventoryApplication.java
```

### 6.3 `ms-payment` — Sin controller

```
ms-payment/src/main/java/com/umg/ms_payment/
├── event/
│   ├── OrderEvent.java             ← DTO del evento (copia local)
│   └── PaymentEventListener.java   ← Escucha: inventory-reserved
├── model/
│   └── Payment.java                ← Entidad JPA
├── repository/
│   └── PaymentRepository.java      ← JPA Repository
├── service/
│   └── PaymentService.java         ← Lógica: procesar pago
└── MsPaymentApplication.java
```

### 6.4 `ms-notification` — Sin controller

```
ms-notification/src/main/java/com/umg/ms_notification/
├── event/
│   ├── OrderEvent.java                 ← DTO del evento (copia local)
│   └── NotificationEventListener.java  ← Escucha: payment-processed
├── model/
│   └── Notification.java               ← Entidad JPA
├── repository/
│   └── NotificationRepository.java     ← JPA Repository (con findByOrderId)
├── service/
│   └── NotificationService.java        ← Lógica: enviar notificación + reintentos
└── MsNotificationApplication.java
```

---

## 7. Roles de cada Capa

| Capa           | Responsabilidad                                                                 |
|----------------|---------------------------------------------------------------------------------|
| `controller/`  | **Solo en ms-order.** Recibe la petición REST del cliente y delega al service.   |
| `event/`       | Contiene el DTO `OrderEvent` y el `*EventListener` que escucha topics de Kafka.  |
| `service/`     | Lógica de negocio. Usa el repository para persistir y `KafkaTemplate` para publicar eventos. |
| `model/`       | Entidad JPA (`@Entity`) mapeada a una tabla de PostgreSQL.                       |
| `repository/`  | Interfaz `JpaRepository` para operaciones CRUD.                                  |

---

## 8. Configuración de Kafka (`application.properties`)

Cada microservicio tiene la **misma estructura de configuración**, cambiando solo:
- `server.port` (8081, 8082, 8083, 8084)
- `spring.application.name`
- `spring.kafka.consumer.group-id` (un group-id único por MS)
- `spring.json.value.default.type` (apunta a su propia clase `OrderEvent`)

```properties
# Puertos
server.port=808X

# Base de datos compartida (PostgreSQL)
spring.datasource.url=jdbc:postgresql://postgres:5432/sagadb
spring.datasource.username=user
spring.datasource.password=password
spring.jpa.hibernate.ddl-auto=update

# Kafka Consumer
spring.kafka.bootstrap-servers=kafka:9092
spring.kafka.consumer.group-id=<nombre-del-ms>-group
spring.kafka.consumer.auto-offset-reset=earliest
spring.kafka.consumer.key-deserializer=org.apache.kafka.common.serialization.StringDeserializer
spring.kafka.consumer.value-deserializer=org.springframework.kafka.support.serializer.JsonDeserializer
spring.kafka.consumer.properties.spring.json.trusted.packages=*
spring.kafka.consumer.properties.spring.json.value.default.type=com.umg.<paquete>.event.OrderEvent
spring.kafka.consumer.properties.spring.json.use.type.headers=false

# Kafka Producer
spring.kafka.producer.key-serializer=org.apache.kafka.common.serialization.StringSerializer
spring.kafka.producer.value-serializer=org.springframework.kafka.support.serializer.JsonSerializer
```

> [!TIP]
> La propiedad `spring.json.use.type.headers=false` es clave: evita que Kafka intente deserializar usando headers de tipo Java, lo cual fallaría porque cada MS tiene su propia clase `OrderEvent` en paquetes distintos.

---

## 9. Infraestructura (Docker Compose)

| Servicio    | Imagen                        | Puerto  | Rol                              |
|-------------|-------------------------------|---------|----------------------------------|
| `postgres`  | `postgres:15`                 | 5432    | Base de datos compartida         |
| `kafka`     | `apache/kafka:3.7.0`          | 9092/9094 | Broker de eventos (KRaft mode) |
| `kafka-ui`  | `provectuslabs/kafka-ui`      | 8089    | UI para monitorear topics        |
| `ms-order`  | Build local `./ms-order`      | 8081    | Microservicio de órdenes         |
| `ms-inventory` | Build local `./ms-inventory` | 8082  | Microservicio de inventario      |
| `ms-payment`   | Build local `./ms-payment`   | 8083  | Microservicio de pagos           |
| `ms-notification` | Build local `./ms-notification` | 8084 | Microservicio de notificaciones |

Todos los servicios están en la red `saga-network` y comparten la misma base de datos `sagadb`.

---

## 10. Guía para Replicar en Otros Proyectos

### Paso 1: Definir los Microservicios y sus Eventos
- Identifica qué servicios participan en la saga.
- Define los **topics de Kafka** (nombre del evento) que conectan cada paso.
- Solo el servicio que recibe la petición del cliente necesita un `controller/`.

### Paso 2: Crear la Estructura de Carpetas
Para **el microservicio de entrada** (equivalente a `ms-order`):
```
├── controller/      ← REST endpoint
├── event/           ← OrderEvent + EventListener
├── model/           ← Entidad JPA
├── repository/      ← JpaRepository
├── service/         ← Lógica + KafkaTemplate
```

Para **los microservicios reactivos** (sin controller):
```
├── event/           ← OrderEvent (copia) + EventListener
├── model/           ← Entidad JPA
├── repository/      ← JpaRepository
├── service/         ← Lógica + KafkaTemplate
```

### Paso 3: Implementar el EventListener
Cada listener sigue este patrón:

```java
@Component
@RequiredArgsConstructor
@Slf4j
public class MiEventListener {
    private final MiService miService;

    @KafkaListener(topics = "topic-que-escucho", groupId = "mi-group")
    public void handleEvento(OrderEvent event) {
        log.info("Received {} for order: {}", "topic-que-escucho", event.getOrderId());
        miService.procesarEvento(event);
    }
}
```

### Paso 4: Implementar el Service
El service siempre sigue este flujo:
1. Ejecutar lógica de negocio.
2. Persistir en base de datos.
3. Publicar evento al siguiente topic con `kafkaTemplate.send("siguiente-topic", event)`.

```java
@Service
@RequiredArgsConstructor
@Slf4j
public class MiService {
    private final MiRepository miRepository;
    private final KafkaTemplate<String, OrderEvent> kafkaTemplate;

    @Transactional
    public void procesarEvento(OrderEvent event) {
        // 1. Lógica de negocio
        // 2. Persistir resultado
        miRepository.save(entidad);
        // 3. Publicar siguiente evento
        if (exito) {
            kafkaTemplate.send("siguiente-paso-ok", event);
        } else {
            kafkaTemplate.send("siguiente-paso-failed", event);
        }
    }
}
```

### Paso 5: Configurar Kafka en `application.properties`
- Usar `JsonSerializer` / `JsonDeserializer`.
- Cada MS necesita un `group-id` único.
- Configurar `spring.json.use.type.headers=false` para desacoplar paquetes.
- Configurar `spring.json.value.default.type` apuntando a la clase local del evento.

### Paso 6: Implementar Compensaciones
- Cada MS que pueda fallar debe publicar un evento `*-failed`.
- Los MS anteriores en la cadena deben escuchar esos topics de fallo y ejecutar su rollback.

---

## 11. Resumen Visual

```
                                    ┌─────────────────────────────────────────────┐
                                    │           FLUJO DE EVENTOS KAFKA            │
                                    └─────────────────────────────────────────────┘

  ┌──────────────┐                                                          ┌──────────────┐
  │   CLIENTE    │                                                          │   CLIENTE    │
  │  POST /orders│                                                          │  (Resultado) │
  └──────┬───────┘                                                          └──────▲───────┘
         │ REST                                                                    │
         ▼                                                                         │
  ┌──────────────┐    order-created    ┌──────────────┐    inventory-reserved   ┌──────────────┐
  │              │ ──────────────────► │              │ ──────────────────────► │              │
  │   ms-order   │                     │ ms-inventory │                         │  ms-payment  │
  │  (controller │ ◄────────────────── │              │ ◄────────────────────── │              │
  │  + service)  │  inventory-failed   │              │    payment-failed       │              │
  └──────▲───────┘  payment-failed     └──────────────┘    (rollback stock)     └──────┬───────┘
         │                                                                             │
         │ notification-sent                                          payment-processed │
         │                              ┌──────────────┐                               │
         └───────────────────────────── │ms-notification│ ◄────────────────────────────┘
                                        │  (reintentos) │
                                        └──────────────┘
```
