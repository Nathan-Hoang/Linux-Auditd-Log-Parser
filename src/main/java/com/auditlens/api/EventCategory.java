package com.auditlens.api;

public enum EventCategory {
    EXECUTION("Execution", "EX"), AUTHENTICATION("Authentication", "AU"),
    FILE_SYSTEM("File system", "FS"), SYSTEM("System", "SY"), OTHER("Other", "OT");

    private final String label;
    private final String abbreviation;
    EventCategory(String label, String abbreviation) { this.label = label; this.abbreviation = abbreviation; }
    public String label() { return label; }
    public String abbreviation() { return abbreviation; }
    @Override public String toString() { return label; }
}
