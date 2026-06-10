package dev.modernbridge.forge164;

import java.net.InetSocketAddress;
import java.net.SocketImpl;
import java.net.SocketImplFactory;

final class RedirectingSocketImplFactory implements SocketImplFactory {
    private final InetSocketAddress targetAddress;
    private final InetSocketAddress localTunnelAddress;

    RedirectingSocketImplFactory(InetSocketAddress targetAddress, InetSocketAddress localTunnelAddress) {
        this.targetAddress = targetAddress;
        this.localTunnelAddress = localTunnelAddress;
    }

    @Override
    public SocketImpl createSocketImpl() {
        return new RedirectingSocketImpl(targetAddress, localTunnelAddress);
    }
}
