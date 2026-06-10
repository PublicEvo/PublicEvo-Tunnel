package dev.modernbridge.forge164;

import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import cpw.mods.fml.common.network.NetworkMod;

@Mod(modid = "publicevotunnel", name = "PublicEvo Tunnel", version = "0.1.1")
@NetworkMod(clientSideRequired = true, serverSideRequired = false)
public final class PublicEvoTunnelMod {
    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        LegacyPublicEvoTunnel.ensureInstalled();
    }
}
