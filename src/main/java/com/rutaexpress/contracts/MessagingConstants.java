package com.rutaexpress.contracts;

/** Nombres canónicos de los tópicos Kafka (ver Cloud-Native-1/contratos/kafka.md). */
public final class MessagingConstants {

    private MessagingConstants() {
    }

    public static final String SHIPMENT_EVENTS_TOPIC = "shipments.events";
    public static final String AUDIT_TIMELINE_TOPIC = "audit.timeline";
}
