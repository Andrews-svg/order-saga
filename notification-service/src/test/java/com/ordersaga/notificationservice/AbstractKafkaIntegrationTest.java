package com.ordersaga.notificationservice;

import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.kafka.ConfluentKafkaContainer;
import org.testcontainers.utility.DockerImageName;

public abstract class AbstractKafkaIntegrationTest {

    @ServiceConnection
    public static final ConfluentKafkaContainer KAFKA =
            new ConfluentKafkaContainer(DockerImageName.parse("confluentinc/cp-kafka:7.6.1"))
                    .withImagePullPolicy(image -> System.getenv("CI") != null);

    static {
        KAFKA.start();
    }
}