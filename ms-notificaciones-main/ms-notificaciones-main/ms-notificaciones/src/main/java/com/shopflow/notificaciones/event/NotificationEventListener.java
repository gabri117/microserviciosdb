package com.shopflow.notificaciones.event;

import com.shopflow.notificaciones.dto.NotificacionRequest;
import com.shopflow.notificaciones.service.NotificacionService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class NotificationEventListener {

    private final NotificacionService notificacionService;

    /**
     * Escucha 'payment-processed'. Registra la notificacion
     * y luego el service publica 'notification-sent'.
     */
    @KafkaListener(topics = "payment-processed", groupId = "notificaciones-group")
    public void onPaymentProcessed(OrderEvent event) {
        log.info("[COREOGRAFIA] Evento 'payment-processed' recibido. Order ID: {}, Email: {}",
                event.getOrderId(), event.getEmail());
        try {
            NotificacionRequest req = new NotificacionRequest();
            req.setIdPedido(event.getOrderId());
            req.setEmailCliente(event.getEmail() != null ? event.getEmail() : "cliente@shopflow.com");
            req.setProducto(event.getProduct() != null ? event.getProduct() : "Producto");

            notificacionService.registrarNotificacion(req);

        } catch (Exception e) {
            log.error("[COREOGRAFIA] Error al registrar notificacion para Order ID: {}",
                    event.getOrderId(), e);
        }
    }
}
