package com.ordersaga.orderservice.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ordersaga.orderservice.AbstractKafkaIntegrationTest;
import com.ordersaga.orderservice.domain.OutboxEvent;
import com.ordersaga.orderservice.repository.OutboxEventRepository;
import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.kafka.core.DefaultKafkaConsumerFactory;
import org.springframework.kafka.test.utils.KafkaTestUtils;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class OutboxRelayKafkaIntegrationTest extends AbstractKafkaIntegrationTest {

    @Autowired
    OutboxRelay outboxRelay;

    @Autowired
    OutboxEventRepository outboxRepository;

    @BeforeEach
    void clean() {
        outboxRepository.deleteAll();
    }

    @Test
    void publishPending_sendsRealMessageToKafka_andMarksPublished() throws Exception {
        String topic = "order.created.test-" + UUID.randomUUID();
        UUID aggregateId = UUID.randomUUID();
        String payload = "{\"orderId\":\"" + aggregateId + "\",\"status\":\"CONFIRMED\"}";

        OutboxEvent event = new OutboxEvent();
        event.setId(UUID.randomUUID());
        event.setEventType(topic);
        event.setAggregateId(aggregateId);
        event.setPayload(payload);
        UUID eventId = outboxRepository.save(event).getId();

        Map<String, Object> props = new java.util.HashMap<>();
        props.put(org.apache.kafka.clients.consumer.ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, KAFKA.getBootstrapServers());
        props.put(org.apache.kafka.clients.consumer.ConsumerConfig.GROUP_ID_CONFIG, "test-" + UUID.randomUUID());
        props.put(org.apache.kafka.clients.consumer.ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG,
                org.apache.kafka.common.serialization.StringDeserializer.class.getName());
        props.put(org.apache.kafka.clients.consumer.ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG,
                org.apache.kafka.common.serialization.StringDeserializer.class.getName());
        props.put(org.apache.kafka.clients.consumer.ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        props.put(org.apache.kafka.clients.consumer.ConsumerConfig.ENABLE_AUTO_COMMIT_CONFIG, "false");

        try (Consumer<String, String> consumer =
                     new DefaultKafkaConsumerFactory<String, String>(props).createConsumer()) {
            consumer.subscribe(List.of(topic));
            consumer.poll(Duration.ofMillis(0));

            outboxRelay.publishPending();

            ConsumerRecord<String, String> record =
                    KafkaTestUtils.getSingleRecord(consumer, topic, Duration.ofSeconds(10));

            assertThat(record.key()).isEqualTo(aggregateId.toString());
            assertThat(new ObjectMapper().readTree(record.value())).isEqualTo(new ObjectMapper().readTree(payload));
        }

        OutboxEvent reloaded = outboxRepository.findById(eventId).orElseThrow();
        assertThat(reloaded.getPublishedAt()).isNotNull();
    }
}