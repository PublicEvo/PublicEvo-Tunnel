# PublicEvo Tunnel Client Mods

Клиентские моды, которые позволяют игрокам подключаться к `publicevo.online:25565` как обычно, но отправляют заблокированный Minecraft TCP-трафик через зашифрованный WSS-туннель.

## Поддерживаемые клиенты

| Лоадер | Minecraft | Java | Проект |
| --- | --- | --- | --- |
| Forge/FML | `1.6.4` | `8+` | `forge-1.6.4-publicevo-tunnel/` |
| Fabric | stable `1.20` - `26.1.2` | `17+` | `fabric-publicevo-tunnel/` |

## Как это работает

Мод запускает небольшой локальный туннель прямо внутри процесса Minecraft. Когда клиент пытается подключиться к `publicevo.online:25565`, только это подключение перенаправляется в локальный туннель.

Туннель открывает соединение:

```text
wss://publicevo.online:8443/modernbridge
```

После этого Minecraft-пакеты идут через зашифрованное WebSocket-соединение до hosted ModernBridge proxy. Другие multiplayer-серверы мод не трогает.

## Установка игроку

1. Установить нужный loader: Forge для `1.6.4`, Fabric для современных клиентов.
2. Положить подходящий jar в `.minecraft/mods`.
3. Добавить сервер в Minecraft как обычно:

```text
publicevo.online:25565
```

Никаких config-файлов, JVM-аргументов, локальных proxy-приложений или параметров launcher не нужно.

## Сборка

Запускать из корня репозитория:

```bash
gradlew -p client-mods/fabric-publicevo-tunnel build
mvn -q -DskipTests package -f client-mods/forge-1.6.4-publicevo-tunnel/pom.xml
```

Готовые файлы:

```text
client-mods/fabric-publicevo-tunnel/build/libs/publicevo-tunnel-fabric-0.1.0.jar
client-mods/fabric-publicevo-tunnel/build/versioned/
client-mods/forge-1.6.4-publicevo-tunnel/target/publicevo-tunnel-forge164-0.1.0.jar
```
