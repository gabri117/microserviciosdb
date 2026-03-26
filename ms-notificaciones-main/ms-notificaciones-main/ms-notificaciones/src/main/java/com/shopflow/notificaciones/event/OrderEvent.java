package com.shopflow.notificaciones.event;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OrderEvent {

    private Long orderId;
    private Long productId;
    private Integer quantity;
    private Double amount;
    private String email;
    private String product;
    private String status; // PENDING, COMPLETED, CANCELLED
}
