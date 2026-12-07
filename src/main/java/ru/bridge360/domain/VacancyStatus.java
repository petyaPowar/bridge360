package ru.bridge360.domain;

import com.fasterxml.jackson.annotation.JsonValue;

public enum VacancyStatus {
    OPEN("open"),
    CLOSED("closed");

    private final String code;

    VacancyStatus(String code) {
        this.code = code;
    }

    @JsonValue
    public String code() {
        return code;
    }

    public static VacancyStatus fromCode(String code) {
        for (VacancyStatus status : values()) {
            if (status.code.equals(code)) {
                return status;
            }
        }
        throw new IllegalArgumentException("Unknown vacancy status: " + code);
    }
}
