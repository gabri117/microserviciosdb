package com.shopflow.inventario.exception;

public class StockInsuficienteException extends RuntimeException {

    public StockInsuficienteException() {
        super("Stock insuficiente");
    }
}
