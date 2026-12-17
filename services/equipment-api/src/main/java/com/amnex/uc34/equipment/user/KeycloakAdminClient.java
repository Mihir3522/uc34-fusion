package com.amnex.uc34.equipment.user;

import com.amnex.uc34.equipment.common.Json;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Thin client for the Keycloak Admin REST API. Users and their roles live in Keycloak (the identity
 * provider); this service manages them with its own service account (client credentials), which holds
 * only the realm-management roles manage-users, view-users and query-users.
 */
@Component
public class KeycloakAdminClient {
    private final String baseUrl;
    private final String realm;
    private final String clientId;
    private final String clientSecret;
    private final Json json;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
    private volatile String token;
    private volatile long tokenExpiresAtMs;

    public KeycloakAdminClient(Json json,
                               @Value("${uc34.keycloak.admin-url:http://keycloak:8080/auth}") String baseUrl,
                               @Value("${uc34.keycloak.realm:uc34}") String realm,
                               @Value("${uc34.keycloak.admin-client-id:uc34-admin-svc}") String clientId,
                               @Value("${uc34.keycloak.admin-client-secret:}") String clientSecret) {
        this.json = json;
        this.baseUrl = baseUrl;
        this.realm = realm;
        this.clientId = clientId;
        this.clientSecret = clientSecret;
    }

    /** Result of a call: HTTP status, body and the Location header (set when a user is created). */
    public record Reply(int status, String body, String location) {
        public boolean ok() {
            return status >= 200 && status < 300;
        }
    }

    public List<Map<String, Object>> users() {
        return json.listOfMaps(require(call("GET", "/users?max=500&briefRepresentation=true", null)).body());
    }

    public Map<String, Object> user(String id) {
        return json.mapOf(require(call("GET", "/users/" + enc(id), null)).body());
    }

    public List<Map<String, Object>> usersWithRole(String role) {
        return json.listOfMaps(require(call("GET", "/roles/" + enc(role) + "/users?max=500", null)).body());
    }

    public List<Map<String, Object>> rolesOf(String userId) {
        return json.listOfMaps(require(call("GET", "/users/" + enc(userId) + "/role-mappings/realm", null)).body());
    }

    public Map<String, Object> role(String name) {
        return json.mapOf(require(call("GET", "/roles/" + enc(name), null)).body());
    }

    /** @return the new user's id */
    public String createUser(Map<String, Object> representation) {
        Reply r = call("POST", "/users", json.write(representation));
        if (r.status() == 409) {
            throw new IllegalArgumentException("a user with this username or email already exists");
        }
        require(r);
        String loc = r.location() == null ? "" : r.location();
        return loc.substring(loc.lastIndexOf('/') + 1);
    }

    public void updateUser(String id, Map<String, Object> patch) {
        require(call("PUT", "/users/" + enc(id), json.write(patch)));
    }

    public void resetPassword(String id, String password, boolean temporary) {
        require(call("PUT", "/users/" + enc(id) + "/reset-password",
                json.write(Map.of("type", "password", "value", password, "temporary", temporary))));
    }

    public void addRoles(String id, List<Map<String, Object>> roles) {
        if (!roles.isEmpty()) {
            require(call("POST", "/users/" + enc(id) + "/role-mappings/realm", json.write(roles)));
        }
    }

    public void removeRoles(String id, List<Map<String, Object>> roles) {
        if (!roles.isEmpty()) {
            require(call("DELETE", "/users/" + enc(id) + "/role-mappings/realm", json.write(roles)));
        }
    }

    public void logoutUser(String id) {
        call("POST", "/users/" + enc(id) + "/logout", null);
    }

    private Reply require(Reply r) {
        if (!r.ok()) {
            throw new IllegalStateException("identity provider returned " + r.status());
        }
        return r;
    }

    private Reply call(String method, String path, String body) {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(baseUrl + "/admin/realms/" + realm + path))
                .timeout(Duration.ofSeconds(10)).header("Authorization", "Bearer " + accessToken());
        HttpRequest.BodyPublisher pub = body == null ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofString(body);
        if (body != null) {
            b.header("Content-Type", "application/json");
        }
        HttpRequest req = b.method(method, pub).build();
        try {
            HttpResponse<String> res = http.send(req, HttpResponse.BodyHandlers.ofString());
            return new Reply(res.statusCode(), res.body(), res.headers().firstValue("Location").orElse(null));
        } catch (IOException e) {
            throw new IllegalStateException("identity provider is unreachable");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("identity provider is unreachable");
        }
    }

    private synchronized String accessToken() {
        long now = System.currentTimeMillis();
        if (token != null && now < tokenExpiresAtMs - 10_000) {
            return token;
        }
        String form = "grant_type=client_credentials&client_id=" + enc(clientId) + "&client_secret=" + enc(clientSecret);
        HttpRequest req = HttpRequest.newBuilder(
                        URI.create(baseUrl + "/realms/" + realm + "/protocol/openid-connect/token"))
                .timeout(Duration.ofSeconds(10)).header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(form)).build();
        try {
            HttpResponse<String> res = http.send(req, HttpResponse.BodyHandlers.ofString());
            if (res.statusCode() != 200) {
                throw new IllegalStateException("user management is not configured (service account refused)");
            }
            Map<String, Object> m = json.mapOf(res.body());
            token = String.valueOf(m.get("access_token"));
            Object exp = m.get("expires_in");
            tokenExpiresAtMs = now + (exp instanceof Number n ? n.longValue() : 60) * 1000;
            return token;
        } catch (IOException e) {
            throw new IllegalStateException("identity provider is unreachable");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("identity provider is unreachable");
        }
    }

    private static String enc(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8).replace("+", "%20");
    }
}
