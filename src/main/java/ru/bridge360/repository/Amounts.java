package ru.bridge360.repository;

import java.math.BigDecimal;

final class Amounts {

    private Amounts() {
    }

    static BigDecimal normalize(BigDecimal value) {
        BigDecimal stripped = value.stripTrailingZeros();
        return stripped.scale() < 0 ? stripped.setScale(0) : stripped;
    }
}
