package com.rutaexpress.report.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;

import com.rutaexpress.report.service.ReportService;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.apache.kafka.common.serialization.StringSerializer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.kafka.config.KafkaListenerEndpointRegistry;
import org.springframework.kafka.core.DefaultKafkaConsumerFactory;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.test.EmbeddedKafkaBroker;
import org.springframework.kafka.test.context.EmbeddedKafka;
import org.springframework.kafka.test.utils.ContainerTestUtils;
import org.springframework.kafka.test.utils.KafkaTestUtils;

/** Broker embebido: los fallos transitorios se reintentan 3 veces y lo inválido va directo a la DLT. */
@SpringBootTest(properties = {"spring.kafka.bootstrap-servers=${spring.embedded.kafka.brokers}",
        "rutaexpress.kafka.replicas=1", "rutaexpress.kafka.retry.initial-interval=100ms",
        // Un solo consumidor: con varios, un rebalanceo a mitad de la prueba relee el mensaje y cambia el conteo
        "spring.kafka.listener.concurrency=1"})
@EmbeddedKafka(partitions = 3, topics = {"shipments.events", "shipments.events.report.DLT"})
class ShipmentEventConsumerTest {

    @Autowired
    EmbeddedKafkaBroker broker;

    @Autowired
    KafkaListenerEndpointRegistry registry;

    @MockBean
    ReportService service;

    @Test
    void reintentaLosFallosTransitoriosYMandaLoInvalidoALaDlt() throws Exception {
        doThrow(new IllegalStateException("fallo transitorio")).when(service).record(any());
        registry.getListenerContainers().forEach(c -> ContainerTestUtils.waitForAssignment(c, 3));
        var producer = new KafkaTemplate<>(new DefaultKafkaProducerFactory<>(
                KafkaTestUtils.producerProps(broker), new StringSerializer(), new StringSerializer()));

        producer.send("shipments.events", "5", "{\"eventId\":\"" + UUID.randomUUID() + "\",\"shipmentId\":5,"
                + "\"status\":\"CREATED\",\"occurredAt\":\"2026-09-21T12:00:00Z\"}").get();
        producer.send("shipments.events", "5", "{\"shipmentId\":9}").get();
        producer.send("shipments.events", "5", "esto no es json").get();

        Map<String, Object> props = KafkaTestUtils.consumerProps("dlt-check", "false", broker);
        props.put("auto.offset.reset", "earliest");
        try (var consumer = new DefaultKafkaConsumerFactory<>(props, new StringDeserializer(),
                new StringDeserializer()).createConsumer()) {
            consumer.subscribe(List.of("shipments.events.report.DLT"));
            var dead = KafkaTestUtils.getRecords(consumer, Duration.ofSeconds(30), 3);
            assertThat(dead).extracting(ConsumerRecord::value).hasSize(3).contains("esto no es json");
        }
        // intento original + 3 reintentos; los inválidos nunca llegan al servicio
        verify(service, timeout(5000).times(4)).record(any());
    }
}
