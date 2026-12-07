package ru.bridge360.domain;

import com.fasterxml.jackson.annotation.JsonValue;

public enum ApplicationStatus {
    PROPOSED("proposed"),
    ACCEPTED("accepted"),
    REJECTED("rejected"),
    OFFER_CONFIRMED("offer_confirmed"),
    STARTED("started");

    private final String code;

    ApplicationStatus(String code) {
        this.code = code;
    }

    @JsonValue
    public String code() {
        return code;
    }

    public static ApplicationStatus fromCode(String code) {
        for (ApplicationStatus status : values()) {
            if (status.code.equals(code)) {
                return status;
            }
        }
        throw new IllegalArgumentException("Unknown application status: " + code);
    }
}
