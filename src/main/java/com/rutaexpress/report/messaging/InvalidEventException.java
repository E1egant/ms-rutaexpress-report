package com.rutaexpress.report.messaging;

/** Payload incompleto: reintentar no lo arregla, va directo a la DLT. */
public class InvalidEventException extends RuntimeException {

    public InvalidEventException(String message) {
        super(message);
    }
}
