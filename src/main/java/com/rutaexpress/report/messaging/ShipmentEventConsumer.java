package com.rutaexpress.report.messaging;

import com.rutaexpress.contracts.MessagingConstants;
import com.rutaexpress.contracts.event.ShipmentEvent;
import com.rutaexpress.report.service.ReportService;
import java.util.Map;
import org.apache.kafka.common.TopicPartition;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.listener.ConsumerSeekAware;
import org.springframework.stereotype.Component;

@Component
public class ShipmentEventConsumer implements ConsumerSeekAware {

    private final ReportService service;

    public ShipmentEventConsumer(ReportService service) {
        this.service = service;
    }

    @KafkaListener(id = "report-shipments", topics = MessagingConstants.SHIPMENT_EVENTS_TOPIC, groupId = "report",
            properties = "spring.json.value.default.type=com.rutaexpress.contracts.event.ShipmentEvent")
    public void onEvent(ShipmentEvent event) {
        EventValidator.validate(event.eventId(), event.shipmentId(), event.status(), event.occurredAt());
        service.record(event);
    }

    // Los KPIs viven en memoria: al arrancar se reconstruyen releyendo el tópico
    @Override
    public void onPartitionsAssigned(Map<TopicPartition, Long> assignments, ConsumerSeekCallback callback) {
        callback.seekToBeginning(assignments.keySet());
    }
}
