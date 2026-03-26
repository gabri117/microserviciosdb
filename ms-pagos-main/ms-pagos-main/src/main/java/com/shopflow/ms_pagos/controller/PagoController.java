package com.shopflow.ms_pagos.controller;

import com.shopflow.ms_pagos.dto.PagoRequest;
import com.shopflow.ms_pagos.dto.PagoResponse;
import com.shopflow.ms_pagos.entity.Pago;
import com.shopflow.ms_pagos.repository.PagoRepository;
import com.shopflow.ms_pagos.service.PagoService;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/pagos")
@RequiredArgsConstructor
@SuppressWarnings("null")
public class PagoController {

    private final PagoService pagoService;
    private final PagoRepository pagoRepository;

    @GetMapping
    public ResponseEntity<List<Pago>> listarPagos() {
        return ResponseEntity.ok(pagoRepository.findAll());
    }

    @GetMapping("/{id}")
    public ResponseEntity<Pago> obtenerPagoPorId(@PathVariable Long id) {
        return pagoRepository.findById(id)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @PostMapping
    public ResponseEntity<?> procesarPago(
            @RequestBody PagoRequest request,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {

        if (!StringUtils.hasText(idempotencyKey)) {
            return ResponseEntity.badRequest().body("Header Idempotency-Key es requerido");
        }

        PagoResponse response = pagoService.procesarPago(request, idempotencyKey);
        if ("APROBADO".equals(response.getEstado())) {
            return ResponseEntity.ok(response);
        }
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(response);
    }
}
