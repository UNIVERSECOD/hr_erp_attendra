package com.hic.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;
import org.springframework.http.client.JdkClientHttpRequestFactory;

@Configuration
public class RestClientConfig {

    @Bean
    public RestTemplate restTemplate(
            RestTemplateBuilder builder,
            @Value("${isapi.api-key:}") String isapiApiKey,
            @Value("${isapi.base-url}") String isapiBaseUrl) {
        URI bridge = URI.create(isapiBaseUrl);
        var factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10)).followRedirects(HttpClient.Redirect.NEVER).build());
        RestTemplate restTemplate = builder.requestFactory(() -> factory).build();
        List<ClientHttpRequestInterceptor> interceptors = new ArrayList<>(restTemplate.getInterceptors());
        interceptors.add((request, body, execution) -> {
            URI target = request.getURI();
            request.getHeaders().remove("X-API-Key");
            if (StringUtils.hasText(isapiApiKey) && target.getRawUserInfo() == null
                    && bridge.getScheme().equalsIgnoreCase(target.getScheme())
                    && bridge.getHost() != null && bridge.getHost().equalsIgnoreCase(target.getHost())
                    && port(bridge) == port(target)) {
                request.getHeaders().set("X-API-Key", isapiApiKey);
            }
            return execution.execute(request, body);
        });
        restTemplate.setInterceptors(interceptors);
        return restTemplate;
    }

    private int port(URI uri) {
        return uri.getPort() >= 0 ? uri.getPort() : "https".equalsIgnoreCase(uri.getScheme()) ? 443 : 80;
    }
}
