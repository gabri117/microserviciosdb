package com.shopflow.notificaciones.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

import java.time.LocalDateTime;

@Getter
@Builder
@AllArgsConstructor
public class NotificacionResponse {

    private Long id;

    @JsonProperty("id_pedido")
    private Long idPedido;

    @JsonProperty("email_cliente")
    private String emailCliente;

    @JsonProperty("producto")
    private String producto;

    private String mensaje;

    private LocalDateTime fecha;
}