package ru.bridge360.http;

import java.nio.charset.StandardCharsets;
import java.util.Map;

public record Response(int status, String contentType, byte[] body, Map<String, String> headers) {

    public static Response ok(Object value) {
        return json(200, value);
    }

    public static Response created(Object value) {
        return json(201, value);
    }

    public static Response json(int status, Object value) {
        return new Response(status, "application/json; charset=utf-8", Json.write(value), Map.of());
    }

    public static Response csv(String content, String fileName) {
        return new Response(200, "text/csv; charset=utf-8", content.getBytes(StandardCharsets.UTF_8),
                Map.of("Content-Disposition", "attachment; filename=\"" + fileName + "\""));
    }
}
