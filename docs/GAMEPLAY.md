# Dragonous gameplay guide

[Dragonous](../README.md) · English | [한국어](GAMEPLAY.kr.md)

See [Coexistence and magic](WILDS.md) for hamlet disputes, gathering from living dragons, bloodlines, spells and elder ruins.

Start [Exploration and settlements](FRONTIER.md) with a compass and four sheets of paper. The atlas leads to seven regions, including the Sky Isles and Crystal Rift.

## The Dragon Wilds

Craft a **Wilds Charm** with a compass, an ender pearl and an amethyst shard in any arrangement. Use it in the Overworld to enter the Dragon Wilds, then use the same charm in the Wilds to return to your departure point.

The charm searches within 16 blocks for a safe landing. When traveling with a companion it checks for room for both of you. If no site works, it builds a **3×3 platform of nine dirt blocks** above the terrain or water. A large dragon and its companion can land on opposite edges. The platform remains available to other travelers.

If you have Just Enough Items (JEI) installed, search for `@dragonous` in your inventory. Hover over the charm and press **R** (default) to see its recipe. The **Information** tab explains how to use the charm, spawn eggs, nest eggs and Dragon Field Guide. Look up a dropped material there to see which dragons provide it.

The Dragon Wilds (`dragonous:dragon_wilds`) mix familiar Overworld terrain with seven local biomes. The sky has a soft pink tint on clear days that fades with rain and nightfall. When new land generates, groups of two to four dragons of the same species can settle on dry ground. Each group remembers a spot as the center of its territory. The adults share a base color and a back color, with individual differences in the markings. Stripes and spots follow the flanks and upper legs. The wings draw from the same colors. Horns and claws keep their ivory color all the way to the edge of the skin. The eyes have pale ivory irises and dark pupils.

![A group of Sky Dragons from the same nest on a hillside in the Dragon Wilds](images/dragon-wilds.png)

## Around a nest

Each ordinary chunk in the Dragon Wilds has a 1 in 18 chance to be checked for a nest. Each of the seven regions also has a sheltered site for its native species. A family settles only if the terrain suits its species and there is room for the group.

Drakes occupy open stone burrows and Wyverns nest among branches and leaves. Sky Dragons build wooden shelves that hang from steep cliffs. An ordinary Dragon's breath determines its nest design. Look for a black crater for fire, ice crystals for ice, a crescent of moss for poison, or standing stones capped with crying obsidian for curse.

Dragons usually roam within 24 blocks of their nest. A chase normally ends when the dragon or its target reaches the nest’s 40-block boundary. Creative and spectator players can observe safely. Ancients and legends roam 32 and 40 blocks respectively. Their usual pursuit boundaries are 56 and 72 blocks.

Dragons grow tougher and hit harder at higher growth stages. Each species fights differently, and an ordinary Dragon inherits its breath element from its nest. [Growth stages and species combat guide](DRAGON_COMBAT.md)

## Dragon affinity

The table describes defensive behavior below 50 personal trust. Hungry dragons can also hunt players, and a family remembers the players who took its eggs.

Use `/dragonous reputation` to check your own affinity. Any player can run this command, and only you see your result.

Each player starts at **0 affinity** in a world. The score ranges from **−100 to +100** and applies to all four species and all nests. The server saves it with your player UUID, so you keep it when you change dimensions, respawn or rejoin.

| Your affinity | How a dragon reacts to you |
| --- | --- |
| −100 to −50 | Attacks when it sees you within 16 blocks. Once it targets you, it keeps chasing beyond the nest boundary. |
| −49 to −30 | Attacks when it sees you within 16 blocks, even if you are looking away. |
| −29 to +29 | Attacks if you hit it or stare directly at it from within 16 blocks for two uninterrupted seconds. Looking away or breaking line of sight resets the stare. |
| +30 to +49 | Lets you watch for as long as you like. Hitting it can still provoke it. |
| +50 to +100 | Leaves you alone, even when struck, as long as your affinity stays at +50 or above. |

Reaching +50 ends a chase unless the family still holds you responsible for an egg. Recovering from −50 to −49 restores the usual nest boundary for a defensive chase.

Wounding a surviving dragon costs **2 points**. The killing blow costs **10 points total** for the player who dealt it. The dragon uses your score after the hit. At +52, a wound leaves you at +50 and the dragon stays calm. Another wound drops you to +48, where it can fight back. Successful greetings, meals and treatment earn affinity.

## Befriending a dragon

Affinity is shared across dragons. **Trust (0–100)** belongs to one dragon and one player. Use a dragon with both hands empty to see your trust, your global affinity and the trust required to ride or travel together. The Dragon Field Guide has a **Bonds** page with its six personality traits.

| Action | How it works | Global affinity | Personal trust |
| --- | --- | --- | --- |
| Greet | Crouch and use the dragon with both hands empty. | +1 | +2–6 with curiosity |
| Offer food | Give a dragon with room to eat raw or cooked beef, pork, mutton, chicken, rabbit, cod or salmon. One serving restores 8, 7, 6, 5, 4, 3 or 2 food at stages 1–7 respectively. | +2 | +5–10 with greed |
| Treat a wound | Use a drinkable Potion of Healing on an injured dragon. Healing I restores 4 health and Healing II restores 8. You get the empty bottle back. | +2 | +10 |

Sociability determines a **15–30 second** interval between successful interactions for the same pair. A full or healthy dragon leaves an unneeded item in your hand. Harming it costs more trust with higher aggression and less with higher loyalty, and it takes a minute before it will accept care from you again. Hungry dragons can take food even from a player with a bad reputation. A family with an outstanding egg theft refuses the thief's offerings until the grudge clears.

At **50 trust**, a dragon tolerates your gaze and excludes you from its prey while your affinity is above −30. **From stage 4**, an ordinary Dragon or Drake can carry one rider, and a **Sky Dragon or Wyvern can accompany one player**. Once trust reaches **75–85**, depending on courage, stand and right-click the dragon with both hands empty. Wait until it is calm, above 6 hunger, free of its lead and finished carrying any egg. Multiple players can earn a bond with the same dragon independently.

A companion follows you beyond its nesting territory. In a fight it helps against a creature you hit or one that hurts you, within 24 blocks of you. It spares you, your pets and companions, its nestmates and your teammates. Against other players it respects the server’s PvP rules and the dragon’s affinity protections.

Stand and right-click again with empty hands to dismiss an order, even during combat. Hunger, distress, a broken bond or a blow from you can also end it.

Craft a **Dragon Command Horn** from a horn, a copper ingot and any dragon hide. Use it in the air to select an order, then use it on a bonded stage-four or adult dragon. All four species accept these orders. One player at a time directs each dragon.

| Order | Behavior |
| --- | --- |
| Follow | Travel alongside the player. |
| Wait here | Hold the position where the order was given and return if displaced. |
| Return to nest | Travel back to the nest and finish the order on arrival. |
| Guard and assist | Follow the player and engage eligible creatures that attack them or that they attack. |

Follow and Guard suspend when the player logs out or leaves the dimension and resume for that player when they return. Wait and Return continue while the dragon is loaded.

To bring one partner, dismount and sneak-use the Wilds Charm in the air. Exactly one willing dragon on **Follow** or **Guard** must be visible within 6 blocks and meet its normal boarding trust requirement. Each dragon remembers a nest in each world. Only the player who fitted [Dragon Panniers](FRONTIER.md) can take that dragon across.

Use your movement keys to steer and your sneak key to dismount. Drakes walk on land. When riding an ordinary Dragon in open space, look up and move forward to take off. In flight, move forward and look up to climb or down to descend. After you dismount, the dragon resumes its life around its nest.

While riding an ordinary Dragon, aim at a visible hostile mob within 12 blocks and use the **Dragon Command Horn** to breathe the nest’s element. This requires a calm dragon with at least 9 hunger, costs 2 hunger and shares an 8-second cooldown with its own breath.

**A dragon can throw its rider during a trip.** A loyal dragon may keep carrying you even if your trust drops up to 20 points below its boarding threshold. An aggressive dragon loses more trust when struck by its rider. Starting another ride still requires the original threshold.

When **one hit takes more than 10% of the dragon’s maximum health**, the dragon can throw its rider. Each hit gets one roll, even at 100 trust and affinity. Larger hits carry a greater risk, and courage lowers the chance for the same hit. For example, if a dragon at full health loses 20% of its maximum health, the chance is **62.5% at 50 courage** and **about 33.3% at 100 courage**. A hit that takes 12% is enough to guarantee a throw at zero courage. At 100 courage that threshold is 40%.

Less courageous dragons also buck sooner when badly wounded. A timid dragon can panic when burning or fully frozen. Greed determines how soon hunger makes it throw you off. Injury from an outside attacker and hunger leave your trust intact. The rider sees the reason for being thrown and can take ordinary fall damage if it happens in flight.

## Hunger and movement

Dragons have **0–20 food points** and normally spend one per minute while loaded. At 20 food, natural regeneration restores one health point every four seconds when enabled and consumes food faster. Empty food alone causes no starvation damage.

At **6 food or less**, a dragon can roam 48 blocks from its nest, spot prey within 24 blocks and pursue it within 64 blocks of home. When a chase ends outside its territory, it returns within 24 blocks of the nest before roaming again. It can hunt other creatures and survival players with affinity below +50. A dragon is eligible prey only if it belongs to **another nest and is at least two growth stages younger**. Dragons avoid hunting their parents, offspring and siblings even after moving nests. Killing its prey restores the hunter to 20 food. If a nearby family sounds the alarm during a hunt, give steak to the named intruder to save its prey.

Dragons and Wyverns walk on land, take off in open spaces to patrol or pursue elevated targets, then land and resume walking. Sky Dragons fly and Drakes travel on the ground.

## Dragon drops

All four species drop one **Dragon Hide**, one **Dragon Horn** and one **Dragon Bone** on death. The hide takes its **Tide, Amber or Jade** palette from the dragon’s back. Hides of the same color stack together. Each species also drops one of its own materials. Ancients and legends drop one and two Elder Seals respectively. [A brush and a bottle](WILDS.md) also provide a route to equipment and a field guide from living dragons.

| Species | Additional drop |
| --- | --- |
| Dragon | Dragon Heart |
| Drake | Drake Bone Plate |
| Wyvern | Wyvern Venom Gland |
| Sky Dragon | Sky Dragon Membrane |

## Crafting survival equipment

Collecting a recipe's key material unlocks it in the crafting book. In JEI, hover over the equipment and press **R** for the layout.

| Material | Equipment |
| --- | --- |
| Tide, amber and jade hide | Mix any colors to craft or repair a hood, jerkin, leggings and boots. |
| Dragon bone and sticks | Craft a sword, pickaxe, axe, shovel and hoe. The tools harvest at iron tier and accept bones for repair. |
| Drake bone plate | Combine with hide and bone for a 520-durability shield. Hide and plates can also make a vanilla saddle. |
| Wyvern venom gland | Combine with a horn, bone and stick for a knife that applies Poison I for three seconds on a landed hit. |
| Sky Dragon membrane | Combine with a Dragon Heart or Mana Crystal, hide and bone for a chest-slot glider. Repair it with membrane. |

## Nest eggs and the Dragon Field Guide

Wild nests start with **one to three eggs**. Their shape and size depend on the species, and their shells take their colors from the family. A mature male and female of the same species sharing an empty nest can lay another clutch after about two loaded Minecraft days. New clutches bring the total to at most eight, counting same-nest dragons of that species within 24 blocks of the center and the eggs being laid.

A placed egg hatches naturally after **one Minecraft day (about 20 minutes)** of simulation at its location. Each egg has its own timer. An egg awaiting family recovery at its home nest does not delay its siblings. Picking it up pauses incubation, and placing it again resumes it. A mature egg waits for clear, dry space above it before hatching. The **stage-one hatchling** makes that spot its nest. Stand and use a clutch with an empty hand to pick up one egg, or **crouch and use it with both hands empty** to hatch one immediately.

An egg entrusted to a [sanctuary](FRONTIER.md) builder takes half as long to hatch on that sanctuary’s hatchery.

Young dragons grow while their chunk is ticking. At 7 food or more, **stage 1 to 2 takes one day, 2 to 3 takes three, 3 to 4 takes five, and 4 to 5 takes seven**. Growth runs at half speed at 1–6 food and pauses at zero until the dragon eats. Greet or feed a juvenile to see its progress through the current stage and its food level. Progress survives chunk unloads and server restarts. Stage 5 adults count only ticks with at least 7 food. After 30 such days they become stage 6 ancients. A further 60 days brings them to stage 7, legendary.

You can help a mature pair breed near an empty nest. Both must be opposite-sex adults of the same species, within 24 blocks of their shared nest, and trust you enough to ride or escort. Each needs at least 14 food and 75% health, with no target, rider or leash. **Crouch and use cooked beef on one parent**. A successful clutch consumes one serving and respects the local family limit. Both adults need two loaded days before another assisted clutch. Mark a mate in the Dragon Field Guide and keep the guide in your offhand to require that partner.

To relocate a dragon, bring one bonded dragon under your orders within six blocks of a hay bale with air above it. **Crouch and use the horn on the bale**. The dragon adopts the space above the bale as its nest. It remembers its birth family and existing grudges. Eggs and other relatives stay at their own locations. You can identify individuals with vanilla name tags named in an anvil.

The hatchling can inherit its base color from one parent and its back color from the other. Its marking color and pattern are also inherited independently. For each of the six temperament traits, the parents’ scores set a range. Extend it at each end by 10% of the difference, then draw uniformly from the whole numbers in that range between 0 and 100. Parents with courage scores of 50 and 70 can hatch a dragon with any courage score from 48 to 72. If both score 60, the hatchling also scores 60.

The same rule applies to the nine combat traits, including those that determine maximum health and attack damage. Natural incubation also gives a 1 in 64 chance of shifting 20 points between two combat traits. Moving the egg or losing a parent preserves the traits recorded at laying. An ordinary Dragon uses the breath element of its hatch site. [Combat stats and individual variation](DRAGON_COMBAT.md)

Earn 90 trust with both parents and offer **honeycomb** at their nest for an entrusted egg. To recover a stolen egg, volunteer on the **Nest** page of a family member’s field guide first.

Taking a wild egg without permission costs **40 affinity per egg** and immediately provokes the family, even at +50 affinity or higher. The family forgives a thief once **that player has died and the dragons have recovered every egg they took**, in either order. A dragon approaches a dropped or placed egg and carries it back to the nest center. If you put it back at the center yourself, a dragon still needs to reach it.

**If a stolen egg hatches before its family recovers it, the grudge for that theft becomes permanent.** A dragon hatched elsewhere remembers its birth family. When it meets family within eight blocks and has line of sight, they exchange the egg-theft grudges they know. Global affinity and individual trust are tracked separately.

At a crafting table, combine a book, a Dragon Heart, a Drake Bone Plate, a Wyvern Venom Gland and a Sky Dragon Membrane in any arrangement to make one **Dragon Field Guide**. A Mana Crystal can replace the heart, and Wyvern Venom can replace the gland. Collect any species material or either substitute to unlock the recipe.

You can also earn a Dragon Field Guide by completing a [wildlife study](FRONTIER.md) of all four species.

Use the guide on a dragon to inspect its sex, growth stage, current and maximum health, hunger, combat attributes and resistances. Hover over a shortened name to read it in full. Ordinary Dragons also show their breath element. Health and hunger update while you read. The guide also tracks combat genes, parents, grandparents, offspring, nest coordinates and egg recovery requests. Use a marked guide in the air to track a dragon.

## Hamlets and their residents

Each 24×24-chunk region in the Dragon Wilds has one possible hamlet site. With structure generation enabled, a small medieval hamlet can form on flat ground or a gentle slope in a suitable biome, such as plains or woodland. In an existing world, explore new chunks to find one.

Dirt lanes connect a farmhouse, bakery, weaver's cottage, shepherd's cottage and hunters' lodge around a roofed well and a bell. There are two village layouts. Each starts with eight residents, including two bow-carrying hunters.

![Timber-framed houses and lanes in a naturally generated woodland hamlet](images/hamlet.jpg)

Hostile dragons hunt residents on sight. Local policy, accompanying a player and individual peace agreements can avert a fight. Most residents run home and hide. Hunters shoot from a distance and strike in melee when a dragon closes in. Residents take 15% less damage from dragons. On level ground at Normal difficulty, five hunters can bring down a stage-three Dragon with only one or two hunters left standing. With cheats enabled, use `/execute in dragonous:dragon_wilds run locate structure dragonous:hamlet` to find a hamlet.

![A worker, farmer and hunter beside the village well](images/hamlet-residents.jpg)

### Occupations and requests

Right-click an adult resident to trade. Residents restock at their workstations during work hours. Keep the resident in sight while reading the notebook. **Sneak and interact with an empty main hand, then select Requests** to preview the objective, reward and reputation cost. A naturally generated hamlet starts with two farmers, two weavers, two hunters, one shepherd and one baker.

Open the same notebook for [notices, markets and breeding requests](WILDS.md). Attacks and sightings create notices. Players may take different sides in the same dispute.

Look for the baker's white coif and crossed apron ties, the weaver's striped sash over an indigo tunic, and the shepherd's fleece cape with a folded brown hood.

![Baker, weaver and shepherd from left to right. Front views above, back views below.](images/hamlet-workwear.png)

| Occupation | Workstation | Request | Reward | Dragon affinity |
| --- | --- | --- | --- | ---: |
| Farmer | Composter | Deliver 2 Dragon Bones | Dragonbone Hoe | −3 |
| Weaver | Loom | Deliver 3 Dragon Hides in any mix of colors | Dragon Hide Jerkin | −4 |
| Shepherd | Cauldron | Deliver 1 Drake Bone Plate | Drake Plate Shield | −4 |
| Hunter | Fletching Table | Personally slay 1 Wyvern after accepting | Wyvern Fang Knife | −6 |
| Baker | Smoker | Deliver 12 Wheat | 8 Bread | 0 |
| Mason | Stonecutter | Deliver 16 Stone Bricks | 2 Emeralds | 0 |
| Cartographer | Cartography Table | Deliver 2 Dragon Horns | Wilds Atlas | −3 |
| Apothecary | Brewing Stand | Deliver 4 Sunblooms | 3 Golden Carrots | 0 |

The last three specialists arrive when you complete [town projects](FRONTIER.md).

You can take one occupational request at a time alongside any hamlet notices. Any hamlet resident of the same occupation can accept delivery or confirm the kill. Select **Claim reward** to collect the item and gain 2 points of trade reputation with that resident, subject to vanilla gossip caps. The affinity change in the table applies on turn-in. Attacking and killing dragons also carry their usual penalties.

Each occupation offers you work again after 24,000 server ticks. Other occupations can offer work immediately. You can abandon a request with any available adult resident and keep your materials and reputation. Residents who are sleeping, fighting, taking cover or whose opinion of you is −100 or lower cannot handle requests.

### Resident reputation

**Crouch and right-click a resident with an empty main hand** to see that resident's opinion of you. The book shows your total and the contribution from trade, kindnesses and offenses. A regular right-click opens trading with an employed resident. Two players can inspect the same resident and each see their own standing.

Residents follow Minecraft's villager gossip rules. Neighbors who speak the same language can exchange gossip. Each keeps an individual opinion, and a normally neutral hunter may attack you on sight when **your standing with that hunter reaches −100 or below**.

Hamlet residents and vanilla villagers cannot understand each other's gossip. Either can still recognize a crime against the other. A witness within 16 blocks of the victim must **see both the victim and the attacker**. A wound counts for −25 and a killing for −125 toward that witness's opinion, subject to vanilla gossip caps. Archers are judged by who fired the shot. A hamlet resident who sees you hurt a vanilla villager can later tell another hamlet resident what happened.

## Spawn eggs

The **Dragonous** creative tab has four dragon spawn eggs and separate eggs for ordinary hamlet residents and bow-carrying hunters. A dragon spawned from an egg treats its spawn point as its nest. Newly spawned residents and hunters can join a hamlet within 40 blocks and share its policy and notices.

| Species | Spawn egg | Summon command |
| --- | --- | --- |
| Dragon | Dragon Spawn Egg | `/summon dragonous:dragon` |
| Drake | Drake Spawn Egg | `/summon dragonous:drake` |
| Sky Dragon | Sky Dragon Spawn Egg | `/summon dragonous:sky_dragon` |
| Wyvern | Wyvern Spawn Egg | `/summon dragonous:wyvern` |
| Hamlet resident | Hamlet Resident Spawn Egg | `/summon dragonous:hamlet_resident` |
| Hamlet hunter | Hamlet Hunter Spawn Egg | `/summon dragonous:hamlet_hunter` |

Dragon spawn eggs summon stage 5 adults. To test any of the seven stages, set the growth stage in the summon command, as in `/summon dragonous:wyvern ~ ~ ~ {GrowthStage:2}`.
