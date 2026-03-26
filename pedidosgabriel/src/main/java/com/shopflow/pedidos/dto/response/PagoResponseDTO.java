package com.shopflow.pedidos.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PagoResponseDTO {
    private String idPago;
    private String estadoPago; // ej. APROBADO, RECHAZADO
    private String mensaje;
}
