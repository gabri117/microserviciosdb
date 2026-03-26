package com.shopflow.notificaciones.controller;

import com.shopflow.notificaciones.dto.NotificacionRequest;
import com.shopflow.notificaciones.dto.NotificacionResponse;
import com.shopflow.notificaciones.exception.ForcedFailureException;
import com.shopflow.notificaciones.service.NotificacionService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/notificaciones")
@RequiredArgsConstructor
public class NotificacionController {

    private final NotificacionService service;

    @PostMapping
    public ResponseEntity<NotificacionResponse> crear(
            @Valid @RequestBody NotificacionRequest request,
            @RequestHeader(value = "X-Force-Fail", required = false) String forceFail) {

        if (forceFail != null && forceFail.equalsIgnoreCase("true")) {
            throw new ForcedFailureException("Falla forzada para demostración");
        }

        return ResponseEntity.ok(service.registrarNotificacion(request));
    }

    @GetMapping
    public ResponseEntity<List<NotificacionResponse>> listar() {
        return ResponseEntity.ok(service.listarNotificaciones());
    }
}