package com.holysweet.sweetbusiness.valuation;

import com.holysweet.sweetbusiness.util.Constants;

public final class ValueMath {

    private ValueMath() {}

    public static boolean isUsable(double value) {
        return Double.isFinite(value) && value > 0;
    }

    public static boolean isCheaper(double candidate, double existing) {
        return existing - candidate > Constants.VALUE_EPSILON;
    }

    public static boolean isEquivalent(double first, double second) {
        return Math.abs(first - second) <= Constants.VALUE_EPSILON;
    }
}
