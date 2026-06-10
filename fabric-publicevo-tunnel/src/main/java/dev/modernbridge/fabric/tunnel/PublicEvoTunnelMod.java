package dev.modernbridge.fabric.tunnel;

import net.fabricmc.api.ClientModInitializer;

public final class PublicEvoTunnelMod implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        PublicEvoTunnel.ensureStarted();
    }
}
