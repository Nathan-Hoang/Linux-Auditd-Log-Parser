package com.auditlens.api;

public enum EventOutcome {
    SUCCESS("Success"), FAILURE("Failure"), UNKNOWN("Unknown");
    private final String label;
    EventOutcome(String label) { this.label = label; }
    public String label() { return label; }
    @Override public String toString() { return label; }
}
