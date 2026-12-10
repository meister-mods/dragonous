# Dragonous

English | [Korean](README.kr.md)

Dragonous is a Minecraft 1.20.1 Forge mod about dragons and magic.

## Summoning the animals

These passive animals spawn only when summoned. Use the following commands in a world with cheats enabled.

| Animal | Summon command | Movement |
| --- | --- | --- |
| Dragon | `/summon dragonous:dragon` | Walks on four legs |
| Drake | `/summon dragonous:drake` | Walks on four legs |
| Sky Dragon | `/summon dragonous:sky_dragon` | Hovers and flies |
| Wyvern | `/summon dragonous:wyvern` | Walks on its hind legs |

The default model is the adult (stage 5). To inspect a younger model, use a command such as `/summon dragonous:wyvern ~ ~ ~ {GrowthStage:1}`. Each animal keeps its selected stage from 1 to 5.

## Painting the animals

Sneak and right-click an animal with an empty main hand. On **Palettes**, select **Base**, **Back** or **Markings**, then choose Tide (slate blue), Amber (sandstone) or Jade (sage green). New animals have a Tide base, a Jade back and Tide stripes.

![Dragon paint menu with three color slots and an ivory-horned preview](docs/images/paint-en.png)

The back color blends into the base along the flanks. Stripes and spots follow the coat over the shoulders and hips, fading down the upper legs. On the legless Sky Dragon, they follow the curve of the body and fade toward the belly. Wing bones and membranes draw from the same colors. Horns have an ivory-white base with soft shading.

On **Pattern**, select mackerel stripes, jaguar rosettes, fissures, fern fronds, diamonds or mosaic. Changing the pattern keeps the three selected colors. Drag the preview to inspect the wings and back, then press **Apply**. Painting is free at every growth stage.

For example, `/summon dragonous:wyvern ~ ~ ~ {GrowthStage:2,Palettes:{base:"tide",back:"jade",markings:"amber"},Pattern:"jaguar"}` summons a young wyvern with a slate-blue body, a sage back and warm amber rosettes. Existing animals keep their pattern. Their old body and two back palettes supply the new slots, with Ember mapped to Amber and Amethyst to Tide.

## Development

The project uses JDK 17 and Forge 47.4.10. Run the Gradle Wrapper from the project root to build the mod or launch it in a development environment.

| Command | Purpose |
| --- | --- |
| `./gradlew build` | Build the distributable mod JAR in `build/libs/` |
| `./gradlew runClient` | Launch the development client with Dragonous loaded |
| `./gradlew runServer` | Launch a dedicated development server |

On Windows, use `.\gradlew.bat` in place of `./gradlew`.
