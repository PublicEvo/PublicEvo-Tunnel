package dev.modernbridge.fabric.tunnel;

import java.net.InetSocketAddress;
import java.net.URI;

public record TunnelClientConfig(
    URI remoteUri,
    InetSocketAddress localAddress,
    boolean trustAll,
    int chunkBytes,
    int connectTimeoutMs
) {
    public static final int DEFAULT_CHUNK_BYTES = 8192;
    public static final int DEFAULT_CONNECT_TIMEOUT_MS = 10000;

    public TunnelClientConfig {
        if (remoteUri == null) {
            throw new IllegalArgumentException("remoteUri is required");
        }
        String scheme = remoteUri.getScheme();
        if (!"wss".equalsIgnoreCase(scheme) && !"ws".equalsIgnoreCase(scheme)) {
            throw new IllegalArgumentException("remoteUri must start with wss:// or ws://");
        }
        if (localAddress == null) {
            throw new IllegalArgumentException("localAddress is required");
        }
        if (chunkBytes <= 0) {
            throw new IllegalArgumentException("chunkBytes must be positive");
        }
        if (connectTimeoutMs <= 0) {
            throw new IllegalArgumentException("connectTimeoutMs must be positive");
        }
    }
}
