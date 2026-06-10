## PublicEvo Tunnel Fabric Mod

Client-side Fabric mod for stable Minecraft releases from `1.20` through `26.1.2`.

Player setup:

1. Install Fabric Loader for your Minecraft version.
2. Put either `publicevo-tunnel-fabric-0.1.0.jar` or the matching versioned copy into `.minecraft/mods`.
3. Start the game.
4. Add the normal server address:

```text
publicevo.online:25565
```

No config file, JVM argument, or local proxy command is needed.

What it does:

- starts a local tunnel inside the Minecraft client process;
- redirects only Netty connections to `publicevo.online:25565`;
- connects to `wss://publicevo.online:8443/modernbridge`;
- leaves all other multiplayer servers untouched.

Build:

```bash
./ViaProxyBeta2Release/gradlew -p client-mods/fabric-publicevo-tunnel build
```

The distributable jar is:

```text
client-mods/fabric-publicevo-tunnel/build/libs/publicevo-tunnel-fabric-0.1.0.jar
```

Version-named copies are also generated in:

```text
client-mods/fabric-publicevo-tunnel/build/versioned/
```
