package com.shopflow.ms_pagos.service;

import com.shopflow.ms_pagos.dto.PagoRequest;
import com.shopflow.ms_pagos.dto.PagoResponse;
import com.shopflow.ms_pagos.entity.Pago;
import com.shopflow.ms_pagos.repository.PagoRepository;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@SuppressWarnings("null")
public class PagoService {

    private static final String ESTADO_APROBADO = "APROBADO";
    private static final String ESTADO_RECHAZADO = "RECHAZADO";
    private static final String MENSAJE_APROBADO = "Pago procesado exitosamente";
    private static final String MENSAJE_RECHAZADO = "Fondos insuficientes";

    private final PagoRepository pagoRepository;

    public PagoResponse procesarPago(PagoRequest request, String idempotencyKey) {
        return pagoRepository.findByIdempotencyKey(idempotencyKey)
                .map(this::toResponse)
                .orElseGet(() -> crearYGuardarPago(request, idempotencyKey));
    }

    private PagoResponse crearYGuardarPago(PagoRequest request, String idempotencyKey) {
        String estado = Math.random() < 0.70 ? ESTADO_APROBADO : ESTADO_RECHAZADO;

        Pago pago = Pago.builder()
                .idPedido(request.getIdPedido())
                .monto(request.getMonto())
                .estado(estado)
                .idempotencyKey(idempotencyKey)
                .fechaProcesamiento(LocalDateTime.now())
                .build();

        Pago guardado = pagoRepository.save(pago);
        return toResponse(guardado);
    }

    private PagoResponse toResponse(Pago pago) {
        return PagoResponse.builder()
                .estado(pago.getEstado())
                .mensaje(getMensajePorEstado(pago.getEstado()))
                .idempotencyKey(pago.getIdempotencyKey())
                .build();
    }

    private String getMensajePorEstado(String estado) {
        return ESTADO_APROBADO.equals(estado) ? MENSAJE_APROBADO : MENSAJE_RECHAZADO;
    }
}
