package com.auditlens.app;

/** Separate launcher permits the JavaFX Maven plugin to run a non-modular project. */
public final class Launcher {
    private Launcher() { }
    public static void main(String[] args) { AuditLensApp.main(args); }
}
