package dev.modernbridge.fabric.tunnel;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.http.HttpClient;
import java.util.Objects;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.atomic.AtomicBoolean;
import org.slf4j.Logger;

public final class LocalTunnelServer implements AutoCloseable {
    private final TunnelClientConfig config;
    private final Logger logger;
    private final AtomicBoolean running = new AtomicBoolean(false);
    private ServerSocket serverSocket;
    private ExecutorService executor;
    private Thread acceptThread;
    private HttpClient httpClient;

    public LocalTunnelServer(TunnelClientConfig config, Logger logger) {
        this.config = Objects.requireNonNull(config, "config");
        this.logger = Objects.requireNonNull(logger, "logger");
    }

    public synchronized void start() throws Exception {
        if (!running.compareAndSet(false, true)) {
            return;
        }

        httpClient = TunnelHttpClientFactory.create(config);
        executor = Executors.newCachedThreadPool(new NamedThreadFactory("PublicEvoTunnelConnection"));

        serverSocket = new ServerSocket();
        serverSocket.setReuseAddress(true);
        serverSocket.bind(config.localAddress());

        acceptThread = new Thread(this::acceptLoop, "PublicEvoTunnelAccept");
        acceptThread.setDaemon(true);
        acceptThread.start();

        logger.info("Listening locally on {}", localAddress());
        logger.info("Forwarding each connection to {}", config.remoteUri());
        if (config.trustAll()) {
            logger.info("TLS verification is disabled for the PublicEvo WSS tunnel.");
        }
    }

    public InetSocketAddress localAddress() {
        ServerSocket socket = serverSocket;
        if (socket == null) {
            return config.localAddress();
        }
        return new InetSocketAddress(socket.getInetAddress().getHostAddress(), socket.getLocalPort());
    }

    @Override
    public synchronized void close() {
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
                executor.execute(new WebSocketTunnelConnection(socket, config, httpClient, logger));
            } catch (IOException e) {
                if (running.get()) {
                    logger.warn("Tunnel accept failed", e);
                }
            }
        }
    }

    private static final class NamedThreadFactory implements ThreadFactory {
        private final String name;

        private NamedThreadFactory(String name) {
            this.name = name;
        }

        @Override
        public Thread newThread(Runnable runnable) {
            Thread thread = new Thread(runnable, name);
            thread.setDaemon(true);
            return thread;
        }
    }
}
