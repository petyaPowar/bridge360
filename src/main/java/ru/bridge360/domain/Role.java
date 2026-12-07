package ru.bridge360.domain;

import java.util.Arrays;
import java.util.Optional;

public enum Role {
    RECRUITER("recruiter"),
    COMPANY("company");

    private final String code;

    Role(String code) {
        this.code = code;
    }

    public String code() {
        return code;
    }

    public static Optional<Role> fromCode(String code) {
        return Arrays.stream(values()).filter(r -> r.code.equals(code)).findFirst();
    }
}
