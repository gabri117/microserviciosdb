package com.shopflow.inventario.event;

import com.shopflow.inventario.dto.MovimientoStockRequest;
import com.shopflow.inventario.service.InventarioService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class InventoryEventListener {

    private final InventarioService inventarioService;
    private final KafkaTemplate<String, OrderEvent> kafkaTemplate;

    /**
     * Escucha 'order-created'. Intenta reservar stock.
     * Publica 'inventory-reserved' si hay stock suficiente,
     * o 'inventory-failed' si no hay stock.
     */
    @KafkaListener(topics = "order-created", groupId = "inventario-group")
    public void onOrderCreated(OrderEvent event) {
        log.info("[COREOGRAFIA] Evento 'order-created' recibido. Order ID: {}, Product ID: {}, Qty: {}",
                event.getOrderId(), event.getProductId(), event.getQuantity());
        try {
            MovimientoStockRequest req = new MovimientoStockRequest();
            req.setIdProducto(event.getProductId());
            req.setCantidad(event.getQuantity());

            inventarioService.reservarStock(req);
            log.info("[COREOGRAFIA] Stock reservado para Order ID: {}", event.getOrderId());

            kafkaTemplate.send("inventory-reserved", event.getOrderId().toString(), event);
            log.info("[COREOGRAFIA] Evento 'inventory-reserved' publicado. Order ID: {}", event.getOrderId());

        } catch (Exception e) {
            log.error("[COREOGRAFIA] Error al reservar stock para Order ID: {}. Publicando 'inventory-failed'.",
                    event.getOrderId(), e);
            kafkaTemplate.send("inventory-failed", event.getOrderId().toString(), event);
        }
    }

    /**
     * Escucha 'payment-failed'. Hace rollback del stock (compensación).
     */
    @KafkaListener(topics = "payment-failed", groupId = "inventario-group")
    public void onPaymentFailed(OrderEvent event) {
        log.info("[COREOGRAFIA] Evento 'payment-failed' recibido. Haciendo rollback de stock. Order ID: {}",
                event.getOrderId());
        try {
            MovimientoStockRequest req = new MovimientoStockRequest();
            req.setIdProducto(event.getProductId());
            req.setCantidad(event.getQuantity());

            inventarioService.liberarStock(req);
            log.info("[COREOGRAFIA] Stock liberado (rollback) para Order ID: {}", event.getOrderId());

        } catch (Exception e) {
            log.error("[COREOGRAFIA] Error al liberar stock para Order ID: {}", event.getOrderId(), e);
        }
    }
}
