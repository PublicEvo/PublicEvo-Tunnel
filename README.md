# PublicEvo Tunnel Client Mods

Client-side mods that let players connect to `publicevo.online:25565` normally, while the blocked Minecraft TCP traffic is carried through an encrypted WSS tunnel.

## Supported Clients

| Loader | Minecraft | Java | Project |
| --- | --- | --- | --- |
| Forge/FML | `1.6.4` | `8+` | `forge-1.6.4-publicevo-tunnel/` |
| Fabric | stable `1.20` through `26.1.2` | `17+` | `fabric-publicevo-tunnel/` |

## How It Works

The mod starts a small local tunnel inside the Minecraft process. When the client tries to connect to `publicevo.online:25565`, only that connection is redirected into the local tunnel.

The tunnel opens:

```text
wss://publicevo.online:8443/modernbridge
```

Minecraft packets are then passed through that encrypted WebSocket connection to the hosted ModernBridge proxy. Other multiplayer servers are not touched.

## Player Install

1. Install the right loader for the Minecraft version: Forge for `1.6.4`, Fabric for modern clients.
2. Drop the matching jar into `.minecraft/mods`.
3. Add the server in Minecraft as usual:

```text
publicevo.online:25565
```

No config file, JVM argument, local proxy app, or launcher parameter is needed.

## Build

Run from the repository root:

```bash
./ViaProxyBeta2Release/gradlew -p client-mods/fabric-publicevo-tunnel build
mvn -q -DskipTests package -f client-mods/forge-1.6.4-publicevo-tunnel/pom.xml
```

Build outputs:

```text
client-mods/fabric-publicevo-tunnel/build/libs/publicevo-tunnel-fabric-0.1.0.jar
client-mods/fabric-publicevo-tunnel/build/versioned/
client-mods/forge-1.6.4-publicevo-tunnel/target/publicevo-tunnel-forge164-0.1.0.jar
```
