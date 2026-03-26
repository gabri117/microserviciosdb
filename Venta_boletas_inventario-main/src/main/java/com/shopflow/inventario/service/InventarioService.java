package com.shopflow.inventario.service;

import com.shopflow.inventario.dto.MovimientoStockRequest;
import com.shopflow.inventario.entity.Inventario;
import com.shopflow.inventario.exception.ProductoNotFoundException;
import com.shopflow.inventario.exception.StockInsuficienteException;
import com.shopflow.inventario.repository.InventarioRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
@SuppressWarnings("null")
public class InventarioService {

    private final InventarioRepository inventarioRepository;

    public List<Inventario> listarTodos() {
        return inventarioRepository.findAll();
    }

    public Inventario buscarPorId(Long id) {
        return inventarioRepository.findById(id)
                .orElseThrow(() -> new ProductoNotFoundException(id));
    }

    @Transactional
    public Inventario reservarStock(MovimientoStockRequest request) {
        Inventario producto = inventarioRepository.findById(request.getIdProducto())
                .orElseThrow(() -> new ProductoNotFoundException(request.getIdProducto()));

        if (producto.getStock() < request.getCantidad()) {
            throw new StockInsuficienteException();
        }

        producto.setStock(producto.getStock() - request.getCantidad());
        return inventarioRepository.save(producto);
    }

    @Transactional
    public Inventario liberarStock(MovimientoStockRequest request) {
        Inventario producto = inventarioRepository.findById(request.getIdProducto())
                .orElseThrow(() -> new ProductoNotFoundException(request.getIdProducto()));

        producto.setStock(producto.getStock() + request.getCantidad());
        return inventarioRepository.save(producto);
    }
}
