/*
 * Haymaker privacy shim (original code, not Google's library). MediaPipe Tasks' RemoteLoggingClient is the
 * only user of Google datatransport (Clearcut usage-stats logging). app/build.gradle.kts excludes the real
 * datatransport artifacts and these no-op classes satisfy the linkage, so no telemetry is queued or stored.
 * Signatures must match transport-api 3.0 / transport-runtime 3.1 / transport-backend-cct 3.1.
 */
package com.google.android.datatransport.runtime;

import android.content.Context;
import com.google.android.datatransport.Encoding;
import com.google.android.datatransport.Transformer;
import com.google.android.datatransport.Transport;
import com.google.android.datatransport.TransportFactory;

public class TransportRuntime {
    private static final TransportRuntime INSTANCE = new TransportRuntime();
    private static final Transport<Object> DROP = event -> { };
    private static final TransportFactory FACTORY = new TransportFactory() {
        @SuppressWarnings("unchecked")
        @Override public <T> Transport<T> getTransport(String name, Class<T> type, Transformer<T, byte[]> t) { return (Transport<T>) DROP; }

        @SuppressWarnings("unchecked")
        @Override public <T> Transport<T> getTransport(String name, Class<T> type, Encoding e, Transformer<T, byte[]> t) { return (Transport<T>) DROP; }
    };

    public static void initialize(Context context) { }

    public static TransportRuntime getInstance() { return INSTANCE; }

    public TransportFactory newFactory(String backendName) { return FACTORY; }

    public TransportFactory newFactory(Destination destination) { return FACTORY; }
}
