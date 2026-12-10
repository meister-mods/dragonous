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

Sneak and right-click an animal with an empty main hand. On **Palettes**, choose a body part on the left and a color palette on the right. Each animal has five independent palette slots and one pattern.

![Painting a dragon with separate palettes for its body, wing membranes, back and horns](docs/images/paint-en.png)

| Palette slot | Area |
| --- | --- |
| Body | Hide, belly and legs |
| Wing | Wing membranes, or the side plates on the wingless drake |
| Back base | Main dorsal scales and armor |
| Back markings | Dorsal markings and accent scales |
| Horns | Horns, claws and crest tips |

Each slot can use Tide, Amber, Ember, Jade or Amethyst. On **Pattern**, select mackerel stripes, jaguar rosettes, fissures, fern fronds, diamonds or mosaic. Changing the pattern keeps all five palettes. Drag the preview to inspect the wings and back, then press **Apply** to save the look. Painting is free at every growth stage.

For example, `/summon dragonous:wyvern ~ ~ ~ {GrowthStage:2,Palettes:{body:"tide",wing:"amethyst",back_primary:"amber",back_secondary:"ember",horn:"jade"},Pattern:"jaguar"}` summons a young wyvern with purple wings, an amber back, ember-colored markings and jade horns.

## Development

The project uses JDK 17 and Forge 47.4.10. Run the Gradle Wrapper from the project root to build the mod or launch it in a development environment.

| Command | Purpose |
| --- | --- |
| `./gradlew build` | Build the distributable mod JAR in `build/libs/` |
| `./gradlew runClient` | Launch the development client with Dragonous loaded |
| `./gradlew runServer` | Launch a dedicated development server |

On Windows, use `.\gradlew.bat` in place of `./gradlew`.
