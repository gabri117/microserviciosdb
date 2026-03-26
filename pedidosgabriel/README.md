# 🛍️ ShopFlow - MS Pedidos (Orquestador Saga)

Microservicio principal del ecosistema ecommerce **ShopFlow**. Responsable de procesar, coordinar y gestionar el ciclo de vida de un pedido a través del **Patrón de Arquitectura Saga (Orquestado)**.

## 🎯 Objetivo y Rol
Este microservicio asume el rol de **Orquestador Central**. Es el responsable de recibir la solicitud inicial del usuario y coordinar una serie de transacciones distribuidas llamando secuencialmente (o en paralelo si aplica) a otros microservicios, manejando los éxitos y las fallas para asegurar la consistencia eventual del sistema.

Si un microservicio falla (ej. tarjeta declinada), el orquestador ejecuta los **rollbacks compensatorios** (ej. devolver el stock reservado) para mantener la integridad del negocio.

### 🔌 Dependencias de Red
- **MS Inventario:** Para reservar y liberar stock de productos.
- **MS Pagos:** Para procesar y cobrar los montos al cliente.
- **MS Notificaciones:** Para enviar correos de confirmación.

---

## 🚀 Tecnologías y Especificaciones
- **Framework:** Spring Boot 3.x
- **Lenguaje:** Java 21
- **Base de Datos:** H2 Database (En Memoria) - Ideal para testing y simulación de Sagas
- **Puerto de Ejecución:** `8081`
- **Gestor de Dependencias:** Maven
- **Librerías Adicionales:** Spring Data JPA, Spring Web, Validation, Lombok

---

## 📂 Estructura del Proyecto

La arquitectura se divide por responsabilidades claras para facilitar su mantenimiento y evitar sobreingeniería:

```plaintext
com.shopflow.pedidos
 ├── client        # Contratos (Interfaces) y DTOs para comunicación HTTP externa
 │    └── mock     # Implementaciones simuladas de API para desarrollo local
 ├── controller    # Controladores REST (Exposición de Endpoints)
 ├── dto           # Data Transfer Objects (Request/Response internos)
 ├── entity        # Entidades JPA de Base de Datos y Enums
 ├── exception     # Excepciones Globales mapeadas a HTTP Status
 ├── repository    # Repositorios JPA de persistencia
 └── service       # Lógica de Negocio y Orquestación SAGA estructurada
```

---

## ⚙️ Flujo de la Saga Implementada
1. Se recibe la orden (`POST /pedidos`) y se persiste localmente en estado `PENDIENTE`.
2. **Reserva de Stock:** Se invoca al MS Inventario.
   - *Si falla:* Se cancela el pedido local y se detiene el flujo (422 Unprocessable Entity).
3. **Generación Segura:** Se firma y asegura una Clave de Idempotencia única para cobros.
4. **Cobro:** Se envía el id, la IdempotencyKey y el monto al MS Pagos.
   - *Si es Aprobado:* Se pasa al siguiente paso.
   - *Si falla/Es Declinado:* Inicia Compensación -> Llama a Inventario MS para liberar el stock -> Pone pedido local en `CANCELADO` (402 Payment Required).
5. **Notificación:** Llama al MS Notificaciones de forma asíncrona ("Fire and Forget").
6. **Éxito:** SAGA consolidada, pedido en estado `COMPLETADO`. 

---

## 🛠️ Endpoints Disponibles

| Método | Endpoint | Descripción |
| :---: | :--- | :--- |
| `POST` | `/pedidos` | Crea un Pedido e inicia su Saga |
| `GET` | `/pedidos` | Lista el historial y estado de todos los pedidos |
| `GET` | `/pedidos/{id}` | Muestra el estado actual y consolidado de un pedido |

---

## ▶️ Ejecución y Ambiente Local (Mock Profile)

Para permitir a los desarrolladores de MS Pedidos trabajar sin depender de que los equipos de Inventario o Pagos tengan sus microservicios vivos, la aplicación soporta desarrollo en aislamiento a través de Spring Profiles.

### Cómo Iniciar
Puedes ejecutar el entorno de simulación local usando tu IDE o la consola:
```bash
mvn spring-boot:run -Dspring-boot.run.profiles=mock
```
Esto precarga implementaciones falsas (`InventarioClientMock`, `PagosClientMock`, etc.) que simularán el tráfico de red de forma predictiva.

### 🧪 Cómo probar en Postman (Reglas de Mock)
* **Happy Path (Aprobado):** Manda "cantidad" `<= 5` y "precioTotal" `<= 500`.
* **Stock Insuficiente (Fallo de Inventario):** Envía "cantidad" `> 5`.
* **Rechazo Bancario (Compensación/Rollback de Saga):** Envía "precioTotal" `> 500`.

**Ejemplo JSON (Happy Path):**
```json
{
  "idProducto": 101,
  "producto": "Laptop Gamer",
  "cantidad": 1,
  "precioTotal": 499.99,
  "emailCliente": "jose@universidad.edu"
}
```

---

## 🌐 Consola de Base de Datos
Todos los estados de tu saga son visualizables en crudo mediante la interfaz gráfica H2 (Asegúrate de que el servicio se esté ejecutando):
- **URL:** [http://localhost:8081/h2-console](http://localhost:8081/h2-console)
- **JDBC Session:** `jdbc:h2:mem:pedidosdb`
- **Username:** `sa`
- **Password:** *(vacío)*

---

## 🔄 Transición a Microservicios Reales (Production/HTTP)
Cuando el resto del equipo finalice sus microservicios:
1. Crea un fichero o package llamado `http` en `com.shopflow.pedidos.client`.
2. Implementa las MISMAS Interfaces (ej: `InventarioClient`) utilizando Spring `RestClient`, anotando la clase con `@Service` y `@Profile("!mock")` o `@Profile("prod")`.
3. Abre el archivo `application.properties` y borra/cambia la línea `spring.profiles.active=mock`. 
**¡Listo! Sin alterar el orquestador (`PedidoService`), tu aplicación ahora ruteará las llamadas a la red real.**
