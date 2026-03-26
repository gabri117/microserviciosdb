package com.shopflow.inventario.config;

import com.shopflow.inventario.entity.Inventario;
import com.shopflow.inventario.repository.InventarioRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Configuration;

import java.util.List;

@Configuration
@RequiredArgsConstructor
@Slf4j
@SuppressWarnings("null")
public class DataLoader implements CommandLineRunner {

    private final InventarioRepository inventarioRepository;

    @Override
    public void run(String... args) {
        if (inventarioRepository.count() == 0) {
            List<Inventario> productos = List.of(
                    new Inventario(null, "Laptop Dell XPS 15", 10, 1499.99),
                    new Inventario(null, "Mouse Logitech MX Master", 25, 49.99),
                    new Inventario(null, "Teclado Mecanico RGB", 15, 89.99),
                    new Inventario(null, "Monitor 4K 27 pulgadas", 8, 399.99),
                    new Inventario(null, "Auriculares Sony WH-1000XM5", 20, 349.99)
            );

            inventarioRepository.saveAll(productos);
            log.info("DataLoader: {} productos precargados en inventario", productos.size());
        }
    }
}
