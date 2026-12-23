package com.smartlogistics;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestClient;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class FrontendSmokeTest {

    @LocalServerPort
    private int port;

    @Test
    void rootServesStaticIndexHtml() {
        RestClient client = RestClient.create("http://localhost:" + port);

        ResponseEntity<String> response = client.get()
                .uri("/")
                .retrieve()
                .toEntity(String.class);

        assertEquals(200, response.getStatusCode().value());
        MediaType contentType = response.getHeaders().getContentType();
        assertNotNull(contentType);
        assertTrue(contentType.isCompatibleWith(MediaType.TEXT_HTML));

        String body = response.getBody();
        assertNotNull(body);
        assertTrue(body.contains("Smart Logistics &amp; Delivery"));
        assertTrue(body.contains("/app.js"));
    }
}
