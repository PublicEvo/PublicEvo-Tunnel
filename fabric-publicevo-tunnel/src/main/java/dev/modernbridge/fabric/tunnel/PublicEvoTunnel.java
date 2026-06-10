package dev.modernbridge.fabric.tunnel;

import java.net.InetSocketAddress;
import java.net.URI;
import java.util.Locale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class PublicEvoTunnel {
    public static final String PUBLIC_HOST = "publicevo.online";
    public static final int MINECRAFT_PORT = 25565;
    public static final int TUNNEL_PORT = 8443;
    public static final String TUNNEL_PATH = "/modernbridge";
    public static final URI REMOTE_URI =
        URI.create("wss://" + PUBLIC_HOST + ":" + TUNNEL_PORT + TUNNEL_PATH);

    private static final Logger LOGGER = LoggerFactory.getLogger("PublicEvoTunnel");
    private static final Object LOCK = new Object();
    private static LocalTunnelServer server;
    private static boolean startAttempted;

    private PublicEvoTunnel() {
    }

    public static InetSocketAddress redirectAddressFor(String host, int port) {
        if (!isPublicEvoTarget(host, port)) {
            return null;
        }

        LocalTunnelServer started = ensureStarted();
        return started != null ? started.localAddress() : null;
    }

    public static InetSocketAddress redirectAddressFor(InetSocketAddress address) {
        if (address == null) {
            return null;
        }
        return redirectAddressFor(address.getHostString(), address.getPort());
    }

    public static LocalTunnelServer ensureStarted() {
        synchronized (LOCK) {
            if (server != null) {
                return server;
            }
            if (startAttempted) {
                return null;
            }
            startAttempted = true;

            try {
                TunnelClientConfig config = new TunnelClientConfig(
                    REMOTE_URI,
                    new InetSocketAddress("127.0.0.1", 0),
                    true,
                    TunnelClientConfig.DEFAULT_CHUNK_BYTES,
                    TunnelClientConfig.DEFAULT_CONNECT_TIMEOUT_MS
                );
                LocalTunnelServer localServer = new LocalTunnelServer(config, LOGGER);
                localServer.start();
                server = localServer;
                Runtime.getRuntime().addShutdownHook(new Thread(localServer::close, "PublicEvoTunnelShutdown"));
                LOGGER.info("PublicEvo tunnel ready: {}:{} -> {} via {}",
                    PUBLIC_HOST, MINECRAFT_PORT, localServer.localAddress(), REMOTE_URI);
                return localServer;
            } catch (Exception e) {
                LOGGER.warn("Failed to start PublicEvo tunnel; falling back to direct connection", e);
                return null;
            }
        }
    }

    private static boolean isPublicEvoTarget(String host, int port) {
        if (port != MINECRAFT_PORT || host == null || host.isBlank()) {
            return false;
        }
        String normalized = host.trim().toLowerCase(Locale.ROOT);
        while (normalized.endsWith(".")) {
            normalized = normalized.substring(0, normalized.length() - 1);
        }
        return normalized.equals(PUBLIC_HOST);
    }
}
