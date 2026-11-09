package com.hic.config;

import com.sun.net.httpserver.HttpServer;
import com.hic.service.DeviceHealthService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.http.*;
import org.springframework.web.client.RestTemplate;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import static org.assertj.core.api.Assertions.*;

class RestClientConfigTest {
    private HttpServer bridge, terminal;
    private final AtomicReference<String> bridgeKey = new AtomicReference<>(), terminalKey = new AtomicReference<>();
    private final AtomicReference<String> method = new AtomicReference<>();
    private final AtomicInteger terminalCalls = new AtomicInteger();
    private RestTemplate client;

    @BeforeEach void setUp() throws Exception {
        bridge = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        terminal = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        bridge.createContext("/", exchange -> {
            bridgeKey.set(exchange.getRequestHeaders().getFirst("X-API-Key"));
            method.set(exchange.getRequestMethod());
            if (exchange.getRequestURI().getPath().equals("/redirect")) {
                exchange.getResponseHeaders().set("Location", terminalUrl());
                exchange.sendResponseHeaders(302, -1);
            } else {
                exchange.getRequestBody().readAllBytes();
                exchange.sendResponseHeaders(200, 2);
                exchange.getResponseBody().write("ok".getBytes(StandardCharsets.UTF_8));
            }
            exchange.close();
        });
        terminal.createContext("/", exchange -> {
            terminalCalls.incrementAndGet();
            terminalKey.set(exchange.getRequestHeaders().getFirst("X-API-Key"));
            exchange.sendResponseHeaders(200, 2);
            exchange.getResponseBody().write("ok".getBytes(StandardCharsets.UTF_8));
            exchange.close();
        });
        bridge.start(); terminal.start();
        client = new RestClientConfig().restTemplate(new RestTemplateBuilder(), "fixture-bridge-key", bridgeUrl());
    }

    @AfterEach void stop() { if (bridge != null) bridge.stop(0); if (terminal != null) terminal.stop(0); }
    private String bridgeUrl() { return "http://127.0.0.1:" + bridge.getAddress().getPort(); }
    private String terminalUrl() { return "http://127.0.0.1:" + terminal.getAddress().getPort(); }

    @Test void sharedClientNeverSendsBridgeKeyToTerminal() {
        client.getForObject(bridgeUrl(), String.class);
        HttpHeaders headers = new HttpHeaders();
        headers.set("X-API-Key", "caller-supplied-bridge-key");
        client.exchange(terminalUrl(), HttpMethod.GET, new HttpEntity<>(headers), String.class);
        assertThat(bridgeKey.get()).isEqualTo("fixture-bridge-key");
        assertThat(terminalKey.get()).isNull();
    }

    @Test void redirectCannotForwardSecretOrReachAnotherTarget() {
        var response = client.getForEntity(bridgeUrl() + "/redirect", String.class);
        assertThat(response.getStatusCode().value()).isEqualTo(302);
        assertThat(terminalCalls.get()).isZero();
    }

    @Test void supportsDeviceEnabledPatchWithoutChangingMethod() {
        client.exchange(bridgeUrl() + "/enabled", HttpMethod.PATCH,
                new HttpEntity<>("{\"enabled\":false}"), String.class);
        assertThat(method.get()).isEqualTo("PATCH");
    }

    @Test void healthPollingCannotRedirectTheBridgeKeyToATerminal() {
        bridge.createContext("/api/devices", exchange -> {
            bridgeKey.set(exchange.getRequestHeaders().getFirst("X-API-Key"));
            exchange.getResponseHeaders().set("Location", terminalUrl());
            exchange.sendResponseHeaders(302, -1);
            exchange.close();
        });
        var health = new DeviceHealthService(new RestTemplateBuilder(), bridgeUrl(), "fixture-bridge-key");
        assertThat(health.getAll()).isEmpty();
        assertThat(bridgeKey.get()).isEqualTo("fixture-bridge-key");
        assertThat(terminalCalls.get()).isZero();
    }
}
