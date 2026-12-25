package com.hrroundtrainer.service;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Small rounding helpers so scores in API responses always have at most one decimal.
 */
final class Scores {

    private Scores() {
    }

    static double round1(double value) {
        return BigDecimal.valueOf(value).setScale(1, RoundingMode.HALF_UP).doubleValue();
    }

    static double average(int clarity, int structure, int length) {
        return round1((clarity + structure + length) / 3.0);
    }
}
