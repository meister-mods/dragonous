# Dragonous gameplay guide

[Dragonous](../README.md) · English | [한국어](GAMEPLAY.kr.md)

## The Dragon Wilds

Craft a **Wilds Charm** with a compass, an ender pearl and an amethyst shard in any arrangement. Use it in the Overworld to enter the Dragon Wilds, then use the same charm in the Wilds to return to your departure point.

The Dragon Wilds (`dragonous:dragon_wilds`) use Overworld terrain and biomes. When new land generates, groups of two to four dragons of the same species can settle on dry ground. Each group remembers a spot as the center of its territory. The adults share a base color and a back color, with individual differences in the markings. Stripes and spots follow the flanks and upper legs. The wings draw from the same colors, and the horns are ivory.

![A group of Sky Dragons from the same nest on a hillside in the Dragon Wilds](images/dragon-wilds.png)

## Around a nest

Dragons usually roam within 24 blocks of their nest. At your starting affinity of **0**, you can walk past one. Hitting it or staring directly at it from within 16 blocks for two uninterrupted seconds provokes it. A solid wall or looking away breaks the stare. Creative and spectator players can observe safely.

## Dragon affinity

Use `/dragonous reputation` to check your own affinity. Any player can run this command, and only you see your result.

Each player starts at **0 affinity** in a world. The score ranges from **−100 to +100** and applies to all four species and all nests. The server saves it with your player UUID, so you keep it when you change dimensions, respawn or rejoin.

| Your affinity | How a dragon reacts to you |
| --- | --- |
| −100 to −50 | Attacks on sight within 16 blocks. Once it targets you, it continues the chase even if either of you leaves the nest’s 40-block territory. |
| −49 to −30 | Attacks on sight within 16 blocks, even if you are looking away. Either of you leaving the territory ends the chase. |
| −29 to +29 | Attacks if you hit it or stare at it for two seconds. |
| +30 to +49 | Lets you watch for as long as you like. Hitting it can still provoke it. |
| +50 to +100 | Leaves you alone, even when struck, as long as your affinity stays at +50 or above. |

A dragon needs a clear line of sight to attack an approaching player on sight. In multiplayer it judges each player separately, so it may chase your companion while letting you watch. It also checks your current affinity during a chase. If you reach +50, it stops attacking you. If you recover from −50 to −49 while either of you is outside its territory, it breaks off pursuit.

| Your action | Affinity change |
| --- | --- |
| Wound a dragon that survives the hit | −2 |
| Deal the killing blow to a dragon | −10 total for that hit |

The penalty applies before the dragon decides whether to retaliate. If you wound a dragon at +52, you drop to +50 and it stays calm. Wound it again at +50 and you drop to +48, where it can fight back. If another player deals the killing blow, that player takes the 10-point penalty. Future missions and friendly interactions can award positive affinity.

## Spawn eggs

The creative inventory’s **Spawn Eggs** tab contains all four species. An egg uses the spot where its dragon appears as the nest. In worlds with cheats, you can also summon a particular species.

| Species | Spawn egg | Summon command |
| --- | --- | --- |
| Dragon | Dragon Spawn Egg | `/summon dragonous:dragon` |
| Drake | Drake Spawn Egg | `/summon dragonous:drake` |
| Sky Dragon | Sky Dragon Spawn Egg | `/summon dragonous:sky_dragon` |
| Wyvern | Wyvern Spawn Egg | `/summon dragonous:wyvern` |

Eggs summon adults. To test a younger model, specify a growth stage from 1 to 5, for example `/summon dragonous:wyvern ~ ~ ~ {GrowthStage:2}`. Previously saved dragons retain their coats and adopt their current location as a nest if they lack one.
