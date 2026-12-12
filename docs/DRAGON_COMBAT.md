# Dragon combat

[Gameplay guide](GAMEPLAY.md) · English | [한국어](DRAGON_COMBAT.kr.md)

## Growth stages

Stage 3 is the baseline for each species. Two health points equal one heart. Damage values are shown before the target's armor and resistance.

| Species at stage 3 | Max health | Melee damage | Magic damage | Armor | Knockback resistance | Physical, magic, fire and frost resistance |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| Dragon | 20 | 4 | 3 | 0 | 0% | 0% |
| Drake | 36 | 4 | 3 | 10 | 30% | 15% |
| Wyvern | 18 | 3.6 | 2.7 | 0 | 0% | −2.5% |
| Sky Dragon | 16 | 3.2 | 2.4 | 0 | 0% | −5% |

| Stage | Max health multiplier | Melee and magic multiplier | Armor change | Knockback resistance change | Damage resistance change |
| --- | ---: | ---: | ---: | ---: | ---: |
| 1 | 0.55× | 0.60× | −4 | −10 points | −15 points |
| 2 | 0.78× | 0.80× | −2 | −5 points | −7.5 points |
| 3 | 1× | 1× | 0 | 0 | 0 |
| 4 | 1.35× | 1.25× | +2 | +8 points | +10 points |
| 5 | 1.75× | 1.50× | +4 | +16 points | +20 points |
| 6 · Ancient | 2.35× | 1.80× | +6 | +24 points | +26 points |
| 7 · Legendary | 3.10× | 2.15× | +8 | +32 points | +32 points |

The tables give species and stage baselines. An ordinary Dragon's max health baseline is **11 → 15.6 → 20 → 27 → 35 → 47 → 62** across the seven stages, and its melee damage baseline is **2.4 → 3.2 → 4 → 5 → 6 → 7.2 → 8.6**.

Wild dragons cluster around these values. Max health, melee damage and magic damage each vary by up to 10% in either direction. Armor varies by up to one point. Knockback, physical, magic, fire and frost resistance each vary by up to two percentage points. Armor and knockback resistance have a minimum of zero. Negative damage resistance increases damage taken. A stage-three Dragon can have 18–22 max health, and a particularly healthy individual can still have a weak bite.

Each of these nine attributes has its own inherited score from 0 to 100, with 50 at the baseline. Eggs store both parents’ scores. Hatchlings follow the temperament rule for each score, drawing a whole number from the parents’ range extended by 10% of their difference at each end. As a dragon grows, its scores apply to the new stage's baselines. The Dragon Field Guide shows the individual's actual stats.

An egg with both parents recorded has a **1 in 64** chance of mutation after full incubation. One combat score rises by 20 and another falls by 20. If no pair would remain within 0–100, neither changes. The guide’s **Combat genes** page marks the two changes with + and − on the individual where they occurred.

Spawn eggs produce stage 5 adults. With cheats enabled, use `/summon dragonous:dragon ~ ~ ~ {GrowthStage:3}` to meet a stage 3 Dragon. An ancient grants Resistance I every five seconds to visible nestmates and players with at least 75 trust within 12 blocks. A legend reaches 18 blocks and also grants Regeneration I. A grudge or affinity of −30 or below excludes a player.

## How each species fights

**Dragons** from the same nest share one breath element. Up to 12 blocks from their target, they gather particles at their mouth before releasing a breath. Taking cover before release blocks the attack. All four breaths deal direct damage based on the caster's magic damage attribute, then apply an effect to the living target they hit.

In the [Wilds regions](FRONTIER.md), nests in the Ember Basin use fire, Everfrost uses ice, the Primeval Forest uses poison and the Forgotten Fen uses curse. Other areas vary by nest. Riders can use the Dragon Command Horn to direct the same breath at a visible hostile mob. It requires at least 9 hunger, costs 2 and shares an 8-second cooldown with the dragon’s own breath.

| Breath | Effect on hit |
| --- | --- |
| Fire | Sets the target on fire for 3 seconds. Trees and terrain do not catch fire. |
| Ice | Fully freezes the target and applies Slowness I for 3 seconds. Vanilla freeze immunity applies, including protection from leather armor. |
| Poison | Applies Poison I for 3 seconds. |
| Curse | Applies Slowness I and Blindness I for 3 seconds. |

![A stage 4 Dragon's fire breath sets a cow alight in a grassy birch clearing](images/dragon-fire-breath.png)

**Drakes** have the most health and armor. They climb a walkable step or take a short route around an obstacle while chasing. Grass and torches let them pass. When a wall blocks the route, they charge it and back up for another run after a failed impact.

The Drake aims at a patch of the wall up to three blocks wide, three tall and one deep. Blocks in that patch connected to the point of impact through shared faces form a group. Each charge rolls once for the whole group. Success breaks it together, and failure leaves it intact. Blocks across a gap or in the next layer are separate targets.

The group's chance is the **harmonic mean** of its members' break chances. Nine stone blocks have the same 43% chance as one. Eight dirt blocks around a furnace have about a 61% chance. Eight stone blocks around a piece of obsidian have a **0%** chance, so the surrounding stone holds as well.

Each block's base chance is `10 ÷ mining time in ticks`, using the fastest way to harvest it with bare hands or a wooden pickaxe, axe, shovel or hoe. The cap is 100% for pickaxe blocks and 85% for other targets. Each block drops loot according to its own tool.

| Material | Individual break chance |
| --- | ---: |
| Oak logs and planks | About 33% |
| Wool (bare hands) | About 42% |
| Stone | About 43% |
| Dirt, sand, gravel and snow blocks | 85% |
| Iron ore, obsidian and bedrock | 0% |

Disabling the server's `mobGriefing` rule protects blocks from charges.

**Wyverns** have health and damage between those of ordinary Dragons and Sky Dragons. A successful melee hit applies Poison I for 2 seconds. **Sky Dragons** have the lowest health and damage of the four species and fight using flight and melee attacks.
