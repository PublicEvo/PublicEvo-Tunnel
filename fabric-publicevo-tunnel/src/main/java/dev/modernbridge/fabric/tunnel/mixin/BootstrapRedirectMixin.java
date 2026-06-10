package dev.modernbridge.fabric.tunnel.mixin;

import dev.modernbridge.fabric.tunnel.PublicEvoTunnel;
import io.netty.bootstrap.Bootstrap;
import io.netty.channel.ChannelFuture;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.SocketAddress;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = Bootstrap.class, remap = false)
public abstract class BootstrapRedirectMixin {
    @Inject(
        method = "connect(Ljava/lang/String;I)Lio/netty/channel/ChannelFuture;",
        at = @At("HEAD"),
        cancellable = true,
        remap = false
    )
    private void publicevoTunnel$connectHost(String inetHost, int inetPort, CallbackInfoReturnable<ChannelFuture> cir) {
        InetSocketAddress redirect = PublicEvoTunnel.redirectAddressFor(inetHost, inetPort);
        if (redirect != null) {
            cir.setReturnValue(self().connect(redirect));
        }
    }

    @Inject(
        method = "connect(Ljava/net/InetAddress;I)Lio/netty/channel/ChannelFuture;",
        at = @At("HEAD"),
        cancellable = true,
        remap = false
    )
    private void publicevoTunnel$connectInetAddress(
        InetAddress inetHost,
        int inetPort,
        CallbackInfoReturnable<ChannelFuture> cir
    ) {
        if (inetHost == null) {
            return;
        }
        InetSocketAddress redirect = PublicEvoTunnel.redirectAddressFor(inetHost.getHostName(), inetPort);
        if (redirect != null) {
            cir.setReturnValue(self().connect(redirect));
        }
    }

    @Inject(
        method = "connect(Ljava/net/SocketAddress;)Lio/netty/channel/ChannelFuture;",
        at = @At("HEAD"),
        cancellable = true,
        remap = false
    )
    private void publicevoTunnel$connectSocketAddress(
        SocketAddress remoteAddress,
        CallbackInfoReturnable<ChannelFuture> cir
    ) {
        InetSocketAddress redirect = redirectFor(remoteAddress);
        if (redirect != null) {
            cir.setReturnValue(self().connect(redirect));
        }
    }

    @Inject(
        method = "connect(Ljava/net/SocketAddress;Ljava/net/SocketAddress;)Lio/netty/channel/ChannelFuture;",
        at = @At("HEAD"),
        cancellable = true,
        remap = false
    )
    private void publicevoTunnel$connectSocketAddressWithLocal(
        SocketAddress remoteAddress,
        SocketAddress localAddress,
        CallbackInfoReturnable<ChannelFuture> cir
    ) {
        InetSocketAddress redirect = redirectFor(remoteAddress);
        if (redirect != null) {
            cir.setReturnValue(self().connect(redirect, localAddress));
        }
    }

    private static InetSocketAddress redirectFor(SocketAddress remoteAddress) {
        if (!(remoteAddress instanceof InetSocketAddress inetSocketAddress)) {
            return null;
        }
        return PublicEvoTunnel.redirectAddressFor(inetSocketAddress);
    }

    private Bootstrap self() {
        return (Bootstrap) (Object) this;
    }
}
