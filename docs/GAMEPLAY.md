# Dragonous gameplay guide

[Dragonous](../README.md) · English | [한국어](GAMEPLAY.kr.md)

## The Dragon Wilds

Craft a **Wilds Charm** with a compass, an ender pearl and an amethyst shard in any arrangement. Use it in the Overworld to enter the Dragon Wilds, then use the same charm in the Wilds to return to your departure point.

If you have Just Enough Items (JEI) installed, search for `@dragonous` in your inventory. Hover over the charm and press **R** (default) to see its recipe. The **Information** tab explains how to use the charm. You can open the same tab for each of the five spawn eggs.

The Dragon Wilds (`dragonous:dragon_wilds`) use Overworld terrain and biomes. When new land generates, groups of two to four dragons of the same species can settle on dry ground. Each group remembers a spot as the center of its territory. The adults share a base color and a back color, with individual differences in the markings. Stripes and spots follow the flanks and upper legs. The wings draw from the same colors, and the horns are ivory.

![A group of Sky Dragons from the same nest on a hillside in the Dragon Wilds](images/dragon-wilds.png)

## Around a nest

Dragons usually roam within 24 blocks of their nest. A chase normally ends when the dragon or its target reaches the nest’s 40-block boundary. Creative and spectator players can observe safely.

Dragons grow tougher and hit harder at higher growth stages. Each species fights differently, and an ordinary Dragon inherits its breath element from its nest. [Growth stages and species combat guide](DRAGON_COMBAT.md)

## Dragon affinity

Use `/dragonous reputation` to check your own affinity. Any player can run this command, and only you see your result.

Each player starts at **0 affinity** in a world. The score ranges from **−100 to +100** and applies to all four species and all nests. The server saves it with your player UUID, so you keep it when you change dimensions, respawn or rejoin.

| Your affinity | How a dragon reacts to you |
| --- | --- |
| −100 to −50 | Attacks when it sees you within 16 blocks. Once it targets you, it keeps chasing beyond the nest boundary. |
| −49 to −30 | Attacks when it sees you within 16 blocks, even if you are looking away. |
| −29 to +29 | Attacks if you hit it or stare directly at it from within 16 blocks for two uninterrupted seconds. Looking away or breaking line of sight resets the stare. |
| +30 to +49 | Lets you watch for as long as you like. Hitting it can still provoke it. |
| +50 to +100 | Leaves you alone, even when struck, as long as your affinity stays at +50 or above. |

Dragons judge each player separately, even during pursuit. Reaching +50 ends an existing chase. Recovering from −50 to −49 restores the usual nest boundary.

Wounding a surviving dragon costs **2 points**. The killing blow costs **10 points total** for the player who dealt it. The dragon uses your score after the hit. At +52, a wound leaves you at +50 and the dragon stays calm. Another wound drops you to +48, where it can fight back. Future missions and friendly interactions can award affinity.

## Hamlets and their residents

Small medieval hamlets dot the gentler plains and woodlands of the Dragon Wilds. In an existing world, explore new chunks to find them. Dirt lanes connect a farmhouse, bakery, weaver's cottage, shepherd's cottage and hunters' lodge around a roofed well and a bell. There are two village layouts. Each starts with eight residents, including two bow-carrying hunters.

![Timber-framed houses and lanes in a naturally generated woodland hamlet](images/hamlet.jpg)

Dragons hunt residents on sight. Most residents run home and hide. Hunters shoot from a distance and strike in melee when a dragon closes in. Residents take 15% less damage from dragons. On level ground at Normal difficulty, five hunters can bring down a stage-three Dragon with only one or two hunters left standing. With cheats enabled, use `/execute in dragonous:dragon_wilds run locate structure dragonous:hamlet` to find a hamlet.

![A worker, farmer and hunter beside the village well](images/hamlet-residents.jpg)

### Resident reputation

**Crouch and right-click a resident with an empty main hand** to see that resident's opinion of you. The book shows your total and the contribution from trade, kindnesses and offenses. A regular right-click opens trading with an employed resident. Two players can inspect the same resident and each see their own standing.

Residents follow Minecraft's villager gossip rules. Neighbors who speak the same language can exchange gossip. Each keeps an individual opinion, and a normally neutral hunter may attack you on sight when **your standing with that hunter reaches −100 or below**.

Hamlet residents and vanilla villagers cannot understand each other's gossip. Either can still recognize a crime against the other. A witness within 16 blocks of the victim must **see both the victim and the attacker**. A wound counts for −25 and a killing for −125 toward that witness's opinion, subject to vanilla gossip caps. Archers are judged by who fired the shot. A hamlet resident who sees you hurt a vanilla villager can later tell another hamlet resident what happened.

## Spawn eggs

The creative inventory’s **Dragonous** tab contains the Wilds Charm, four dragon spawn eggs and the Hamlet Resident Spawn Egg. All six items also appear in the inventory search. A dragon spawned from an egg treats its spawn point as its nest. In worlds with cheats, you can summon a particular species by command.

| Species | Spawn egg | Summon command |
| --- | --- | --- |
| Dragon | Dragon Spawn Egg | `/summon dragonous:dragon` |
| Drake | Drake Spawn Egg | `/summon dragonous:drake` |
| Sky Dragon | Sky Dragon Spawn Egg | `/summon dragonous:sky_dragon` |
| Wyvern | Wyvern Spawn Egg | `/summon dragonous:wyvern` |
| Hamlet resident | Hamlet Resident Spawn Egg | `/summon dragonous:hamlet_resident` |

Dragon eggs summon adults. To test a younger model, specify a growth stage from 1 to 5, for example `/summon dragonous:wyvern ~ ~ ~ {GrowthStage:2}`. Previously saved dragons retain their coats and adopt their current location as a nest if they lack one. To summon a hunter, use `/summon dragonous:hamlet_resident ~ ~ ~ {Hunter:1b}`.
