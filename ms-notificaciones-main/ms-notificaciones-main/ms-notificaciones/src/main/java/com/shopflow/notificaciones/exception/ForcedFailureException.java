package com.shopflow.notificaciones.exception;

public class ForcedFailureException extends RuntimeException {

    public ForcedFailureException(String message) {
        super(message);
    }
}