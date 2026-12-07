package ru.bridge360.http;

import com.fasterxml.jackson.databind.JsonNode;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

public final class JsonBody {

    private static final int MAX_TEXT_LENGTH = 255;
    private static final int MAX_REASON_LENGTH = 1000;
    private static final int MAX_AMOUNT_INTEGER_DIGITS = 17;

    private final JsonNode node;
    private final List<String> errors = new ArrayList<>();

    private JsonBody(JsonNode node) {
        this.node = node;
    }

    public static JsonBody parse(byte[] body) {
        if (body.length == 0) {
            throw ApiException.badRequest("Тело запроса должно быть JSON-объектом");
        }
        JsonNode node = Json.read(body);
        if (node == null || !node.isObject()) {
            throw ApiException.badRequest("Тело запроса должно быть JSON-объектом");
        }
        return new JsonBody(node);
    }

    public static JsonBody parseOptional(byte[] body) {
        if (body.length == 0) {
            return new JsonBody(Json.read("{}".getBytes()));
        }
        return parse(body);
    }

    public String text(String field) {
        return text(field, MAX_TEXT_LENGTH);
    }

    public String optionalReason(String field) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull()) {
            return null;
        }
        if (!value.isTextual()) {
            errors.add(field + ": должно быть строкой");
            return null;
        }
        String result = trim(value.textValue());
        if (result.length() > MAX_REASON_LENGTH) {
            errors.add(field + ": длина не должна превышать " + MAX_REASON_LENGTH + " символов");
            return null;
        }
        return result.isEmpty() ? null : result;
    }

    public Integer nonNegativeInt(String field) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull()) {
            errors.add(field + ": обязательное поле");
            return null;
        }
        if (!value.isIntegralNumber() || !value.canConvertToInt()) {
            errors.add(field + ": должно быть целым числом");
            return null;
        }
        int result = value.intValue();
        if (result < 0) {
            errors.add(field + ": должно быть не меньше 0");
            return null;
        }
        return result;
    }

    public BigDecimal positiveAmount(String field) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull()) {
            errors.add(field + ": обязательное поле");
            return null;
        }
        if (!value.isNumber()) {
            errors.add(field + ": должно быть числом");
            return null;
        }
        BigDecimal amount = value.decimalValue();
        if (amount.signum() <= 0) {
            errors.add(field + ": должно быть положительным числом");
            return null;
        }
        BigDecimal normalized = amount.stripTrailingZeros();
        if (normalized.scale() > 2) {
            errors.add(field + ": допускается не более двух знаков после запятой");
            return null;
        }
        if (normalized.precision() - normalized.scale() > MAX_AMOUNT_INTEGER_DIGITS) {
            errors.add(field + ": слишком большое значение");
            return null;
        }
        return normalized.setScale(Math.max(normalized.scale(), 0));
    }

    public Long positiveId(String field) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull()) {
            errors.add(field + ": обязательное поле");
            return null;
        }
        if (!value.isIntegralNumber() || !value.canConvertToLong() || value.longValue() <= 0) {
            errors.add(field + ": должно быть положительным целым числом");
            return null;
        }
        return value.longValue();
    }

    public void validate() {
        if (!errors.isEmpty()) {
            throw new ApiException(400, "Некорректные входные данные", errors);
        }
    }

    private static String trim(String value) {
        int start = 0;
        int end = value.length();
        while (start < end && isSpace(value.charAt(start))) {
            start++;
        }
        while (end > start && isSpace(value.charAt(end - 1))) {
            end--;
        }
        return value.substring(start, end);
    }

    private static boolean isSpace(char c) {
        return Character.isWhitespace(c) || Character.isSpaceChar(c);
    }

    private String text(String field, int maxLength) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull()) {
            errors.add(field + ": обязательное поле");
            return null;
        }
        if (!value.isTextual()) {
            errors.add(field + ": должно быть строкой");
            return null;
        }
        String result = trim(value.textValue());
        if (result.isEmpty()) {
            errors.add(field + ": не должно быть пустым");
            return null;
        }
        if (result.length() > maxLength) {
            errors.add(field + ": длина не должна превышать " + maxLength + " символов");
            return null;
        }
        return result;
    }
}
