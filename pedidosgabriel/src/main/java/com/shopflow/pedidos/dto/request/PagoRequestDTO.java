package com.shopflow.pedidos.dto.request;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PagoRequestDTO {
    private Long pedidoId;
    private String emailCliente;
    private BigDecimal montoTotal;
    private String idempotencyKey;
}
