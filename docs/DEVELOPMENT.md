# Developing Dragonous

[Dragonous](../README.md) · English | [한국어](DEVELOPMENT.kr.md)

## Build and run

The mod targets Minecraft 1.20.1 and Forge 47.4.10 on JDK 17. Run the Gradle Wrapper from the repository root. On Windows, use `.\gradlew.bat` for the commands below.

| Command | Purpose |
| --- | --- |
| `./gradlew build` | Build the distributable JAR in `build/libs/` |
| `./gradlew runClient` | Start the development client with Dragonous loaded |
| `./gradlew runServer` | Start a dedicated development server |
| `./gradlew runGameTestServer` | Run multiplayer affinity regression tests on a dedicated Forge server |

## Award dragon affinity

When a mission or friendly interaction succeeds, adjust the participating player's score once on the logical server thread. Pass a positive amount for a reward. The method returns the updated score, clamped to the range −100 through +100.

```java
DragonReputation.get(server).adjust(player.getUUID(), reward);
```

Import `io.github.meistermods.dragonous.reputation.DragonReputation`. The server keeps the scores in the world's Overworld data storage, shared by all dimensions. Each player has a separate entry keyed by UUID.

## Test affinity-dependent behavior

Run `./gradlew runGameTestServer` when changing dragon targeting or score adjustments. Check the exact thresholds −50, −30, +30 and +50 with two players near the same dragon. Change a score during pursuit to exercise the 40-block nest boundary and the switch to peaceful behavior at +50.

A surviving dragon decides whether to retaliate after the server credits the hit to its attacker. Keep the +52 → +50 and +50 → +48 cases separate when testing this order. The expected reactions at every score are in the [gameplay guide](GAMEPLAY.md).
