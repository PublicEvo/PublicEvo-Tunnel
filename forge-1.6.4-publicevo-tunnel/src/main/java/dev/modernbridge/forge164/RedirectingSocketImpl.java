package dev.modernbridge.forge164;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketAddress;
import java.net.SocketException;
import java.net.SocketImpl;
import java.net.SocketOptions;
import java.net.StandardSocketOptions;
import java.nio.channels.Channels;
import java.nio.channels.SocketChannel;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

final class RedirectingSocketImpl extends SocketImpl {
    private final InetSocketAddress targetAddress;
    private final InetSocketAddress localTunnelAddress;
    private final Map<Integer, Object> pendingOptions = new HashMap<Integer, Object>();
    private SocketChannel channel;
    private Socket delegateSocket;
    private InputStream inputStream;
    private OutputStream outputStream;
    private volatile InetAddress resolvedTargetAddress;

    RedirectingSocketImpl(InetSocketAddress targetAddress, InetSocketAddress localTunnelAddress) {
        this.targetAddress = targetAddress;
        this.localTunnelAddress = localTunnelAddress;
    }

    @Override
    protected void create(boolean stream) throws IOException {
        if (!stream) {
            throw new SocketException("PublicEvo tunnel supports stream sockets only");
        }
        ensureChannel();
    }

    @Override
    protected void connect(String host, int port) throws IOException {
        connectHost(host, port, 0);
    }

    @Override
    protected void connect(InetAddress address, int port) throws IOException {
        connectHost(address.getHostName(), port, 0);
    }

    @Override
    protected void connect(SocketAddress address, int timeout) throws IOException {
        if (!(address instanceof InetSocketAddress)) {
            throw new SocketException("Unsupported socket address: " + address);
        }
        InetSocketAddress inet = (InetSocketAddress) address;
        connectHost(inet.getHostString(), inet.getPort(), timeout);
    }

    @Override
    protected void bind(InetAddress host, int port) throws IOException {
        ensureChannel();
        delegateSocket.bind(new InetSocketAddress(host, port));
        localport = delegateSocket.getLocalPort();
    }

    @Override
    protected void listen(int backlog) throws IOException {
        throw new SocketException("Server sockets are not supported by PublicEvo tunnel SocketImpl");
    }

    @Override
    protected void accept(SocketImpl socket) throws IOException {
        throw new SocketException("Server sockets are not supported by PublicEvo tunnel SocketImpl");
    }

    @Override
    protected InputStream getInputStream() throws IOException {
        ensureChannel();
        if (inputStream == null) {
            inputStream = Channels.newInputStream(channel);
        }
        return inputStream;
    }

    @Override
    protected OutputStream getOutputStream() throws IOException {
        ensureChannel();
        if (outputStream == null) {
            outputStream = Channels.newOutputStream(channel);
        }
        return outputStream;
    }

    @Override
    protected int available() throws IOException {
        InputStream in = inputStream;
        return in != null ? in.available() : 0;
    }

    @Override
    protected void close() throws IOException {
        if (channel != null) {
            channel.close();
        }
    }

    @Override
    protected void sendUrgentData(int data) throws IOException {
        throw new SocketException("Urgent data is not supported by PublicEvo tunnel SocketImpl");
    }

    @Override
    public void setOption(int optID, Object value) throws SocketException {
        pendingOptions.put(Integer.valueOf(optID), value);
        if (delegateSocket != null) {
            applyOption(optID, value);
        }
    }

    @Override
    public Object getOption(int optID) throws SocketException {
        if (delegateSocket == null) {
            return pendingOptions.get(Integer.valueOf(optID));
        }

        switch (optID) {
            case SocketOptions.TCP_NODELAY:
                return Boolean.valueOf(delegateSocket.getTcpNoDelay());
            case SocketOptions.SO_KEEPALIVE:
                return Boolean.valueOf(delegateSocket.getKeepAlive());
            case SocketOptions.SO_REUSEADDR:
                return Boolean.valueOf(delegateSocket.getReuseAddress());
            case SocketOptions.SO_TIMEOUT:
                return Integer.valueOf(delegateSocket.getSoTimeout());
            case SocketOptions.SO_LINGER:
                return Integer.valueOf(delegateSocket.getSoLinger());
            case SocketOptions.SO_SNDBUF:
                return Integer.valueOf(delegateSocket.getSendBufferSize());
            case SocketOptions.SO_RCVBUF:
                return Integer.valueOf(delegateSocket.getReceiveBufferSize());
            case SocketOptions.SO_BINDADDR:
                return delegateSocket.getLocalAddress();
            default:
                return pendingOptions.get(Integer.valueOf(optID));
        }
    }

    @Override
    protected void shutdownInput() throws IOException {
        if (channel != null) {
            channel.shutdownInput();
        }
    }

    @Override
    protected void shutdownOutput() throws IOException {
        if (channel != null) {
            channel.shutdownOutput();
        }
    }

    private void connectHost(String host, int port, int timeout) throws IOException {
        ensureChannel();
        boolean redirect = shouldRedirect(host, port);
        InetSocketAddress connectAddress = redirect
            ? localTunnelAddress
            : new InetSocketAddress(host, port);

        if (redirect) {
            LegacyPublicEvoTunnel.log("Redirecting " + host + ":" + port + " -> "
                + localTunnelAddress.getHostString() + ":" + localTunnelAddress.getPort());
        }

        if (timeout > 0) {
            delegateSocket.connect(connectAddress, timeout);
        } else {
            delegateSocket.connect(connectAddress);
        }

        InetSocketAddress originalAddress = InetSocketAddress.createUnresolved(host, port);
        address = originalAddress.getAddress();
        this.port = port;
        localport = delegateSocket.getLocalPort();
    }

    private boolean shouldRedirect(String host, int port) {
        if (port != targetAddress.getPort()) {
            return false;
        }

        String normalizedHost = normalize(host);
        String targetHost = normalize(targetAddress.getHostString());
        if (normalizedHost.equals(targetHost)) {
            return true;
        }

        InetAddress resolved = resolvedTargetAddress;
        if (resolved == null) {
            try {
                resolved = InetAddress.getByName(targetAddress.getHostString());
                resolvedTargetAddress = resolved;
            } catch (IOException ignored) {
                return false;
            }
        }
        return normalizedHost.equals(normalize(resolved.getHostAddress()));
    }

    private void ensureChannel() throws IOException {
        if (channel != null) {
            return;
        }

        channel = SocketChannel.open();
        channel.configureBlocking(true);
        delegateSocket = channel.socket();
        for (Map.Entry<Integer, Object> option : pendingOptions.entrySet()) {
            applyOption(option.getKey().intValue(), option.getValue());
        }
    }

    private void applyOption(int optID, Object value) throws SocketException {
        switch (optID) {
            case SocketOptions.TCP_NODELAY:
                delegateSocket.setTcpNoDelay(asBoolean(value));
                break;
            case SocketOptions.SO_KEEPALIVE:
                delegateSocket.setKeepAlive(asBoolean(value));
                break;
            case SocketOptions.SO_REUSEADDR:
                delegateSocket.setReuseAddress(asBoolean(value));
                break;
            case SocketOptions.SO_TIMEOUT:
                delegateSocket.setSoTimeout(asInt(value));
                break;
            case SocketOptions.SO_LINGER:
                if (value instanceof Boolean && !((Boolean) value).booleanValue()) {
                    delegateSocket.setSoLinger(false, 0);
                } else {
                    int linger = asInt(value);
                    delegateSocket.setSoLinger(linger >= 0, Math.max(0, linger));
                }
                break;
            case SocketOptions.SO_SNDBUF:
                delegateSocket.setSendBufferSize(asInt(value));
                break;
            case SocketOptions.SO_RCVBUF:
                delegateSocket.setReceiveBufferSize(asInt(value));
                break;
            case SocketOptions.SO_OOBINLINE:
                delegateSocket.setOOBInline(asBoolean(value));
                break;
            case SocketOptions.IP_TOS:
                try {
                    channel.setOption(StandardSocketOptions.IP_TOS, Integer.valueOf(asInt(value)));
                } catch (IOException e) {
                    SocketException socketException = new SocketException(e.toString());
                    socketException.initCause(e);
                    throw socketException;
                }
                break;
            default:
                break;
        }
    }

    private static boolean asBoolean(Object value) throws SocketException {
        if (value instanceof Boolean) {
            return ((Boolean) value).booleanValue();
        }
        throw new SocketException("Expected boolean socket option, got " + value);
    }

    private static int asInt(Object value) throws SocketException {
        if (value instanceof Integer) {
            return ((Integer) value).intValue();
        }
        throw new SocketException("Expected integer socket option, got " + value);
    }

    private static String normalize(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }
}
