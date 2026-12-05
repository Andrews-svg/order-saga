package com.ordersaga.orderservice;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.core.WireMockConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathMatching;

@ActiveProfiles("test")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
public abstract class AbstractIntegrationTest {

    @ServiceConnection
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    public static final WireMockServer PRODUCT_SERVICE = new WireMockServer(WireMockConfiguration.options().dynamicPort());
    public static final WireMockServer INVENTORY_SERVICE = new WireMockServer(WireMockConfiguration.options().dynamicPort());

    static {
        POSTGRES.start();
        PRODUCT_SERVICE.start();
        INVENTORY_SERVICE.start();
    }

    @BeforeEach
    void resetWireMocks() {
        PRODUCT_SERVICE.resetAll();
        PRODUCT_SERVICE.stubFor(get(urlPathMatching("/products/.*"))
                .willReturn(aResponse().withStatus(200)
                        .withHeader("Content-Type", "application/json")
                        .withBody("{\"id\":\"00000000-0000-0000-0000-000000000000\",\"name\":\"any\",\"price\":10.00}")));

        INVENTORY_SERVICE.resetAll();
        INVENTORY_SERVICE.stubFor(post(urlPathMatching("/inventory/reserves"))
                .willReturn(aResponse().withStatus(200)
                        .withHeader("Content-Type", "application/json")
                        .withBody("{\"orderId\":\"00000000-0000-0000-0000-000000000000\",\"reserveIds\":[\"11111111-1111-1111-1111-111111111111\"]}")));
    }

    @DynamicPropertySource
    static void serviceUrls(DynamicPropertyRegistry registry) {
        registry.add("product-service.url", () -> PRODUCT_SERVICE.baseUrl());
        registry.add("inventory-service.url", () -> INVENTORY_SERVICE.baseUrl());
    }
}