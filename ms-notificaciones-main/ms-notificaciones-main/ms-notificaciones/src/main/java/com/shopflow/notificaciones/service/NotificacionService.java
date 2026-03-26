package com.shopflow.notificaciones.service;

import com.shopflow.notificaciones.dto.NotificacionRequest;
import com.shopflow.notificaciones.dto.NotificacionResponse;
import com.shopflow.notificaciones.entity.RegistroNotificacion;
import com.shopflow.notificaciones.event.OrderEvent;
import com.shopflow.notificaciones.repository.RegistroNotificacionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class NotificacionService {

    private static final String MENSAJE_FORMATO =
            "Tu pedido #%d del producto %s ha sido confirmado. Gracias por tu compra en ShopFlow.";

    private final RegistroNotificacionRepository repository;
    private final KafkaTemplate<String, OrderEvent> kafkaTemplate;

    @Transactional
    public NotificacionResponse registrarNotificacion(NotificacionRequest request) {
        RegistroNotificacion registro = new RegistroNotificacion();
        registro.setIdPedido(request.getIdPedido());
        registro.setEmailCliente(request.getEmailCliente());
        registro.setProducto(request.getProducto());
        registro.setMensaje(buildMensaje(request.getIdPedido(), request.getProducto()));

        RegistroNotificacion saved = repository.save(registro);
        log.info("[COREOGRAFIA] Notificacion registrada para Order ID: {}", request.getIdPedido());

        // Publicar 'notification-sent' para que ms-pedidos marque el pedido como COMPLETADO
        OrderEvent event = OrderEvent.builder()
                .orderId(request.getIdPedido())
                .email(request.getEmailCliente())
                .product(request.getProducto())
                .status("COMPLETED")
                .build();

        kafkaTemplate.send("notification-sent", request.getIdPedido().toString(), event);
        log.info("[COREOGRAFIA] Evento 'notification-sent' publicado. Order ID: {}", request.getIdPedido());

        return toResponse(saved);
    }

    public List<NotificacionResponse> listarNotificaciones() {
        return repository.findAll()
                .stream()
                .map(this::toResponse)
                .toList();
    }

    private String buildMensaje(Long idPedido, String producto) {
        return String.format(MENSAJE_FORMATO, idPedido, producto);
    }

    private NotificacionResponse toResponse(RegistroNotificacion registro) {
        return NotificacionResponse.builder()
                .id(registro.getId())
                .idPedido(registro.getIdPedido())
                .emailCliente(registro.getEmailCliente())
                .producto(registro.getProducto())
                .mensaje(registro.getMensaje())
                .fecha(registro.getFecha())
                .build();
    }
}