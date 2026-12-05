package com.holysweet.sweetbusiness.util;

import java.util.concurrent.CancellationException;

public final class CalculationCancellation {

    private CalculationCancellation() {}

    public static void check() {
        if (Thread.currentThread().isInterrupted()) throw new CancellationException("Economy calculation cancelled");
    }
}
