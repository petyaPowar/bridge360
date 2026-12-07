package ru.bridge360.http;

@FunctionalInterface
public interface Handler {

    Response handle(Request request);
}
