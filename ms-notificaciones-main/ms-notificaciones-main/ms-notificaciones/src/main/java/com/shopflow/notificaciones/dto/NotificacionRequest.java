package com.shopflow.notificaciones.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class NotificacionRequest {

    @NotNull(message = "id_pedido es obligatorio")
    @JsonProperty("id_pedido")
    private Long idPedido;

    @NotBlank(message = "email_cliente es obligatorio")
    @Email(message = "email_cliente debe tener un formato válido")
    @JsonProperty("email_cliente")
    private String emailCliente;

    @NotBlank(message = "producto es obligatorio")
    @JsonProperty("producto")
    private String producto;
}