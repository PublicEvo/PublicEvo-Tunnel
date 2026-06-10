package dev.modernbridge.forge164;

import java.io.ByteArrayOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.security.SecureRandom;
import java.security.cert.X509Certificate;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;

final class LegacyWebSocketTunnelConnection implements Runnable {
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final int OPCODE_CONTINUATION = 0x0;
    private static final int OPCODE_BINARY = 0x2;
    private static final int OPCODE_CLOSE = 0x8;
    private static final int OPCODE_PING = 0x9;
    private static final int OPCODE_PONG = 0xA;
    private static final int MAX_FRAME_BYTES = 16 * 1024 * 1024;
    private static final char[] BASE64 =
        "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/".toCharArray();

    private final Socket localSocket;
    private final AtomicBoolean closing = new AtomicBoolean(false);
    private Socket remoteSocket;
    private OutputStream remoteOut;
    private OutputStream localOut;

    LegacyWebSocketTunnelConnection(Socket localSocket) {
        this.localSocket = localSocket;
    }

    @Override
    public void run() {
        Thread remoteReader = null;
        try {
            connectRemote();
            localOut = localSocket.getOutputStream();

            remoteReader = new Thread(new Runnable() {
                @Override
                public void run() {
                    pumpRemoteToLocal();
                }
            }, "PublicEvoTunnelRemoteReader");
            remoteReader.setDaemon(true);
            remoteReader.start();

            pumpLocalToRemote();
        } catch (Exception e) {
            if (!closing.get()) {
                LegacyPublicEvoTunnel.log("Tunnel connection failed: " + e);
            }
        } finally {
            sendCloseQuietly();
            closeBoth();
            if (remoteReader != null) {
                try {
                    remoteReader.join(250L);
                } catch (InterruptedException ignored) {
                    Thread.currentThread().interrupt();
                }
            }
        }
    }

    private void connectRemote() throws Exception {
        SSLContext context = SSLContext.getInstance("TLS");
        context.init(null, new TrustManager[] { new TrustAllX509TrustManager() }, RANDOM);
        SSLSocketFactory factory = context.getSocketFactory();

        Socket plainSocket = new Socket();
        plainSocket.setTcpNoDelay(true);
        plainSocket.connect(
            new InetSocketAddress(LegacyTunnelConfig.PUBLIC_HOST, LegacyTunnelConfig.TUNNEL_PORT),
            LegacyTunnelConfig.CONNECT_TIMEOUT_MS
        );

        SSLSocket sslSocket = (SSLSocket) factory.createSocket(
            plainSocket,
            LegacyTunnelConfig.PUBLIC_HOST,
            LegacyTunnelConfig.TUNNEL_PORT,
            true
        );
        sslSocket.setTcpNoDelay(true);
        sslSocket.setSoTimeout(LegacyTunnelConfig.CONNECT_TIMEOUT_MS);
        sslSocket.startHandshake();
        sslSocket.setSoTimeout(0);
        remoteSocket = sslSocket;

        InputStream remoteIn = remoteSocket.getInputStream();
        remoteOut = remoteSocket.getOutputStream();
        writeHandshake(remoteOut);
        String response = readHttpHeaders(remoteIn);
        if (!response.startsWith("HTTP/1.1 101") && !response.startsWith("HTTP/1.0 101")) {
            throw new IOException("WSS upgrade failed: " + firstHeaderLine(response));
        }
    }

    private void pumpLocalToRemote() throws IOException {
        byte[] buffer = new byte[LegacyTunnelConfig.CHUNK_BYTES];
        InputStream localIn = localSocket.getInputStream();
        while (!closing.get()) {
            int read = localIn.read(buffer);
            if (read < 0) {
                return;
            }
            OutputStream out = remoteOut;
            if (out == null) {
                return;
            }
            synchronized (out) {
                writeFrame(out, OPCODE_BINARY, buffer, 0, read);
            }
        }
    }

    private void pumpRemoteToLocal() {
        try {
            InputStream remoteIn = remoteSocket.getInputStream();
            while (!closing.get()) {
                Frame frame = readFrame(remoteIn);
                if (frame.opcode == OPCODE_BINARY || frame.opcode == OPCODE_CONTINUATION) {
                    OutputStream out = localOut;
                    if (out != null) {
                        synchronized (out) {
                            out.write(frame.payload);
                            out.flush();
                        }
                    }
                } else if (frame.opcode == OPCODE_PING) {
                    OutputStream out = remoteOut;
                    if (out != null) {
                        synchronized (out) {
                            writeFrame(out, OPCODE_PONG, frame.payload, 0, frame.payload.length);
                        }
                    }
                } else if (frame.opcode == OPCODE_CLOSE) {
                    return;
                }
            }
        } catch (IOException e) {
            if (!closing.get()) {
                LegacyPublicEvoTunnel.log("Remote tunnel read failed: " + e);
            }
        } finally {
            closeBoth();
        }
    }

    private static void writeHandshake(OutputStream out) throws IOException {
        byte[] nonce = new byte[16];
        RANDOM.nextBytes(nonce);
        String key = base64Encode(nonce);
        String hostHeader = LegacyTunnelConfig.PUBLIC_HOST + ":" + LegacyTunnelConfig.TUNNEL_PORT;
        String request = "GET " + LegacyTunnelConfig.TUNNEL_PATH + " HTTP/1.1\r\n"
            + "Host: " + hostHeader + "\r\n"
            + "Upgrade: websocket\r\n"
            + "Connection: Upgrade\r\n"
            + "Sec-WebSocket-Key: " + key + "\r\n"
            + "Sec-WebSocket-Version: 13\r\n"
            + "\r\n";
        out.write(request.getBytes("US-ASCII"));
        out.flush();
    }

    private static String readHttpHeaders(InputStream in) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        int matched = 0;
        int[] marker = new int[] { '\r', '\n', '\r', '\n' };
        while (buffer.size() < 16384) {
            int value = in.read();
            if (value < 0) {
                throw new EOFException("EOF before WSS upgrade response");
            }
            buffer.write(value);
            if (value == marker[matched]) {
                matched++;
                if (matched == marker.length) {
                    return new String(buffer.toByteArray(), "US-ASCII");
                }
            } else {
                matched = value == marker[0] ? 1 : 0;
            }
        }
        throw new IOException("WSS upgrade response is too large");
    }

    private static String base64Encode(byte[] bytes) {
        StringBuilder encoded = new StringBuilder(((bytes.length + 2) / 3) * 4);
        for (int i = 0; i < bytes.length; i += 3) {
            int b0 = bytes[i] & 0xFF;
            int b1 = i + 1 < bytes.length ? bytes[i + 1] & 0xFF : 0;
            int b2 = i + 2 < bytes.length ? bytes[i + 2] & 0xFF : 0;

            encoded.append(BASE64[b0 >>> 2]);
            encoded.append(BASE64[((b0 & 0x03) << 4) | (b1 >>> 4)]);
            encoded.append(i + 1 < bytes.length ? BASE64[((b1 & 0x0F) << 2) | (b2 >>> 6)] : '=');
            encoded.append(i + 2 < bytes.length ? BASE64[b2 & 0x3F] : '=');
        }
        return encoded.toString();
    }

    private static String firstHeaderLine(String response) {
        int lineEnd = response.indexOf('\n');
        if (lineEnd < 0) {
            return response.trim();
        }
        return response.substring(0, lineEnd).trim();
    }

    private static Frame readFrame(InputStream in) throws IOException {
        int first = in.read();
        if (first < 0) {
            throw new EOFException("remote WebSocket closed");
        }
        int second = readUnsignedByte(in);
        int opcode = first & 0x0F;
        boolean masked = (second & 0x80) != 0;
        long length = second & 0x7F;
        if (length == 126L) {
            length = readUnsignedShort(in);
        } else if (length == 127L) {
            length = readUnsignedLong(in);
        }
        if (length > MAX_FRAME_BYTES) {
            throw new IOException("WebSocket frame too large: " + length);
        }

        byte[] mask = null;
        if (masked) {
            mask = readFully(in, 4);
        }

        byte[] payload = readFully(in, (int) length);
        if (masked) {
            for (int i = 0; i < payload.length; i++) {
                payload[i] = (byte) (payload[i] ^ mask[i & 3]);
            }
        }

        return new Frame(opcode, payload);
    }

    private static void writeFrame(OutputStream out, int opcode, byte[] payload, int offset, int length)
        throws IOException {
        out.write(0x80 | (opcode & 0x0F));
        if (length <= 125) {
            out.write(0x80 | length);
        } else if (length <= 65535) {
            out.write(0x80 | 126);
            out.write((length >>> 8) & 0xFF);
            out.write(length & 0xFF);
        } else {
            out.write(0x80 | 127);
            long frameLength = length;
            for (int shift = 56; shift >= 0; shift -= 8) {
                out.write((int) ((frameLength >>> shift) & 0xFF));
            }
        }

        byte[] mask = new byte[4];
        RANDOM.nextBytes(mask);
        out.write(mask);

        for (int i = 0; i < length; i++) {
            out.write(payload[offset + i] ^ mask[i & 3]);
        }
        out.flush();
    }

    private static int readUnsignedByte(InputStream in) throws IOException {
        int value = in.read();
        if (value < 0) {
            throw new EOFException("unexpected EOF");
        }
        return value;
    }

    private static int readUnsignedShort(InputStream in) throws IOException {
        int high = readUnsignedByte(in);
        int low = readUnsignedByte(in);
        return (high << 8) | low;
    }

    private static long readUnsignedLong(InputStream in) throws IOException {
        long value = 0L;
        for (int i = 0; i < 8; i++) {
            value = (value << 8) | readUnsignedByte(in);
        }
        if (value < 0L) {
            throw new IOException("negative WebSocket frame length");
        }
        return value;
    }

    private static byte[] readFully(InputStream in, int length) throws IOException {
        byte[] bytes = new byte[length];
        int offset = 0;
        while (offset < length) {
            int read = in.read(bytes, offset, length - offset);
            if (read < 0) {
                throw new EOFException("unexpected EOF");
            }
            offset += read;
        }
        return bytes;
    }

    private void sendCloseQuietly() {
        OutputStream out = remoteOut;
        if (out == null) {
            return;
        }
        try {
            synchronized (out) {
                writeFrame(out, OPCODE_CLOSE, new byte[0], 0, 0);
            }
        } catch (IOException ignored) {
            // Connection is already gone.
        }
    }

    private void closeBoth() {
        if (!closing.compareAndSet(false, true)) {
            return;
        }
        closeQuietly(localSocket);
        closeQuietly(remoteSocket);
    }

    private static void closeQuietly(Socket socket) {
        if (socket == null) {
            return;
        }
        try {
            socket.close();
        } catch (IOException ignored) {
            // Already closed.
        }
    }

    private static final class Frame {
        private final int opcode;
        private final byte[] payload;

        private Frame(int opcode, byte[] payload) {
            this.opcode = opcode;
            this.payload = payload;
        }
    }

    private static final class TrustAllX509TrustManager implements X509TrustManager {
        @Override
        public void checkClientTrusted(X509Certificate[] chain, String authType) {
        }

        @Override
        public void checkServerTrusted(X509Certificate[] chain, String authType) {
        }

        @Override
        public X509Certificate[] getAcceptedIssuers() {
            return new X509Certificate[0];
        }
    }
}
