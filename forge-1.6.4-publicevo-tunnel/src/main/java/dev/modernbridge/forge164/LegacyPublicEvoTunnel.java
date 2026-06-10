package dev.modernbridge.forge164;

import java.net.Socket;
import java.util.concurrent.atomic.AtomicBoolean;

final class LegacyPublicEvoTunnel {
    private static final AtomicBoolean INSTALLED = new AtomicBoolean(false);
    private static volatile LegacyLocalTunnelServer localServer;

    private LegacyPublicEvoTunnel() {
    }

    static void ensureInstalled() {
        if (!INSTALLED.compareAndSet(false, true)) {
            return;
        }

        LegacyLocalTunnelServer server = null;
        try {
            server = new LegacyLocalTunnelServer();
            server.start();
            localServer = server;
            Socket.setSocketImplFactory(new RedirectingSocketImplFactory(
                LegacyTunnelConfig.targetAddress(),
                server.localAddress()
            ));
            Runtime.getRuntime().addShutdownHook(new Thread(new Runnable() {
                @Override
                public void run() {
                    LegacyLocalTunnelServer active = localServer;
                    if (active != null) {
                        active.close();
                    }
                }
            }, "PublicEvoTunnelShutdown"));

            log("Forge 1.6.4 tunnel ready: " + LegacyTunnelConfig.PUBLIC_HOST + ":"
                + LegacyTunnelConfig.MINECRAFT_PORT + " -> " + server.localAddress()
                + " via wss://" + LegacyTunnelConfig.PUBLIC_HOST + ":"
                + LegacyTunnelConfig.TUNNEL_PORT + LegacyTunnelConfig.TUNNEL_PATH);
        } catch (Throwable t) {
            if (server != null) {
                server.close();
                localServer = null;
            }
            log("Failed to install tunnel; PublicEvo will use the normal direct connection. " + t);
            t.printStackTrace();
        }
    }

    static void log(String message) {
        System.out.println("[PublicEvoTunnel] " + message);
    }
}
