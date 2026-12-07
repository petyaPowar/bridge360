package ru.bridge360.http;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import ru.bridge360.domain.Caller;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Function;
import java.util.logging.Level;
import java.util.logging.Logger;

public final class HttpApi {

    private static final Logger LOG = Logger.getLogger(HttpApi.class.getName());

    private final Router router;
    private final Function<HttpExchange, Caller> callerResolver;
    private HttpServer server;
    private ExecutorService executor;

    public HttpApi(Router router, Function<HttpExchange, Caller> callerResolver) {
        this.router = router;
        this.callerResolver = callerResolver;
    }

    public void start(int port) throws IOException {
        server = HttpServer.create(new InetSocketAddress(port), 0);
        executor = Executors.newFixedThreadPool(16);
        server.setExecutor(executor);
        server.createContext("/", this::handle);
        server.start();
    }

    public int port() {
        return server.getAddress().getPort();
    }

    public void stop() {
        server.stop(0);
        executor.shutdownNow();
    }

    private void handle(HttpExchange exchange) throws IOException {
        Response response;
        try {
            byte[] body;
            try (InputStream in = exchange.getRequestBody()) {
                body = in.readAllBytes();
            }
            Router.Match match = router.match(exchange.getRequestMethod(), exchange.getRequestURI().getPath());
            Request request = new Request(match.params(), body, () -> callerResolver.apply(exchange));
            response = match.handler().handle(request);
        } catch (ApiException e) {
            response = Response.json(e.status(), new ErrorBody(e.getMessage(), e.details()));
        } catch (RuntimeException e) {
            LOG.log(Level.SEVERE, "Unhandled error", e);
            response = Response.json(500, new ErrorBody("Внутренняя ошибка сервера", List.of()));
        }
        send(exchange, response);
    }

    private static void send(HttpExchange exchange, Response response) throws IOException {
        exchange.getResponseHeaders().set("Content-Type", response.contentType());
        response.headers().forEach((name, value) -> exchange.getResponseHeaders().set(name, value));
        exchange.sendResponseHeaders(response.status(), response.body().length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(response.body());
        }
    }

    private record ErrorBody(
            @JsonProperty("error") String error,
            @JsonInclude(JsonInclude.Include.NON_EMPTY) @JsonProperty("details") List<String> details) {
    }
}
