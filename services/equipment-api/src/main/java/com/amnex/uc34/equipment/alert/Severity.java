package com.amnex.uc34.equipment.alert;

public enum Severity {
    MINOR, MAJOR, CRITICAL;

    public static Severity of(double minHealth) {
        if (minHealth < 30) {
            return CRITICAL;
        }
        return minHealth < 60 ? MAJOR : MINOR;
    }
}
