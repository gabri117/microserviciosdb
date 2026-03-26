package com.shopflow.inventario.controller;

import com.shopflow.inventario.dto.MovimientoStockRequest;
import com.shopflow.inventario.entity.Inventario;
import com.shopflow.inventario.service.InventarioService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/inventario")
@RequiredArgsConstructor
public class InventarioController {

    private final InventarioService inventarioService;

    @GetMapping
    public ResponseEntity<List<Inventario>> listarTodos() {
        return ResponseEntity.ok(inventarioService.listarTodos());
    }

    @GetMapping("/{idProducto}")
    public ResponseEntity<Inventario> buscarPorId(@PathVariable Long idProducto) {
        return ResponseEntity.ok(inventarioService.buscarPorId(idProducto));
    }

    @PostMapping("/reservar")
    public ResponseEntity<Inventario> reservarStock(@Valid @RequestBody MovimientoStockRequest request) {
        return ResponseEntity.ok(inventarioService.reservarStock(request));
    }

    @PostMapping("/liberar")
    public ResponseEntity<Inventario> liberarStock(@Valid @RequestBody MovimientoStockRequest request) {
        return ResponseEntity.ok(inventarioService.liberarStock(request));
    }
}
