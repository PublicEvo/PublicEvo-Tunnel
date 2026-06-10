package dev.modernbridge.forge164;

import cpw.mods.fml.common.Mod;

@Mod(modid = "publicevo_tunnel", name = "PublicEvo Tunnel", version = "0.1.0")
public final class PublicEvoTunnelMod {
    public PublicEvoTunnelMod() {
        LegacyPublicEvoTunnel.ensureInstalled();
    }
}
