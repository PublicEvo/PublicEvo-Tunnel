package dev.modernbridge.forge164;

import java.net.InetSocketAddress;

final class LegacyTunnelConfig {
    static final String PUBLIC_HOST = "publicevo.online";
    static final int MINECRAFT_PORT = 25565;
    static final int TUNNEL_PORT = 8443;
    static final String TUNNEL_PATH = "/modernbridge";
    static final int CHUNK_BYTES = 8192;
    static final int CONNECT_TIMEOUT_MS = 10000;

    private LegacyTunnelConfig() {
    }

    static InetSocketAddress targetAddress() {
        return InetSocketAddress.createUnresolved(PUBLIC_HOST, MINECRAFT_PORT);
    }

    static InetSocketAddress localBindAddress() {
        return new InetSocketAddress("127.0.0.1", 0);
    }
}
