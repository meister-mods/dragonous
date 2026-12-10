# Dragonous

English | [Korean](README.kr.md)

Dragonous is a Minecraft 1.20.1 Forge mod about dragons and magic.

## The Dragon Wilds

Craft a **Wilds Charm** with a compass, an ender pearl and an amethyst shard in any arrangement. Use it in the Overworld to enter the Dragon Wilds, then use the same charm in the Wilds to return to your departure point.

The Dragon Wilds (`dragonous:dragon_wilds`) use Overworld terrain and biomes. When new land generates, groups of two to four dragons of the same species can settle on dry ground. Each group remembers a spot as the center of its territory. The adults share a base color and a back color, with individual differences in the markings. Stripes and spots follow the flanks and upper legs. The wings draw from the same colors, and the horns are ivory.

![A group of Sky Dragons from the same nest on a hillside in the Dragon Wilds](docs/images/dragon-wilds.png)

## Around a nest

Dragons are neutral. You can walk past them, but striking one or looking directly at it for two uninterrupted seconds within 16 blocks provokes it. A solid wall or looking away breaks the stare. Dragons usually roam within 24 blocks of their nest. If either the dragon or its target goes beyond 40 blocks from the nest, it breaks off pursuit. Creative and spectator players can observe safely.

## Spawn eggs

The creative inventory’s **Spawn Eggs** tab contains all four species. An egg uses the spot where its dragon appears as the nest. In worlds with cheats, you can also summon a particular species.

| Species | Spawn egg | Summon command |
| --- | --- | --- |
| Dragon | Dragon Spawn Egg | `/summon dragonous:dragon` |
| Drake | Drake Spawn Egg | `/summon dragonous:drake` |
| Sky Dragon | Sky Dragon Spawn Egg | `/summon dragonous:sky_dragon` |
| Wyvern | Wyvern Spawn Egg | `/summon dragonous:wyvern` |

Eggs summon adults. To test a younger model, specify a growth stage from 1 to 5, for example `/summon dragonous:wyvern ~ ~ ~ {GrowthStage:2}`. Previously saved dragons retain their coats and adopt their current location as a nest if they lack one.

## Development

The project uses JDK 17 and Forge 47.4.10. Run the Gradle Wrapper from the project root to build the mod or launch it in a development environment.

| Command | Purpose |
| --- | --- |
| `./gradlew build` | Build the distributable mod JAR in `build/libs/` |
| `./gradlew runClient` | Launch the development client with Dragonous loaded |
| `./gradlew runServer` | Launch a dedicated development server |

On Windows, use `.\gradlew.bat` in place of `./gradlew`.
