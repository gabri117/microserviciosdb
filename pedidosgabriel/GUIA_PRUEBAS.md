# Guía de Pruebas — MS Pedidos (Orquestador)

Documentación técnica de los escenarios de prueba para validar el flujo de orquestación Saga del microservicio `ms-pedidos` dentro del ecosistema ShopFlow.

---

## Requisitos Previos

1. Levantar los 4 microservicios del ecosistema:

| Microservicio       | Puerto | Comando sugerido                     |
|---------------------|--------|--------------------------------------|
| MS Pedidos          | 8081   | `mvn spring-boot:run` (perfil `real`) |
| MS Inventario       | 8082   | Según configuración del equipo       |
| MS Pagos            | 8083   | Según configuración del equipo       |
| MS Notificaciones   | 8084   | Según configuración del equipo       |

2. Herramienta de pruebas HTTP: **Postman**, Insomnia o cURL.
3. Acceso a la consola H2 de cada servicio para verificar persistencia.

### Consolas H2

| Servicio        | URL                              | JDBC URL                |
|-----------------|----------------------------------|-------------------------|
| MS Pedidos      | `http://localhost:8081/h2-console` | `jdbc:h2:mem:pedidosdb` |
| MS Inventario   | `http://localhost:8082/h2-console` | Consultar con el equipo |
| MS Pagos        | `http://localhost:8083/h2-console` | Consultar con el equipo |
| MS Notificaciones | `http://localhost:8084/h2-console` | Consultar con el equipo |

---

## Inventario Disponible (Datos Precargados)

| ID  | Producto                      | Stock | Precio   |
|-----|-------------------------------|-------|----------|
| 1   | Laptop Dell XPS 15            | 10    | 1499.99  |
| 2   | Mouse Logitech MX Master      | 25    | 49.99    |
| 3   | Teclado Mecanico RGB          | 15    | 89.99    |
| 4   | Monitor 4K 27 pulgadas        | 8     | 399.99   |
| 5   | Auriculares Sony WH-1000XM5   | 20    | 349.99   |

---

## Escenario 1: Flujo Exitoso (Happy Path)

Validar que el flujo completo de orquestación funciona correctamente: reserva de stock, procesamiento de pago y registro de notificación.

### Request

```
POST http://localhost:8081/pedidos
Content-Type: application/json
```

```json
{
  "idProducto": 4,
  "producto": "Monitor 4K 27 pulgadas",
  "cantidad": 2,
  "precioTotal": 799.98,
  "emailCliente": "jose.comprador@shopflow.com"
}
```

### Resultado Esperado

| Aspecto             | Valor esperado                                      |
|---------------------|-----------------------------------------------------|
| HTTP Status         | `201 Created`                                       |
| Estado del pedido   | `COMPLETADO`                                        |
| Inventario (ID: 4)  | Stock reducido de 8 → 6                             |
| Tabla `pagos`       | Registro con estado `APROBADO` e `idempotency_key`  |
| Tabla `registro_notificaciones` | Registro con el mensaje de confirmación |

### Verificación SQL

```sql
-- En MS Inventario
SELECT * FROM INVENTARIO WHERE ID = 4;

-- En MS Pagos
SELECT * FROM PAGOS ORDER BY ID DESC;

-- En MS Notificaciones
SELECT * FROM REGISTRO_NOTIFICACIONES ORDER BY ID DESC;
```

> **Nota:** El MS de Pagos tiene un comportamiento aleatorio (70% aprobado / 30% rechazado). Si la primera solicitud resulta rechazada, se puede reenviar la petición con los mismos datos para obtener una aprobación.

---

## Escenario 2: Fallo en Pago — Activación de la Saga Compensatoria

Validar que, cuando el pago es rechazado, el orquestador ejecuta la transacción compensatoria devolviendo el stock reservado al MS Inventario.

### Request

```
POST http://localhost:8081/pedidos
Content-Type: application/json
```

```json
{
  "idProducto": 1,
  "producto": "Laptop Dell XPS 15",
  "cantidad": 1,
  "precioTotal": 1499.99,
  "emailCliente": "cliente.rechazado@shopflow.com"
}
```

### Resultado Esperado

| Aspecto             | Valor esperado                                               |
|---------------------|--------------------------------------------------------------|
| HTTP Status         | `402 Payment Required`                                       |
| Estado del pedido   | `CANCELADO`                                                  |
| Inventario (ID: 1)  | Stock **sin cambios** (la compensación devolvió las unidades) |
| Tabla `pagos`       | Registro con estado `RECHAZADO`                              |
| Logs del orquestador | `[SAGA - COMPENSACIÓN] Solicitando liberación de stock...`  |

### Verificación SQL

```sql
-- En MS Inventario — el stock debe mantenerse igual al valor original
SELECT * FROM INVENTARIO WHERE ID = 1;

-- En MS Pedidos — el pedido debe estar CANCELADO
SELECT * FROM PEDIDOS ORDER BY ID DESC;
```

### Secuencia interna del orquestador

1. Pedido creado como `PENDIENTE`
2. Stock reservado exitosamente (Inventario restó 1 unidad)
3. Idempotency-Key generada y persistida
4. Pago enviado → **Rechazado por el MS Pagos**
5. **Saga activada:** llamada a `POST /inventario/liberar` para devolver la unidad
6. Pedido actualizado a `CANCELADO`

> **Para forzar el rechazo:** Enviar la petición varias veces hasta que el MS Pagos devuelva un rechazo (30% de probabilidad), o ajustar temporalmente la probabilidad en el MS Pagos.

---

## Escenario 3: Fallo en Notificaciones — Resiliencia del Orquestador

Validar que si el MS de Notificaciones está caído o retorna un error, el pedido se completa exitosamente. Las notificaciones se tratan como operaciones no críticas (*fire and forget*).

### Preparación

Detener el MS de Notificaciones (cerrar el proceso en puerto 8084) antes de enviar la petición.

### Request

```
POST http://localhost:8081/pedidos
Content-Type: application/json
```

```json
{
  "idProducto": 5,
  "producto": "Auriculares Sony WH-1000XM5",
  "cantidad": 1,
  "precioTotal": 349.99,
  "emailCliente": "notificacion.fallida@shopflow.com"
}
```

### Resultado Esperado

| Aspecto             | Valor esperado                                            |
|---------------------|-----------------------------------------------------------|
| HTTP Status         | `201 Created`                                             |
| Estado del pedido   | `COMPLETADO`                                              |
| Inventario (ID: 5)  | Stock reducido correctamente                              |
| Tabla `pagos`       | Registro con estado `APROBADO`                            |
| Notificaciones      | Sin registro (servicio caído)                             |
| Logs del orquestador | `[SAGA - AVISO] El MS Notificaciones falló, pero el Pedido... seguirá su curso` |

### Justificación arquitectónica

La notificación no es una operación crítica para la integridad de la transacción. El pago ya fue procesado y el stock descontado. Cancelar una venta exitosa por una falla en el envío de un correo sería desproporcionado. El orquestador registra el evento en los logs para seguimiento.

---

## Escenario 4: Stock Insuficiente — Fallo Temprano

Validar que el orquestador detiene el flujo inmediatamente si el MS Inventario rechaza la reserva por falta de stock, sin llegar a intentar el cobro.

### Request

```
POST http://localhost:8081/pedidos
Content-Type: application/json
```

```json
{
  "idProducto": 3,
  "producto": "Teclado Mecanico RGB",
  "cantidad": 50,
  "precioTotal": 4499.50,
  "emailCliente": "stock.insuficiente@shopflow.com"
}
```

### Resultado Esperado

| Aspecto             | Valor esperado                                      |
|---------------------|-----------------------------------------------------|
| HTTP Status         | `422 Unprocessable Entity`                          |
| Estado del pedido   | `CANCELADO`                                         |
| Inventario          | Stock **sin cambios**                               |
| Tabla `pagos`       | **Sin registro** (nunca se llegó a llamar a Pagos)  |

---

## Endpoints de Consulta

### Consultar un pedido específico

```
GET http://localhost:8081/pedidos/{id}
```

Retorna `200 OK` con el detalle del pedido, o `404 Not Found` si no existe.

### Listar todos los pedidos

```
GET http://localhost:8081/pedidos
```

Retorna `200 OK` con un array de todos los pedidos registrados y sus estados finales.
