package ru.bridge360.http;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public final class Router {

    private final List<Route> routes = new ArrayList<>();

    public Router get(String pattern, Handler handler) {
        return add("GET", pattern, handler);
    }

    public Router post(String pattern, Handler handler) {
        return add("POST", pattern, handler);
    }

    private Router add(String method, String pattern, Handler handler) {
        routes.add(new Route(method, split(pattern), handler));
        return this;
    }

    public Match match(String method, String path) {
        String[] segments = split(path);
        boolean pathKnown = false;
        for (Route route : routes) {
            Optional<Map<String, String>> params = route.bind(segments);
            if (params.isPresent()) {
                pathKnown = true;
                if (route.method.equals(method)) {
                    return new Match(route.handler, params.get());
                }
            }
        }
        if (pathKnown) {
            throw new ApiException(405, "Метод " + method + " не поддерживается для " + path);
        }
        throw ApiException.notFound("Маршрут не найден: " + method + " " + path);
    }

    private static String[] split(String path) {
        String trimmed = path.replaceAll("^/+|/+$", "");
        return trimmed.isEmpty() ? new String[0] : trimmed.split("/");
    }

    public record Match(Handler handler, Map<String, String> params) {
    }

    private record Route(String method, String[] segments, Handler handler) {

        Optional<Map<String, String>> bind(String[] actual) {
            if (actual.length != segments.length) {
                return Optional.empty();
            }
            Map<String, String> params = new HashMap<>();
            for (int i = 0; i < segments.length; i++) {
                String expected = segments[i];
                if (expected.startsWith("{") && expected.endsWith("}")) {
                    params.put(expected.substring(1, expected.length() - 1), actual[i]);
                } else if (!expected.equals(actual[i])) {
                    return Optional.empty();
                }
            }
            return Optional.of(params);
        }
    }
}
