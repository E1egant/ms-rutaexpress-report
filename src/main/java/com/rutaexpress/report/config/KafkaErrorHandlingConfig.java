package com.rutaexpress.report.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rutaexpress.contracts.MessagingConstants;
import com.rutaexpress.report.messaging.InvalidEventException;
import java.util.LinkedHashMap;
import java.util.Map;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.config.TopicConfig;
import org.apache.kafka.common.serialization.ByteArraySerializer;
import org.apache.kafka.common.serialization.Serializer;
import org.apache.kafka.common.serialization.StringSerializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.kafka.KafkaProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.support.ExponentialBackOffWithMaxRetries;
import org.springframework.kafka.support.serializer.DelegatingByTypeSerializer;
import org.springframework.kafka.support.serializer.JsonSerializer;

/** Reintentos con backoff y Dead Letter Topic `<tópico>.report.DLT`. */
@Configuration
@EnableConfigurationProperties(KafkaConsumerProperties.class)
public class KafkaErrorHandlingConfig {

    static final String DLT_SUFFIX = ".report.DLT";
    private static final Logger log = LoggerFactory.getLogger(KafkaErrorHandlingConfig.class);

    @Bean
    KafkaTemplate<Object, Object> deadLetterTemplate(KafkaProperties kafka, ObjectMapper objectMapper) {
        // Un registro ilegible llega como byte[]; uno rechazado por el dominio, como DTO
        Map<Class<?>, Serializer<?>> delegates = new LinkedHashMap<>();
        delegates.put(byte[].class, new ByteArraySerializer());
        delegates.put(String.class, new StringSerializer());
        delegates.put(Object.class, new JsonSerializer<>(objectMapper).noTypeInfo());
        Serializer<Object> serializer = new DelegatingByTypeSerializer(delegates, true);
        return new KafkaTemplate<>(new DefaultKafkaProducerFactory<>(
                kafka.buildProducerProperties(null), serializer, serializer));
    }

    @Bean
    DefaultErrorHandler kafkaErrorHandler(KafkaTemplate<Object, Object> deadLetterTemplate,
            KafkaConsumerProperties props) {
        DeadLetterPublishingRecoverer recoverer = new DeadLetterPublishingRecoverer(deadLetterTemplate,
                (record, error) -> deadLetter(record, error));
        ExponentialBackOffWithMaxRetries backOff = new ExponentialBackOffWithMaxRetries(props.retry().maxRetries());
        backOff.setInitialInterval(props.retry().initialInterval().toMillis());
        backOff.setMultiplier(props.retry().multiplier());
        DefaultErrorHandler handler = new DefaultErrorHandler(recoverer, backOff);
        handler.addNotRetryableExceptions(InvalidEventException.class);
        handler.setRetryListeners((record, error, attempt) -> log.warn(
                "Fallo procesando topic={} partition={} offset={} intento={}: {}",
                record.topic(), record.partition(), record.offset(), attempt, error.getMessage()));
        return handler;
    }

    @Bean
    NewTopic shipmentEventsDlt(KafkaConsumerProperties props) {
        return deadLetterTopic(MessagingConstants.SHIPMENT_EVENTS_TOPIC, props);
    }

    private static TopicPartition deadLetter(ConsumerRecord<?, ?> record, Exception error) {
        String topic = record.topic() + DLT_SUFFIX;
        log.error("Mensaje enviado a {} (origen partition={} offset={} key={})",
                topic, record.partition(), record.offset(), record.key(), error);
        return new TopicPartition(topic, record.partition());
    }

    private NewTopic deadLetterTopic(String source, KafkaConsumerProperties props) {
        return TopicBuilder.name(source + DLT_SUFFIX)
                .partitions(props.partitions())
                .replicas(props.replicas())
                .config(TopicConfig.CLEANUP_POLICY_CONFIG, TopicConfig.CLEANUP_POLICY_DELETE)
                .config(TopicConfig.RETENTION_MS_CONFIG, String.valueOf(props.dltRetention().toMillis()))
                .config(TopicConfig.MIN_IN_SYNC_REPLICAS_CONFIG, String.valueOf(Math.min(2, props.replicas())))
                .build();
    }
}
