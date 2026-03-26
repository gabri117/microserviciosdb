package com.shopflow.inventario.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class MovimientoStockRequest {

    @NotNull(message = "idProducto es requerido")
    private Long idProducto;

    @NotNull(message = "cantidad es requerida")
    @Min(value = 1, message = "cantidad debe ser mayor a 0")
    private Integer cantidad;
}
