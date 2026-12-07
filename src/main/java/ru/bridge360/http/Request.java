package ru.bridge360.http;

import ru.bridge360.domain.Caller;

import java.util.Map;
import java.util.function.Supplier;

public final class Request {

    private final Map<String, String> pathParams;
    private final byte[] body;
    private final Supplier<Caller> callerSupplier;

    public Request(Map<String, String> pathParams, byte[] body, Supplier<Caller> callerSupplier) {
        this.pathParams = pathParams;
        this.body = body;
        this.callerSupplier = callerSupplier;
    }

    public long id(String name) {
        String raw = pathParams.get(name);
        if (raw != null && raw.matches("[1-9][0-9]{0,17}")) {
            return Long.parseLong(raw);
        }
        throw ApiException.badRequest("Идентификатор в пути должен быть положительным целым числом: " + raw);
    }

    public JsonBody json() {
        return JsonBody.parse(body);
    }

    public JsonBody optionalJson() {
        return JsonBody.parseOptional(body);
    }

    public Caller caller() {
        return callerSupplier.get();
    }
}
