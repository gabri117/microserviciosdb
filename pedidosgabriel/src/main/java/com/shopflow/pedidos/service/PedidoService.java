package com.shopflow.pedidos.service;

import com.shopflow.pedidos.dto.request.PedidoRequestDTO;
import com.shopflow.pedidos.dto.response.PedidoResponseDTO;
import com.shopflow.pedidos.entity.EstadoPedido;
import com.shopflow.pedidos.entity.Pedido;
import com.shopflow.pedidos.event.OrderEvent;
import com.shopflow.pedidos.repository.PedidoRepository;
import com.shopflow.pedidos.exception.PedidoNotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class PedidoService {

    private final PedidoRepository pedidoRepository;
    private final KafkaTemplate<String, OrderEvent> kafkaTemplate;

    @Transactional
    public PedidoResponseDTO crearPedido(PedidoRequestDTO request) {
        log.info("[COREOGRAFIA] Iniciando flujo de coreografia. Producto ID: {}, Cantidad: {}",
                request.getIdProducto(), request.getCantidad());

        // 1. Crear el pedido localmente en estado PENDIENTE
        Pedido pedido = Pedido.builder()
                .idProducto(request.getIdProducto())
                .producto(request.getProducto())
                .cantidad(request.getCantidad())
                .precioTotal(request.getPrecioTotal())
                .emailCliente(request.getEmailCliente())
                .estado(EstadoPedido.PENDIENTE)
                .idempotencyKey(java.util.UUID.randomUUID().toString())
                .build();

        pedido = pedidoRepository.save(pedido);
        log.info("[COREOGRAFIA - PASO 1] Pedido guardado con ID: {} (Estado: PENDIENTE)", pedido.getId());

        // 2. Publicar evento 'order-created' en Kafka
        OrderEvent event = OrderEvent.builder()
                .orderId(pedido.getId())
                .productId(pedido.getIdProducto())
                .quantity(pedido.getCantidad())
                .amount(pedido.getPrecioTotal().doubleValue())
                .email(pedido.getEmailCliente())
                .product(pedido.getProducto())
                .status("PENDING")
                .build();

        try {
            kafkaTemplate.send("order-created", pedido.getId().toString(), event);
            log.info("[COREOGRAFIA - PASO 2] Evento 'order-created' publicado. Order ID: {}", pedido.getId());
        } catch (Exception e) {
            log.error("[COREOGRAFIA - ERROR] No se pudo publicar evento 'order-created'.", e);
            pedido.setEstado(EstadoPedido.CANCELADO);
            pedidoRepository.save(pedido);
            throw new RuntimeException("Error publicando evento 'order-created'", e);
        }

        return mapToResponseDTO(pedido);
    }

    @Transactional(readOnly = true)
    public PedidoResponseDTO obtenerPedido(Long id) {
        Pedido pedido = pedidoRepository.findById(id)
                .orElseThrow(() -> new PedidoNotFoundException("No se encontro ningun pedido con ID: " + id));
        return mapToResponseDTO(pedido);
    }

    @Transactional(readOnly = true)
    public List<PedidoResponseDTO> listarPedidos() {
        return pedidoRepository.findAll()
                .stream()
                .map(this::mapToResponseDTO)
                .collect(Collectors.toList());
    }

    private PedidoResponseDTO mapToResponseDTO(Pedido pedido) {
        return PedidoResponseDTO.builder()
                .id(pedido.getId())
                .idProducto(pedido.getIdProducto())
                .producto(pedido.getProducto())
                .estado(pedido.getEstado())
                .cantidad(pedido.getCantidad())
                .precioTotal(pedido.getPrecioTotal())
                .emailCliente(pedido.getEmailCliente())
                .idempotencyKey(pedido.getIdempotencyKey())
                .fechaPedido(pedido.getFechaPedido())
                .build();
    }
}
