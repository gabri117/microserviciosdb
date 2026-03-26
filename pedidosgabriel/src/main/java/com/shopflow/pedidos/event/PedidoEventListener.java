package com.shopflow.pedidos.event;

import com.shopflow.pedidos.entity.EstadoPedido;
import com.shopflow.pedidos.entity.Pedido;
import com.shopflow.pedidos.repository.PedidoRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import java.util.Optional;

@Component
@RequiredArgsConstructor
@Slf4j
public class PedidoEventListener {

    private final PedidoRepository pedidoRepository;

    @KafkaListener(topics = "inventory-failed", groupId = "pedidos-group")
    public void onInventoryFailed(OrderEvent event) {
        log.info("[COREOGRAFIA] Evento 'inventory-failed' recibido. Order ID: {}", event.getOrderId());
        actualizarEstado(event.getOrderId(), EstadoPedido.CANCELADO);
    }

    @KafkaListener(topics = "payment-failed", groupId = "pedidos-group")
    public void onPaymentFailed(OrderEvent event) {
        log.info("[COREOGRAFIA] Evento 'payment-failed' recibido. Order ID: {}", event.getOrderId());
        actualizarEstado(event.getOrderId(), EstadoPedido.CANCELADO);
    }

    @KafkaListener(topics = "notification-sent", groupId = "pedidos-group")
    public void onNotificationSent(OrderEvent event) {
        log.info("[COREOGRAFIA] Evento 'notification-sent' recibido. Order ID: {}", event.getOrderId());
        actualizarEstado(event.getOrderId(), EstadoPedido.COMPLETADO);
    }

    private void actualizarEstado(Long orderId, EstadoPedido estado) {
        Optional<Pedido> pedidoOpt = pedidoRepository.findById(orderId);
        if (pedidoOpt.isPresent()) {
            Pedido pedido = pedidoOpt.get();
            pedido.setEstado(estado);
            pedidoRepository.save(pedido);
            log.info("[COREOGRAFIA] Pedido ID {} actualizado a estado: {}", orderId, estado);
        } else {
            log.warn("[COREOGRAFIA] No se encontro Pedido con ID: {}", orderId);
        }
    }
}
