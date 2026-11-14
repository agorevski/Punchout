/*
 * Haymaker privacy shim (original code, not Google's library). MediaPipe Tasks' RemoteLoggingClient is the
 * only user of Google datatransport (Clearcut usage-stats logging). app/build.gradle.kts excludes the real
 * datatransport artifacts and these no-op classes satisfy the linkage, so no telemetry is queued or stored.
 * Signatures must match transport-api 3.0 / transport-runtime 3.1 / transport-backend-cct 3.1.
 */
package com.google.android.datatransport;

public final class Encoding {
    private final String name;

    private Encoding(String name) { this.name = name; }

    public static Encoding of(String name) { return new Encoding(name); }

    public String getName() { return name; }
}
