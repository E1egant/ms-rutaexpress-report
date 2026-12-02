package com.rutaexpress.report.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "rutaexpress.kafka")
public record KafkaConsumerProperties(int partitions, short replicas, Retry retry, Duration dltRetention) {

    public record Retry(int maxRetries, Duration initialInterval, double multiplier) {
    }
}
