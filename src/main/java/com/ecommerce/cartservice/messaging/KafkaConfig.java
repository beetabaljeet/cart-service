package com.ecommerce.cartservice.messaging;

import org.apache.kafka.common.TopicPartition;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.ExponentialBackOff;

/**
 * Consumer error handling, as in order and catalog services: a failing record is retried with backoff (1s, 2s, 4s,
 * 8s), then sent to &lt;topic&gt;.DLT so one bad event can't block the partition. Malformed events go to the DLT
 * straight away. Cart service publishes no events of its own, so it creates no topics.
 */
@Configuration
public class KafkaConfig {

    private static final Logger log = LoggerFactory.getLogger(KafkaConfig.class);

    @Bean
    DefaultErrorHandler kafkaErrorHandler(KafkaTemplate<String, String> kafkaTemplate) {
        // Named <topic>.DLT, as the event contracts of all services say (Spring Kafka 3.3's own default is <topic>-dlt).
        // Partition -1 lets Kafka pick one, so the DLT needn't have as many partitions as the topic.
        DeadLetterPublishingRecoverer recoverer = new DeadLetterPublishingRecoverer(kafkaTemplate,
                (record, ex) -> new TopicPartition(record.topic() + ".DLT", -1));
        ExponentialBackOff backOff = new ExponentialBackOff(1000, 2.0);
        backOff.setMaxElapsedTime(15_000);
        DefaultErrorHandler handler = new DefaultErrorHandler((record, ex) -> {
            log.error("Sending record from {} offset {} to DLT: {}", record.topic(), record.offset(), ex.getMessage());
            recoverer.accept(record, ex);
        }, backOff);
        handler.addNotRetryableExceptions(InvalidEventException.class);
        return handler;
    }
}
