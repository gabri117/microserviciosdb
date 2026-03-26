package com.shopflow.ms_pagos.event;

import com.shopflow.ms_pagos.dto.PagoRequest;
import com.shopflow.ms_pagos.dto.PagoResponse;
import com.shopflow.ms_pagos.service.PagoService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
@RequiredArgsConstructor
@Slf4j
public class PaymentEventListener {

    private final PagoService pagoService;
    private final KafkaTemplate<String, OrderEvent> kafkaTemplate;

    /**
     * Escucha 'inventory-reserved'. Intenta procesar el pago.
     * Publica 'payment-processed' si el pago es aprobado,
     * o 'payment-failed' si es rechazado.
     */
    @KafkaListener(topics = "inventory-reserved", groupId = "pagos-group")
    public void onInventoryReserved(OrderEvent event) {
        log.info("[COREOGRAFIA] Evento 'inventory-reserved' recibido. Order ID: {}, Monto: {}",
                event.getOrderId(), event.getAmount());
        try {
            PagoRequest req = new PagoRequest();
            req.setIdPedido(event.getOrderId());
            req.setMonto(event.getAmount());

            String idempotencyKey = "order-" + event.getOrderId() + "-" + UUID.randomUUID();
            PagoResponse res = pagoService.procesarPago(req, idempotencyKey);

            if ("APROBADO".equals(res.getEstado())) {
                log.info("[COREOGRAFIA] Pago APROBADO para Order ID: {}. Publicando 'payment-processed'.",
                        event.getOrderId());
                kafkaTemplate.send("payment-processed", event.getOrderId().toString(), event);
            } else {
                log.warn("[COREOGRAFIA] Pago RECHAZADO para Order ID: {}. Publicando 'payment-failed'.",
                        event.getOrderId());
                kafkaTemplate.send("payment-failed", event.getOrderId().toString(), event);
            }

        } catch (Exception e) {
            log.error("[COREOGRAFIA] Error al procesar pago para Order ID: {}. Publicando 'payment-failed'.",
                    event.getOrderId(), e);
            kafkaTemplate.send("payment-failed", event.getOrderId().toString(), event);
        }
    }
}
