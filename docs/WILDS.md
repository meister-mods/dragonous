# Coexistence and magic in the Dragon Wilds

[Gameplay](GAMEPLAY.md) · English | [한국어](WILDS.kr.md)

**Sneak and use an empty main hand on a hamlet resident.** Open **Notices** for local incidents or **Market** for village policy and recent history. The **Dragon Wilds** advancement tab has goals for hunters, mediators, keepers and spellcasters. You can choose a different approach to each encounter.

## Village incidents

![A mediation notice with the dragon’s number, location and reward](images/hamlet-notice.png)

Hunters and shepherds near home watch for stage 4+ dragons. When they see one whose nest is within 64 horizontal blocks of town, they post a **Nest dispute**. A stage 6 or 7 dragon prompts an **Elder sighting** even if it lives farther away. Observers respect existing peace agreements.

When a dragon injures a resident, the hamlet posts a **Bounty**. A death escalates it to a **Fatal raid**. If an adult family member lives nearby, the survivor requests **Family vengeance**. Residents count as relatives if they share a cottage at world generation or are parents, children or siblings. Hunting earns 10 extra standing with that survivor. Protecting the dragon costs 10.

New hamlets have a shepherd’s pen with two sheep when animal and mob spawning are enabled. A dragon killing a cow, sheep, pig, chicken or goat within 36 blocks of town causes **Livestock loss** if an awake adult resident witnesses both the animal and the dragon. A hunter wounded by a dragon can also post a **Rescue** at half health or below.

**Check the number.** Select a notice, then sneak and aim at the dragon or resident to match the `#` next to its name. A notice shows the target's current position while loaded, otherwise its original nest or injury site. A different dragon of the same species cannot complete the job.

| Approach | What to do | Result |
| --- | --- | --- |
| Hunt | Kill the specified dragon yourself. A nest dispute alone does not authorize a hunt. | 7 emeralds, 12 for a fatal raid, 15 for vengeance or 20 for an elder. Lose 6 dragon affinity in addition to combat penalties. |
| Mediate | Calm the dragon with food or a golden apple, earn its trust and have it follow you. Use the command horn on hay **at least 96 horizontal blocks** from the town center. | 10 emeralds, +8 dragon affinity and a pact with the hamlet. |
| Protect | Give the dragon a golden apple within 64 blocks of town and stay **within 12 blocks for 20 seconds**. Hunters will try to stop you. | 2 mana crystals, +5 dragon affinity and a pact. Lose 15 standing with local hunters. |
| Treat | Give the injured hunter a drinkable Healing potion to restore 6 health, or a strong one for 12. | 3 emeralds. This hunter can request another rescue after one day. |

- A golden apple requires dragon affinity above −30 and no grudge. It restores 6 health, raises food to at least 10 and starts a two-minute truce. Leaving the guard radius or attacking the dragon interrupts protection.
- Notices last three Minecraft days. Pick one approach per incident. You can take other incidents and an occupation request at the same time. The first successful participant receives the reward. An NPC hunter can settle a bounty independently without paying a player.
- A pact is specific to one dragon and one hamlet. It can coexist with other pacts. Harming a resident or getting caught killing livestock breaks the local agreement.

## Markets and breeding shows

Each hamlet has an outlook from −4 to +4. A raid, a resident's death and a completed hunt each lower it by 1. Protection raises it by 2 and mediation by 3. At **−2 or below** a hamlet follows the hunters. At **+2 or above** it becomes a haven. Between those thresholds it returns to its founding tradition.

| Policy | Local response | Goods · base price in emeralds | Breeding requirement |
| --- | --- | --- | --- |
| Hunters’ lodge | Pursues raiders up to 48 blocks away | 2 dragon bones · 5 | Courage ≥70 |
| Farmstead | Wary of nearby dragons | 6 steaks · 2 | Loyalty ≥70 |
| Dragon haven | Wary of starving dragons and raiders | Golden apple · 4 | Sociability ≥70 |
| Mages’ hamlet | Leaves elders in peace until attacked | Mana crystal · 6 | Curiosity ≥70 |
| Trading post | Wary of nearby dragons | Dragon horn · 3 | Greed ≥70 |
| Dragon shrine | Welcomes dragons until they cause harm | 8 amethyst shards · 4 | Aggression ≤30 |

Raids and deaths deplete supplies. Occupation requests, hunts, rescues, mediation and breeding shows replenish them. A new hamlet starts with two to six bundles per day, shared by all players. [Building projects and trade routes](FRONTIER.md) increase stock, while embargoes and war reduce it. A purchase costs at least one emerald.

**Enter a breeding show.** Use **Select mate** in the Dragon Field Guide on an adult with two recorded parents. Carry the guide in your offhand. Bring the fed, bonded dragon with you to within 16 blocks of a resident in town. Resolve any open dispute first. Register on the **Breeding** tab for 8 emeralds, +3 dragon affinity and a pact. Keep the dragon and the guide. Each dragon can enter once across all players and villages.

## Renewable materials

Let the dragon settle after combat or riding. Keep its food at **7 or higher** and its health at **half or higher**. With **50 trust**, no grudge and affinity above −30, use a **brush** to collect hide in the dragon's back color. A Dragon also gives a **Mana Crystal**, a Drake gives a **Bone Plate** and a Sky Dragon gives a **Membrane**. Use a **glass bottle** on a Wyvern to collect venom separately.

- Each growth step through stage 5 leaves one loose coat, up to four. After a full day under the health and food conditions, an adult replaces an empty coat supply and renews its horn and any wyvern venom. Collecting a horn within 12 blocks of the nest also yields a dragon bone. Harvesting requires `doMobLoot`.
- Combine a book with a mana crystal, drake plate, bottled wyvern venom and sky dragon membrane for the **Dragon Field Guide**. Crystals also replace hearts in gliders. Bottled venom replaces glands in fang knives. Crafting returns the bottle.

## Nests and bloodlines

**Entrusted eggs.** Use honeycomb on the original clutch when both recorded parents are calm, within 24 blocks and each has 90 trust and at least 7 food. The egg must have no outstanding theft case. The hatchling adopts the hatching site as its nest and starts with 25 trust for the entrusted keeper, even if someone else moved the egg.

**Recover a stolen egg.** Open a family member's guide and turn to **Nest**. A helper with 50 trust and no grudge can take responsibility for one egg for **one day**. The guide can show a placed egg within 128 blocks of its original nest. It never reveals a carrier's position. Keeping the egg beyond the deadline counts as theft. Place it at the original nest and stay within 32 blocks until the family checks it to receive a mana crystal and +8 dragon affinity.

**Protect a nest.** When a hungry dragon from another family wounds its prey within 24 blocks of the prey's nest, nearby players receive a warning. Offer the intruder steak while it is still hunting. The chase ends, the rescued dragon gains 8 trust in you and your dragon affinity goes up by 5.

**Find a missing dragon.** Select an adult in the guide and use the book in the air to see its last known position and nest. With 50 trust you can also see its current location while it is loaded within 128 blocks. Direct sightings within 24 blocks refresh the record while you carry the book. After a day without a sighting, use the book in the air to begin a search and inspect the same dragon again.

**Choose a pair.** The **Lineage** page lists parents, grandparents and direct offspring by number. Select one mate and hold that guide in your offhand. Sneak and give steak to the other parent. If the selected partner fails the [breeding requirements](GAMEPLAY.md), no other dragon will be substituted.

![Three rare appearances and the new magical items](images/elder-dragons.png)

- Albino, melanistic and star-eyed appearances each have a 1 in 256 spontaneous chance. One parent is chosen at random. If it has a rare appearance there is a 50% chance of passing it on. Otherwise the spontaneous roll applies. Appearance and stage are independent in the examples above.
- Temperament and combat scores can range from the lower parent's score to the higher one's, extended by 10% of the gap in both directions. Parents with 50 and 70 yield 48–72. After full incubation there is a 1 in 64 chance to move 20 points between two eligible combat traits. The guide marks the gain and loss. Hatching early skips this mutation.

## Dragon Focus

Craft a focus on a crafting table with this pattern.

| Left | Middle | Right |
| --- | --- | --- |
| | Dragon horn | Amethyst shard |
| | Copper ingot | Dragon horn |
| Stick | | |

Each focus holds 24 charge. Hold it in your **main hand** to use either source of magic.

- **Resonance.** Use the focus on a stage 4+ dragon that trusts you enough for riding or escort. While it is calm and has at least 7 food, hold the focus in either hand within 12 blocks for 1 charge every two seconds. Elders supply 2. A borrowed focus still checks the holder's trust.
- **Extraction.** Put a mana crystal or dragon heart in your offhand. Sneak and use the focus in the air to consume one for 12 or 24 charge respectively. Excess energy is lost.

With an empty offhand, **sneak and use in the air** to change school. Cast while standing. A successful spell costs 3 charge. A rejected hit or ward, or a frost spell that freezes no water, costs nothing and starts no cooldown. Base range is 16 blocks with a one-second cooldown. Smelting and brewing take priority over attacks.

| School | Combat | Other uses |
| --- | --- | --- |
| Fire | 6 damage and 3 seconds of burning. Leaves terrain intact. | Smelt one eligible ore or raw material in your offhand. Cast with no target for 15 seconds of Fire Resistance. |
| Frost | 5 damage, freezing and Slowness | Aim at exposed water sources to form a temporary 3×3 patch of frosted ice. |
| Venom | 3 damage and 2 to nearby targets within 2.5 blocks. Poison I for 3 seconds and Weakness I for 4 seconds. | Fill a glass bottle in your offhand with a Potion of Poison. |
| Curse | 4 damage, Blindness and Slowness for 3 seconds. Recover half the health lost up to 2 points. | Cast with no target for 6 seconds of Resistance. |

Spells spare allies, your pets and dragons with at least 50 trust in you. Player combat respects server PvP and team rules.

## Elders and ruins

![A naturally generated forest ruin and its guardian Wyvern](images/elder-ruin.png)

A **stage 5 adult** reaches **stage 6 Ancient** after 30 active days with at least 7 food. Another 60 active days bring it to **stage 7 Legendary**. One day is 24,000 ticks. Check progress on the guide's **Nest** page. Fed ancients grant Resistance I to visible nestmates and friendly players with at least 75 trust within 12 blocks. Legendary dragons extend the aura to 18 blocks and add Regeneration I.

An **Elder Ruin** in the Dragon Wilds holds a runestone and a chest with a mana crystal and supplies. With mob spawning enabled, a guardian appears. One in twelve is legendary. A diamond pickaxe or better can collect the stone.

1. Offer a mana crystal to a calm, fed elder with 90 trust. An ancient gives one **Elder Seal** and a legendary gives two. Each elder teaches each player once. Hunting an elder yields the same number of seals.
2. Use the runestone with a focus in your main hand and a seal in your offhand. One seal awakens the focus and fills its charge.
3. An awakened focus holds 48 charge, reaches 24 blocks and has a 0.7-second cooldown. Direct damage rises by 2, frost covers 5×5, curse drains up to 3 health and self-protection lasts twice as long.

With commands enabled, use `/execute in dragonous:dragon_wilds run locate structure dragonous:elder_ruin` to find a ruin.
