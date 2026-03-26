package com.shopflow.pedidos.dto.response;

import com.shopflow.pedidos.entity.EstadoPedido;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PedidoResponseDTO {

    private Long id;
    private Long idProducto;
    private String producto;
    private EstadoPedido estado;
    private Integer cantidad;
    private BigDecimal precioTotal;
    private String emailCliente;
    private String idempotencyKey;
    private LocalDateTime fechaPedido;

}
