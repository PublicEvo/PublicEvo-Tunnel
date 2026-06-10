package dev.modernbridge.fabric.tunnel;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Socket;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.nio.ByteBuffer;
import java.time.Duration;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import org.slf4j.Logger;

final class WebSocketTunnelConnection implements Runnable, WebSocket.Listener {
    private final Socket socket;
    private final TunnelClientConfig config;
    private final HttpClient httpClient;
    private final Logger logger;
    private final AtomicBoolean closing = new AtomicBoolean(false);
    private volatile WebSocket webSocket;
    private volatile OutputStream localOut;

    WebSocketTunnelConnection(Socket socket, TunnelClientConfig config, HttpClient httpClient, Logger logger) {
        this.socket = Objects.requireNonNull(socket, "socket");
        this.config = Objects.requireNonNull(config, "config");
        this.httpClient = Objects.requireNonNull(httpClient, "httpClient");
        this.logger = Objects.requireNonNull(logger, "logger");
    }

    @Override
    public void run() {
        logger.debug("Accepted local tunnel connection from {}", socket.getRemoteSocketAddress());
        try (socket) {
            localOut = socket.getOutputStream();
            webSocket = httpClient.newWebSocketBuilder()
                .connectTimeout(Duration.ofMillis(config.connectTimeoutMs()))
                .buildAsync(config.remoteUri(), this)
                .get(config.connectTimeoutMs(), TimeUnit.MILLISECONDS);

            relayLocalToRemote();
        } catch (Exception e) {
            if (!closing.get()) {
                logger.warn("Tunnel connection {} failed", socket.getRemoteSocketAddress(), e);
            }
        } finally {
            closeBoth();
        }
    }

    @Override
    public void onOpen(WebSocket webSocket) {
        webSocket.request(1);
        logger.debug("WSS tunnel connected for {}", socket.getRemoteSocketAddress());
    }

    @Override
    public CompletionStage<?> onBinary(WebSocket webSocket, ByteBuffer data, boolean last) {
        try {
            OutputStream out = localOut;
            if (out != null) {
                byte[] bytes = new byte[data.remaining()];
                data.get(bytes);
                synchronized (out) {
                    out.write(bytes);
                    out.flush();
                }
            }
            webSocket.request(1);
        } catch (IOException e) {
            closeBoth();
        }
        return CompletableFuture.completedFuture(null);
    }

    @Override
    public CompletionStage<?> onClose(WebSocket webSocket, int statusCode, String reason) {
        closeBoth();
        return CompletableFuture.completedFuture(null);
    }

    @Override
    public void onError(WebSocket webSocket, Throwable error) {
        if (!closing.get()) {
            logger.warn("Remote WSS tunnel error for {}", socket.getRemoteSocketAddress(), error);
        }
        closeBoth();
    }

    private void relayLocalToRemote() throws IOException {
        byte[] buffer = new byte[config.chunkBytes()];
        try (InputStream in = socket.getInputStream()) {
            while (!closing.get()) {
                int read = in.read(buffer);
                if (read < 0) {
                    break;
                }
                WebSocket ws = webSocket;
                if (ws == null) {
                    break;
                }
                ws.sendBinary(ByteBuffer.wrap(buffer, 0, read), true).join();
            }
        } catch (CompletionException e) {
            if (!closing.get()) {
                throw e;
            }
        }
    }

    private void closeBoth() {
        if (!closing.compareAndSet(false, true)) {
            return;
        }

        WebSocket ws = webSocket;
        if (ws != null) {
            try {
                ws.sendClose(WebSocket.NORMAL_CLOSURE, "local close");
            } catch (Exception ignored) {
                // Already closed.
            }
        }

        try {
            socket.close();
        } catch (IOException ignored) {
            // Already closed.
        }
    }
}
