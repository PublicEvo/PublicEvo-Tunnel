package dev.modernbridge.forge164;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.atomic.AtomicBoolean;

final class LegacyLocalTunnelServer {
    private final AtomicBoolean running = new AtomicBoolean(false);
    private ServerSocket serverSocket;
    private ExecutorService executor;
    private Thread acceptThread;

    synchronized void start() throws IOException {
        if (!running.compareAndSet(false, true)) {
            return;
        }

        executor = Executors.newCachedThreadPool(new NamedThreadFactory());
        serverSocket = new ServerSocket();
        serverSocket.setReuseAddress(true);
        serverSocket.bind(LegacyTunnelConfig.localBindAddress());

        acceptThread = new Thread(new Runnable() {
            @Override
            public void run() {
                acceptLoop();
            }
        }, "PublicEvoTunnelAccept");
        acceptThread.setDaemon(true);
        acceptThread.start();

        LegacyPublicEvoTunnel.log("Listening locally on " + localAddress());
    }

    InetSocketAddress localAddress() {
        ServerSocket socket = serverSocket;
        if (socket == null) {
            return LegacyTunnelConfig.localBindAddress();
        }
        return new InetSocketAddress(socket.getInetAddress().getHostAddress(), socket.getLocalPort());
    }

    synchronized void close() {
        if (!running.compareAndSet(true, false)) {
            return;
        }

        if (serverSocket != null) {
            try {
                serverSocket.close();
            } catch (IOException ignored) {
                // Already closed.
            }
        }

        if (executor != null) {
            executor.shutdownNow();
        }
    }

    private void acceptLoop() {
        while (running.get()) {
            try {
                Socket socket = serverSocket.accept();
                socket.setTcpNoDelay(true);
                executor.execute(new LegacyWebSocketTunnelConnection(socket));
            } catch (IOException e) {
                if (running.get()) {
                    LegacyPublicEvoTunnel.log("Tunnel accept failed: " + e);
                }
            }
        }
    }

    private static final class NamedThreadFactory implements ThreadFactory {
        @Override
        public Thread newThread(Runnable runnable) {
            Thread thread = new Thread(runnable, "PublicEvoTunnelConnection");
            thread.setDaemon(true);
            return thread;
        }
    }
}
