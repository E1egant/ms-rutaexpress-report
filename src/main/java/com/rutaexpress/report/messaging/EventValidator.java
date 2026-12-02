package com.rutaexpress.report.messaging;

import com.rutaexpress.contracts.ShipmentStatus;
import java.time.Instant;
import java.util.UUID;

final class EventValidator {

    private EventValidator() {
    }

    static void validate(UUID eventId, Long shipmentId, ShipmentStatus status, Instant occurredAt) {
        require(eventId, "eventId");
        require(shipmentId, "shipmentId");
        require(status, "status");
        require(occurredAt, "occurredAt");
    }

    private static void require(Object value, String field) {
        if (value == null) {
            throw new InvalidEventException("Evento sin el campo obligatorio " + field);
        }
    }
}
