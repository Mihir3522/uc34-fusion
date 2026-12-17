package com.amnex.uc34.equipment.approval;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Calls the fusion engine to activate a model version, acting as the approver (their token is forwarded). */
@Component
public class ModelActivationClient {
    private final String baseUrl;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();

    public ModelActivationClient(@Value("${uc34.fusion-engine-url:http://fusion-engine:8000}") String baseUrl) {
        this.baseUrl = baseUrl;
    }

    /** @return the HTTP status from the fusion engine, or 503 when it cannot be reached. */
    public int activate(String version, String bearerToken) {
        String path = "/ai/v1/models/" + URLEncoder.encode(version, StandardCharsets.UTF_8) + "/activate";
        HttpRequest req = HttpRequest.newBuilder(URI.create(baseUrl + path)).timeout(Duration.ofSeconds(15))
                .header("Authorization", "Bearer " + bearerToken)
                .POST(HttpRequest.BodyPublishers.noBody()).build();
        try {
            return http.send(req, HttpResponse.BodyHandlers.discarding()).statusCode();
        } catch (IOException e) {
            return 503;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return 503;
        }
    }
}
