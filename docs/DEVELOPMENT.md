# Developing Dragonous

[Dragonous](../README.md) · English | [한국어](DEVELOPMENT.kr.md)

## Build and run

The mod targets Minecraft 1.20.1 and Forge 47.4.10 on JDK 17. Run the Gradle Wrapper from the repository root. On Windows, use `.\gradlew.bat` for the commands below.

| Command | Purpose |
| --- | --- |
| `./gradlew build` | Build the distributable JAR in `build/libs/` |
| `./gradlew runClient` | Start the development client with Dragonous loaded |
| `./gradlew runServer` | Start a dedicated development server |
| `./gradlew runGameTestServer` | Test dragon combat, AI and resident reputation on a dedicated Forge server |

Development runs include Just Enough Items (JEI) 15.20.0.129 by default. Use `./gradlew runClient -PenableJei=false` to start the client without JEI, or pass the same flag to `runGameTestServer` to test the dedicated server.

Each push to `master` builds the mod and runs Forge GameTests both with and without JEI on GitHub Actions. Download the playable JAR from the successful run’s `dragonous-mod` artifact.

After each Java source change, run the repository's formatter with JDK 21's `java`. Use JDK 17 for the build and game.

```sh
rg --files src -g '*.java' -0 | xargs -0 java -jar .agent/google-java-format-1.37.0-all-deps.jar --replace
```

## Item textures

Give each new item a texture that reflects its purpose, using vanilla's 16×16 pixels per frame. Place the PNG in `assets/dragonous/textures/item/` and reference it from the item's model in `assets/dragonous/models/item/`.

To add a JEI information page for an item, put a description under `item.dragonous.<item_id>.jei` in both language files. JEI picks up vanilla crafting recipes from the recipe data.

## Award dragon affinity

When a mission or friendly interaction succeeds, adjust the participating player's score once on the logical server thread. Pass a positive amount for a reward. The method returns the updated score, clamped to the range −100 through +100.

```java
DragonReputation.get(server).adjust(player.getUUID(), reward);
```

Import `io.github.meistermods.dragonous.reputation.DragonReputation`. The server keeps the scores in the world's Overworld data storage, shared by all dimensions. Each player has a separate entry keyed by UUID.

Dragon AI uses each player's current score during pursuit and the post-penalty score when deciding whether to retaliate. The thresholds are in the [gameplay guide](GAMEPLAY.md).

## Personal trust and temperament

Friendly actions run in the dragon's server-side interaction handler. Its entity NBT stores trust and the next eligible game tick per player UUID under `Bonds`. Wild founders derive their six temperament scores from their UUID. The field guide reads the trust entry for its viewer. Extend the `dragonous:dragon_offerings` item tag to add foods.

An egg stores both parents’ UUIDs, appearance, six temperament scores and nine combat scores in `Parents`. The hatchling saves those scores in `Temperament` and `CombatTraits`, and its natal nest and parent IDs in `BirthFamily`. Both sets of scores use the range calculation in `DragonInheritance`. Older parent records derive missing combat scores from that parent's UUID. Eggs without parent records, including blank Creative eggs, use their shell and band colors.

The server-side clutch block entity updates each placed egg’s `IncubationSeconds` and calls the shared hatch routine at 1,200 seconds. The item and block store the same egg data. Young dragons persist their elapsed server ticks in the current stage as `StageTicks`. The four successive intervals are 24,000, 72,000, 120,000 and 168,000 ticks.

Sky Dragons and Wyverns store the invited player’s UUID in the optional entity NBT field `CompanionPlayer`. The server resolves that UUID in the dragon’s current dimension. Movement and combat use the player’s current position and combat events. During escort, `Nest` retains the dragon’s home coordinates. For a dragon born from an egg, this is the hatch site.

## Dragon combat

Combat baselines and stage multipliers live in `DragonCombatStats`. Pass a stage from 1 to 5 to `DragonAnimal.setGrowthStage` on the server to preserve a living dragon's health percentage when changing its stage. The registered attributes synchronize to tracking clients. `dragonous:magic_damage` controls the direct damage of every breath, and the `dragonous:is_magic` damage type tag classifies incoming magic. [Combat reference](DRAGON_COMBAT.md)

## Hamlet residents

`HamletResident` extends the vanilla `Villager`. For resident-specific rewards, use a native reputation event on the server, such as `level.onReputationEvent(ReputationEventType.TRADE, player, resident)`. The resident's own gossip storage handles weights, decay and persistence. The reputation menu sends the viewing player's total and five contributions through vanilla menu data slots.

`ResidentRelations` handles firsthand witnesses across cultures. `VillagerGossipMixin` limits verbal exchange and delegates foreign murder witnesses to the same line-of-sight check used for wounds. When updating Forge or Minecraft, run the two-direction gossip and witness GameTests with the new mappings.
