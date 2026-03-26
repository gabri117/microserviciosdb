package com.shopflow.pedidos.controller;

import com.shopflow.pedidos.dto.request.PedidoRequestDTO;
import com.shopflow.pedidos.dto.response.PedidoResponseDTO;
import com.shopflow.pedidos.service.PedidoService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@Slf4j
@RestController
@RequestMapping("/pedidos")
@RequiredArgsConstructor
public class PedidoController {

    private final PedidoService pedidoService;

    @PostMapping
    public ResponseEntity<PedidoResponseDTO> crearPedido(@Valid @RequestBody PedidoRequestDTO request) {
        log.info("API Request para crear pedido del producto ID: {}", request.getIdProducto());
        PedidoResponseDTO response = pedidoService.crearPedido(request);
        return new ResponseEntity<>(response, HttpStatus.CREATED);
    }

    @GetMapping("/{id}")
    public ResponseEntity<PedidoResponseDTO> obtenerPedido(@PathVariable Long id) {
        log.info("API Request para obtener detalles del pedido ID: {}", id);
        PedidoResponseDTO response = pedidoService.obtenerPedido(id);
        return ResponseEntity.ok(response);
    }

    @GetMapping
    public ResponseEntity<List<PedidoResponseDTO>> listarPedidos() {
        log.info("API Request para listar todos los pedidos");
        List<PedidoResponseDTO> responses = pedidoService.listarPedidos();
        return ResponseEntity.ok(responses);
    }
}
