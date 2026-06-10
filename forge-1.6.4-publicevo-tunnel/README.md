## PublicEvo Tunnel Forge 1.6.4 Mod

Client-side Forge/FML mod for Minecraft `1.6.4`.

Requires Java `8+`.

Player setup:

1. Install Forge for Minecraft `1.6.4`.
2. Put `publicevo-tunnel-forge164-0.1.0.jar` into `.minecraft/mods`.
3. Start the game.
4. Add the normal server address:

```text
publicevo.online:25565
```

No config file, JVM argument, or local proxy command is needed.

What it does:

- starts a local tunnel inside the Minecraft client process;
- redirects only legacy Java socket connections to `publicevo.online:25565`;
- connects to `wss://publicevo.online:8443/modernbridge`;
- leaves all other multiplayer servers untouched.

Build:

```bash
mvn -q -DskipTests package -f client-mods/forge-1.6.4-publicevo-tunnel/pom.xml
```

The distributable jar is:

```text
client-mods/forge-1.6.4-publicevo-tunnel/target/publicevo-tunnel-forge164-0.1.0.jar
```
