package ru.bridge360;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;

final class ApiClient {

    static final String[] RECRUITER = {"X-Role", "recruiter"};
    static final String[] C1 = {"X-Role", "company", "X-Company-Id", "1"};
    static final String[] C2 = {"X-Role", "company", "X-Company-Id", "2"};

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final HttpClient client = HttpClient.newHttpClient();
    private final String baseUrl;

    ApiClient(int port) {
        this.baseUrl = "http://localhost:" + port;
    }

    Result get(String path, String... headers) {
        return send("GET", path, null, headers);
    }

    Result post(String path, String body, String... headers) {
        return send("POST", path, body, headers);
    }

    Result send(String method, String path, String body, String... headers) {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(baseUrl + path))
                .method(method, body == null
                        ? HttpRequest.BodyPublishers.noBody()
                        : HttpRequest.BodyPublishers.ofString(body));
        if (headers.length > 0) {
            builder.headers(headers);
        }
        try {
            HttpResponse<String> response = client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
            return new Result(response.statusCode(), response.body(),
                    response.headers().firstValue("Content-Type").orElse(""));
        } catch (IOException e) {
            throw new IllegalStateException(e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    record Result(int status, String body, String contentType) {

        JsonNode json() {
            try {
                return MAPPER.readTree(body);
            } catch (IOException e) {
                throw new IllegalStateException("Not JSON: " + body, e);
            }
        }

        long id(String field) {
            return json().get(field).asLong();
        }

        List<Long> ids(String arrayField, String idField) {
            List<Long> result = new ArrayList<>();
            json().get(arrayField).forEach(node -> result.add(node.get(idField).asLong()));
            return result;
        }
    }
}
