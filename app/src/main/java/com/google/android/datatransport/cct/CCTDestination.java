/*
 * Haymaker privacy shim (original code, not Google's library). MediaPipe Tasks' RemoteLoggingClient is the
 * only user of Google datatransport (Clearcut usage-stats logging). app/build.gradle.kts excludes the real
 * datatransport artifacts and these no-op classes satisfy the linkage, so no telemetry is queued or stored.
 * Signatures must match transport-api 3.0 / transport-runtime 3.1 / transport-backend-cct 3.1.
 */
package com.google.android.datatransport.cct;

import com.google.android.datatransport.runtime.Destination;

public final class CCTDestination implements Destination {
    public static final CCTDestination INSTANCE = new CCTDestination();
    public static final CCTDestination LEGACY_INSTANCE = INSTANCE;

    private CCTDestination() {}
}
