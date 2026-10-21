# ADR 027: She has a player's body, and every skill is built from a player's actions

- Status: Accepted (2026-10-09); built in steps, see the end
- Date: 2026-10-09
- Builds on: [ADR 014](014-outcome-first-cascade.md), [ADR 017](017-npc-appearance.md),
  [ADR 021](021-npc-life-rules.md), [ADR 022](022-refusals-from-real-reasons.md),
  [ADR 024](024-gestures-from-her-reply.md), [ADR 025](025-she-knows-her-home.md),
  [ADR 026](026-which-item-without-training.md)
- Changes: ADR 021 (who may have her open a container is the server's protection, not her home; her
  home organizes where things are kept; a Farm, a Pen and a Mine are added to its areas); ADR 025 §5
  (no membership check of our own)

## Context

- **The owner's principle (2026-10-09):** she behaves exactly like a player, with a player's
  capacities and a player's limits. It is why ADR 021 started from Mineflayer, a library whose bots
  are players: they dig, place, equip, attack, eat, craft and sleep under the game's own rules.
- **Today she is not one.** Her tools are conjured for show; what she gathers lands in her pack
  without dropping; she has no hunger, no experience, eight slots and no screen; she chops whole
  trees by our own felling code; she opens containers by a rule of ours (her home, its people).
- **Of the 43 skills in the v15 catalogue, 20 are built.** The other 23 are recognised and answered
  "beyond her for now". TRADE stays beyond her (the owner's decision, 2026-09-25); 22 are left.
- **Building a skill costs no training:** unbuilt skills are already offered to the models.
- **The owner's answers (2026-10-09):** the server's protection decides which chests she may open, and
  her home's areas are for organization; the urn and totem stay; she moves like a player now, and digs
  or bridges to reach places later; farming, animals and mining stay in marked areas.

## Decision

### 1. A player's body, first

- **Her hands are a player's.** A fake player of her own (NeoForge's `FakePlayer`, as Create's
  Deployer and ComputerCraft's turtles use) stands where she stands, holds what she holds, and does
  what she does: breaking, placing, using an item on a block or a creature, attacking, eating,
  fishing, taking from a furnace. The game's rules and other mods' then apply to her as to a player:
  tool wear and breakage, enchantments (Fortune, Silk Touch, Efficiency), loot, experience, and mods
  such as FallingTree. Protection is asked in the name of the player who asked her, as now.
- **A player's inventory:** hotbar, main inventory, armour, off hand; saved and versioned with a
  fixture. Its screen lets her editors (ADR 017) and her home's people give her things and take them.
  Her armour protects her; what she holds is what she works with. Nothing is ever conjured.
- **A player's limits:** she reaches a block within a player's reach and with sight of it, never
  through a wall; breaking takes the time it takes a player with that tool; what breaks drops to the
  ground, and she walks over it to pick it up; things she hands over she tosses at the player's feet,
  as a player gives things.
- **A player's needs:** a food bar that work drains and food fills; she heals when fed and starves as
  a player does. When she runs low she eats from her pack; with nothing to eat she says she is hungry.
- **A player's experience:** earned as a player earns it (ore, smelting, breeding, fishing, fighting),
  kept with her, spent at an anvil, dropped on death.
- **A player's movement:** walk, sprint, jump, swim, climb ladders and vines, open doors, gates and
  trapdoors. Digging through and bridging come later (§3, step 7); until then she goes only where she
  can walk.
- **A player's bed:** only at night or in a thunderstorm, not with monsters near, only where beds work.

### 2. Containers: the server's protection decides, her home organizes

- She opens a chest, barrel or furnace when the player who asked her could open it themselves: the
  game's own checks and protection mods (`OpenPermission`), at the container, just before anything is
  moved. No home rule and no membership rule of ours; `NOT_A_MEMBER` is no longer sent.
- Her home's areas are where things are kept: she looks for a kind of thing in its area (food in the
  kitchen only, as the owner decided) and puts things away there. With no home she looks in the
  containers near her.
- What her home holds is told to her home's people (ADR 025 §2); anyone else learns only what she
  finds when she looks for them. Asking protection mods about every chest before every message would
  have them answer the player each time.

### 3. The skills, in steps

| step | what | skills |
| --- | --- | --- |
| 1 | The body (§1) and the containers (§2) | CHOP, FISH, COOK, GIVE_FOOD, FETCH_ITEM and EAT move onto it |
| 2 | Company and affection | SING, HOLD_HANDS, GIVE_GIFT, GO_HOME, SLEEP, TAKE_SHELTER, KEEP_WATCH |
| 3 | Items and making | GIVE_ITEM, STORE_ITEM, SORT_CHEST, SMELT, CRAFT, REPAIR |
| 4 | The farm and the animals (a Farm and a Pen) | HARVEST, PLANT, FEED_ANIMALS, BREED_ANIMALS, TEND_ANIMALS |
| 5 | Mining (a Mine) | PROSPECT |
| 6 | Danger: the urn and revival first (ADR 021 step 5) | DEFEND_ME, GUARD, HUNT |
| 7 | Getting anywhere | digging through and bridging, within the asking player's permissions |

Each step is its own branch, reviewed, installed and played before the next.

### 4. What each skill does

| skill | what she does | ends, or fails |
| --- | --- | --- |
| CHOP | Chops as a player chops: log by log with her axe, or the whole tree where FallingTree does that for players. | no axe, the axe breaks, no tree in reach |
| FISH | Casts her rod and reels in, with the game's own catch. | no rod, no water |
| SING | Sings where she stands, facing the player, for about ten seconds: a tune in note-block sounds, notes over her head, a sway. | on its own; when asked anything |
| HOLD_HANDS | Walks at the player's side, her hand in theirs, at their pace. Relationship 40, as now. | lets go when the player runs more than 8 blocks off, changes world, or asks anything else |
| GIVE_GIFT | Picks a flower within 16 blocks and gives it. Relationship 30, as now. | no flower near |
| GO_HOME | Walks home and stays, in the bedroom if one is marked. | no home |
| SLEEP | Lies down in a free bed, her bedroom's first, by a player's rules, until morning. | not night, monsters near, no free bed; wakes when asked, hurt, or at morning |
| TAKE_SHELTER | Goes indoors until the rain, storm or night has passed: her home, else the nearest reachable spot with a roof within 16 blocks. | nowhere covered in reach |
| KEEP_WATCH | Stands watch beside the player, looking about, and warns them in her own words when a hostile mob comes within 24 blocks. She fights only from step 6. | at morning; when asked anything |
| GIVE_ITEM | Gives something she carries: the item read as ADR 026 reads items, among her own things; the count by rule. | none of it on her |
| STORE_ITEM | Puts away what she carries, or the item named, where its kind is kept (ADR 025). Never her tools or what she wears. | the chests are full: says what is left |
| SORT_CHEST | Tidies her home's chests: tops up part stacks, moves what sits in the wrong area to its own; a bounded number of moves a task. | nothing to tidy |
| SMELT | Smelts the item named, else the raw ore she finds, at a furnace or blast furnace, with fuel, and gives the result. | no furnace, no fuel, nothing to smelt |
| CRAFT | Crafts the item named by the game's own recipe: in her own 2×2 grid, or at a crafting table for 3×3; as many as asked, by rule. | no table for a 3×3 recipe, no such recipe, or what is missing, named |
| REPAIR | Repairs what the player holds out: at an anvil with the matching material, paying with her own experience; or joining two worn ones of a kind, losing their enchantments. | not enough experience, or what is missing, named |
| HARVEST | Gathers the grown crops of her farm, replants from what they drop, and puts the harvest away, or gives it when there is no chest. | nothing grown |
| PLANT | Plants the seeds or saplings named, else what she has, on empty farmland in her farm; tills earth first with a hoe. | nothing to plant, nowhere to plant it |
| FEED_ANIMALS | Feeds each animal in her pen once with its own food, the young first. | no food they eat |
| BREED_ANIMALS | Feeds pairs of grown animals of a kind so they breed; the game's cooldowns hold. | no pair ready, no food |
| TEND_ANIMALS | Shears the grown sheep and milks the cows in her pen, with shears and empty buckets. | no shears or buckets, no sheep or cows |
| PROSPECT | Mines the stone and ore of her Mine with her pickaxe, never outside it, never into lava or water, and puts away or gives what she mined. | the pick breaks, her pack fills, nothing left to mine |
| DEFEND_ME | Fights the hostile mobs attacking or hunting the player, within 16 blocks of them, with her best weapon. Never players, other NPCs, pets or neutral animals (ADR 021). | no threat left, or she is badly hurt and backs away |
| GUARD | Stands at a place, where the player points or her home, and fights the hostile mobs that come within 16 blocks of it. | at morning; when asked anything |
| HUNT | Slaughters animals of her pen for their meat, with a weapon: never the young, never the last two of a kind. | none to spare, no weapon |

COOK, GIVE_FOOD, FETCH_ITEM and EAT keep what they do; they do it with her hands, her reach and her
containers' rules (§1, §2).

### 5. The rules every skill keeps

- **The server answers first** (ADR 014), with the real reason when it cannot.
- **She says no only for a real reason** (ADR 022): each skill's effort and relationship gate, as in
  `SkillId` today, and now her hunger and her health too.
- **Only real things:** nothing conjured; every move of an item checked again just before it happens;
  an interrupted task keeps what it carried.
- **Her state says what she is doing:** asleep, keeping watch, holding hands, hungry travel in the
  state she sends, so her prompt knows.
- **Each skill ships with** unit tests, a game test of its success and its main failures, an
  independent review, and its row in SKILLS.md.

## Consequences

- CHOP and FISH need an axe and a rod; the inventory screen ships in the same step, so a player can
  give her them. Our own tree felling goes; FallingTree, where installed, fells for her as for a player.
- Containers change for everyone: she may open what the asking player could, wherever it is, and a
  stranger to her home can have her fetch from it if the server's protection lets them open it.
- She can go hungry and be hurt like a player, and say so; a neglected NPC is a hungry one.
- `HomeArea` grows by appending Farm, Pen and Mine; saved homes keep their version, with a fixture.
- New result codes are appended; each step bumps the protocol.
- The models need nothing: the catalogue's wording stays as v15 approved it.

## As built

- *Step 1, the containers (2026-10-09):* `HomeContainers` says where she looks (`places`: the area of
  her home where that kind is kept, else 16 blocks around her, up and down 8; a home in another world
  counts as none here) and how she finds each container for the player who asked (`look`): open,
  protected (protection mods through `OpenPermission`, the game's spawn protection, a lock), in the way
  (a block or an animal on the lid, the far half unloaded), or not where she looks. The first answer
  says which, `CONTAINERS_PROTECTED` or `CONTAINERS_BLOCKED`, never "none there"; she walks only to
  those she can open, and cooking stops asking once raw food and fuel are known of. With no home, or
  her home in another world (`AWAY`), failures say "near you" (`SkillOutcomes.Where`). `NOT_A_MEMBER`
  is no longer sent.
  From the independent review (two rounds):
  - *What she holds for whom* (`HeldFor`, a NeoForge data attachment on the entity, so any NPC keeps it
    and it is saved with her): what she takes from a chest or a furnace, cuts or catches for a player
    is theirs, by kind (an item with its components), until she hands it over, on that request or a
    later one, and never goes to anyone else, food included; it may come from a chest the other player
    could not open. Fetching, cooking, eating, sharing a meal, chopping and fishing hand over or use only
    what is held for the asker, and her own things where that is hers to share (food; never for a
    fetch of an item). Where the record says more than she carries, everyone with a claim on it goes
    short (others' shares are counted first: it fails closed). It never lapses into hers: what nobody
    comes back for waits, to be taken out of her pack (her inventory screen) or put away (STORE_ITEM).
    Cleared at her death, when everything drops.
  - *An item named in full is looked for* even when she was not told it is there (a stranger asking,
    no home, a list cut short): the client names it among all the game's items (`ItemOrders.named`,
    the first step of ADR 026 §1.1). The one name said in full that accounts for every item word said
    wins: "a golden apple" over the apple she knows of, never "light" from "light the way and bring me
    iron" when she knows of iron, nor "stone" over the stone pickaxe she knows of in "my stone pick" (a
    name she was not told of replaces a known one only when it holds the words matched and says more);
    "the chest" is where once anything else is named, even in part; two
    equally full names are none. Numbers are no part of a name ("13 diamonds" is not "music disc 13"),
    and other words that are part of some item's name ("diamonds, honey", "iron ingots to make a
    bucket") stand in the way only when they say more than the whole name chosen. Known limit: with
    nothing of her own to go by, a word that is a whole item's name ("light the way") is taken for it.
    With nothing named she says she is not sure which item is meant, and nothing is sent. The names
    are written down once per language and resource reload (`ItemCatalogue`), as the player joins a
    world, and read off the game's thread.
  - The game's own checks (spawn protection, a lock, read directly through an access transformer)
    come before protection mods are asked; furnaces are asked nearest first until one is usable. Her
    home's contents are told only to its people, and "away" before "stranger". Protocol 18.
  - To play-test with a claim mod (Open Parties and Claims, FTB Chunks) before release:
    `OpenPermission` is now the only guard against them.
- *Step 1, her inventory (2026-10-10):* a pack of 36 (hotbar 0 to 8, then the main inventory), saved
  slot by slot as before, so older saves load their 8 slots into the first 8 (an older build reading a
  newer save keeps only its first 8: unreleased builds only). What she wears and her off hand are her
  own equipment slots: armour protects her, and is drawn on her model by GeckoLib's armour layer, with
  empty bones for boots beside the legs and a waist for the leggings' band, as on a player; under a
  chestplate her chest (ADR 017) is not shown, as the armour fits a flat torso, except while her look
  is being edited. Her inventory screen (`NpcInventoryMenu`, drawn with the game's chest art and a
  column for what she wears) opens on a sneaking right-click with an empty hand, for her editors
  (ADR 017) and her home's people (`NpcInventoryAccess`), asked again every tick it stays open;
  shift-clicks go where a player's would. While it is open she stands still for them. Her armour wears
  as a player's does. At her death everything drops whole, even where mobs drop no loot (it is hers,
  not loot). A Home Deed in the off hand keeps its own click. Not yet drawn: her off hand (it needs a
  mirrored render), an elytra, and a carved pumpkin or anything else worn on the head that is neither
  armour nor a mob's head. To see in play: the screen and the armour on her, which run on the client,
  where the game tests do not reach; GeckoLib turns the pose with each bone already, so the armour
  layer turns neither its part nor a worn head again, and boots and the waist are sized as the leg or
  body they hang from.
- *Step 1, her hands, first part (2026-10-09):* her main hand is the hotbar slot she holds
  (`PlasticNpc.getItemBySlot`/`setItemSlot` on the server, saved as `SelectedSlot`; a client is shown
  what the server sends), so what she holds is in her pack and there are no copies for show; a copy an
  older save kept in her hand is dropped on load. A task takes up what it needs with `NpcHandle.hold`:
  from the hotbar by choosing its slot, from the rest of the pack by swapping it into a free hotbar
  slot, else one holding nothing enchanted, else the one she holds, as the game's pick-block does, and
  from her off hand into her pack (a free hotbar slot, else what she holds moves to a free pack slot;
  hands are swapped only with a full pack and only for something held for nobody, since deliveries
  take from her pack alone and only her pack is counted for whom she holds what); she keeps holding it
  after the task, as a player would. MCA's villagers work with the thing where it is in their
  inventory, unshown, and a tool that breaks there is heard. Tools are known by what they can do
  (NeoForge's `ItemAbilities`), so modded ones count, and only her own are used (`HeldFor.ownOne`):
  never one she holds for anyone, the asker included, as wear would change the kind their claim is
  counted by. CHOP needs her own axe and FISH her own rod, or the new `NO_TOOL` (protocol 19) says she
  has none of her own. Until chopping is log by log, the felled tree wears her axe a point a log
  (Unbreaking applies); a rod wears a point a catch, its Lure shortens the wait and its Luck of the
  Sea is the loot table's luck, until fishing casts a real hook; one that breaks mid-task still brings
  what was cut or caught. Food held out to her she takes into her pack and hand and eats from there,
  as hers, so what she holds for that player stays theirs; with no room for it, from their hand as
  before, still holding whatever she held (cosmetic).
- *Step 1, her hands, second part (2026-10-10): chopping log by log.* Her hands are a player of their
  own (`HandsPlayer`, a NeoForge fake player that never joins the world), one per world and asker,
  made with the asker's profile, so protection mods judge what her hands do as the asker's; for one
  action (`NpcHands`) it stands in her place, looks where she looks, holds the very stack she holds
  and wears what she wears (their attributes and enchantments, so Efficiency and Aqua Affinity count),
  and it asks her whether it is on the ground, has its eyes in water or is hasted; afterwards
  everything goes back, a broken tool leaving its slot empty. A block is broken by `Digging`: the
  game's dig time for those hands (`getDestroyProgress`, which other mods' break-speed hooks also
  see), cracks shown to everyone, hits heard, then `destroyBlock` in the asker's name, which fires the
  break event protection mods and FallingTree hear, drops through the game's loot (Fortune, Silk
  Touch) and wears the tool as for a player. Only within a survival player's reach of her eyes
  (`NpcReach`, 4.5 blocks, to the nearest point) and only what she sees, leaves stopping her aim as
  they stop a player's; stepping away starts the block over. CHOP cuts from the bottom up
  (`TreeChopping`): the wood at the lowest height first, from beside the trunk, then from where it
  stood, looking up; a leaf of the tree (never a placed one), a vine or a cocoa pod in the way of her
  aim she clears first by hand, leaf after leaf along her aim, each asked on the asker's authority.
  She takes on only a tree that will not be left floating: one she can finish herself, every block of
  its wood within reach of somewhere she can stand once the wood below is cut and seen from there past
  nothing but what she may clear (so a tree taller than about seven logs waits until she can climb, §3
  step 7), or one that FallingTree, as its settings file says it is set up, brings down whole for her
  when she cuts its first log: her hands never sneak and carry no player tags, her axe has no chopper
  enchantment, and its wood and her tool must not be denied, nor her tool left off a list of allowed
  ones; shifting down a log at a time is not felling; FallingTree's defaults fell up to 100 logs,
  Duskendale's 1,000. Trees are judged in order, only until one she can get to is found. Trees there,
  but none she could finish, are no tree for her if she could get to one, and "no way there" if not.
  Every log is still asked on the asker's authority before the first is cut (`BreakPermission`): one
  off limits and none is cut. What her breaks drop (`BlockDropsEvent`, by the hands that broke it, and
  only what reaches the world) she picks up as a player does, within a player's pickup reach once its
  delay is over; what fell farther off she walks to, what came to rest on leaves she clears the leaves
  under from below, and she gives up on what she gets no closer to for two seconds; anything else on
  the ground is not hers to take. If her last axe breaks on a tree, she finishes it by hand, as a
  player would. The leaves are no longer brought down with the trunk (`FallingLeaves` and
  `TreeFelling` are gone): they decay as the game decays them, or as FallingTree does where it is
  installed. Known, accepted: whether she may clear a leaf is asked as she comes to it, so a claim's
  edge through a canopy, refusing the only leaf in the way of a branch, could leave that branch
  standing over a cut trunk; FallingTree's minimum of leaves around a tree and its scan limit are not
  read; what her hands do may credit the asker's advancements (an axe's wear) and follow the asker's
  per-player modes in other mods (a held vein-mining key); the hands' first making in a world may load
  the chunks at its spawn, as NeoForge's own fake players do; someone else's dropped item of the same
  kind may merge into one of her drops and be brought with it. Not yet: her food bar (step 1, part 4).
- *Step 1, her hands, third part (2026-10-10): handing over by toss.* What she brings (fetched,
  cooked, cut or caught) she tosses at the player's feet as the game throws a player's dropped item
  (`NpcToss`): from just below her eyes, towards them, with a player's two-second pickup delay;
  nothing goes straight into their pockets any more. Only what their pockets have room for, as a
  considerate player hands things over: the rest she keeps, and with no room at all she says their
  inventory is full, rather than leave things to lie and vanish after five minutes. Each toss is meant
  for that player (the item's target): no other player picks it up, nor she; mobs and hoppers, which
  heed no target, may, as with any tossed item. Once out in the world it is theirs in her record
  (`HeldFor`); an item the world refuses (another mod's item limit) stays in her pack and is not
  given. Still only what she may hand them, never what she holds for someone else. While collecting
  what she cut, she waits for a falling drop to come to rest before deciding how to get it.
- *Step 1, her hands, fourth part (2026-10-10): fishing with the game's hook.* She casts the game's
  own hook (`NpcFishingHook`, the game's FishingHook as a type of our own) held by hands in the asking
  player's name, as all her hands are, so protection mods judge her hook as theirs: one pair per NPC
  and asker, not shared, as a hook belongs to one player and outlives a tick; they stand where she
  stands and hold her rod while the hook is out. So the bite and the catch are the game's: Lure
  shortens the wait, Luck of the Sea and open water improve the catch, treasure included, rain helps,
  and other mods hear of each catch as a player's (`ItemFishedEvent`). Two access-transformer lines
  open the hook's own constructor, which alone keeps Lure and luck, and its bite timer. She reels in a
  few ticks after the bobber goes under, as a player reacts; a cast that does not settle in the water,
  as the hook judges it (the water of its own block, the bobber floating above it), she reels in and
  casts again, and after three misses she gives up on the spot; with nothing biting for a minute she
  casts again. Each reel wears the rod as the game says (a fish 1, the bank 2). The catch flies to
  her; she picks it up and brings it by toss. Clients are told who holds the rod instead of her hands,
  which they cannot see, so the bobber shows and the line runs to her hand (`NpcFishingHookRenderer`,
  as the game draws a player's from outside); to see in play. Known: a catch's experience orbs appear
  at her feet and go to the nearest player, until she earns experience herself (part 4); her catches
  may count for the asker's advancements and quests, as her breaks do; her hook may catch on a
  creature or an item in its path, and she reels it in, as a player's would, the reel counting as a
  missed cast. Collecting what she cut, she clears leaf after leaf along her aim to get at a log that
  came to rest up in the leaves, even one lying on a leaf's edge with its middle over air.
- *Step 1, her needs, first part (2026-10-10): her food bar.* She has a player's food bar (`NpcFood`)
  with the game's own numbers (FoodData): what she does tires her (exhaustion, carried over from what
  her hands do, from her jumps, and from hurt that gets past her armour), which spends saturation
  first, then food; full and saturated she heals quickly, well fed slowly (she never healed before),
  and starving she is hurt as the difficulty allows, all as the regeneration rule says; in peaceful
  the world feeds and heals her as it does a player. Saved with her; an older save is a full stomach.
  She eats as a player eats, taking the food in hand and using it (the game's own use of an item, with
  its particles, sounds and events), and the game's food does what it does: its effects, a stew's bowl
  into her pack. Idle, below 15 food or hurt below 18, she tops up (Mineflayer's auto-eat) with the
  best of her own food: never food she holds for someone, nor food that does more than feed (golden
  apples, rotten flesh, chorus fruit, a suspicious stew, a honey bottle, whose glass the game gives
  only to a player), though starving she eats what only makes her hungrier, as a player would, never
  poison; a meal taken from under her ends. What she is given to eat (EAT) or shares (GIVE_FOOD's
  meal) now feeds her too. Her food bar is in the state the client is sent (protocol 20; an NPC
  without one, MCA's villagers, is always full): at 6 or less, too hungry to sprint, she leaves hard
  work for after a meal, saying why (cooking excepted: it is how she would eat), and her reply is told
  she is hungry, or starving, so she can say so.
- *Step 1, her needs, second part (2026-10-10): experience.* She earns experience as a player earns it
  (`NpcExperience`, the game's level curve): what her hands' breaks drop (ore, by `BlockDropsEvent`,
  taken before it becomes orbs), what her catches give, and what a furnace kept for its cooking when
  she takes her meal from it, as a player's taking pops it and then spends it (an access-transformer
  line clears the furnace's tally, which the game clears only for a player; otherwise the same
  experience was paid again at every pop); the last two by catching the orbs as they appear, each paid
  for as many as merged into it (a second access-transformer line reads an orb's count). Mending on
  what she wears or holds takes its share first, as from a player's orbs. Each comes with the orb's
  chime. Saved with her. At her death she drops what a player would, seven points a level, at most a
  hundred, whoever or whatever killed her, even where keepInventory keeps a player's, as she drops all
  she has. MCA's villagers earn none: the orbs are left for players, as before. Known: an orb that
  merges at once with one already lying where it appears is not caught, and stays for players. Not
  yet: spending it at an anvil (REPAIR, step 3), and showing her level.
- *Step 1, her movement, first part (2026-10-10): doors, gates, sprinting.* She walks through wooden
  doors and fence gates as a player does: the game's own pathfinding with doors opened
  (`setCanOpenDoors`) and a closed fence gate counted as the wooden door it is to a player (to the
  game's mobs it is a fence). A door or gate on her way within arm's reach she opens by hand
  (`NpcDoors`: her hands' right-click, after the game's own check for a player's, spawn protection and
  the world border, so protection mods have their say too). One she opened she closes behind her once
  past it, with nobody in the doorway and no player within four blocks, who may be coming through
  after her; one she did not open she leaves as it was, and an iron door no hand opens. Her hands act
  in the name of the player she works for, else of whoever placed her (her home is theirs), else her
  own, made from her id, whose hands earn no advancements. A refusal keeps her in, and she leaves that
  door be for five seconds before trying it again rather than asking every tick. With ten or more
  steps to go she sprints, the game's own sprint and its speed, unless too hungry to (6 or less), in
  water, or eating; sprinting tires her a tenth a block and swimming a hundredth, a player's rates,
  and a jump of two blocks or more between two steps (a teleport) is no walk. Known: in her offline
  owner's name her hands hold that owner's advancement record until they log in (NeoForge never takes
  an online player's); what the hands earn there is the owner's, but its reward would go to the hands,
  and it is kept only if the owner logs in before the server stops. Not yet: trapdoors, and ladders
  and vines (the next part).
- *Step 1, her movement, second part (2026-10-10): ladders and vines.* She climbs ladders and vines
  as a player does, up and down, and whatever a mod makes climbable (`isLadder`). The game's mobs
  never plan a climb: their pathfinder takes a ladder for air to fall through, a way asked for off the
  ground is refused, and their steering hops them up a ladder they only walk past. Hers (`NpcWalking`)
  takes a ladder or vine with more of it below for somewhere to be, as a floor, with a step up to one
  above her and down to one below. The lowest block of one hanging over a drop, water or lava is no
  floor, since from it she would only slide off (the review found her way could end there, nearest to
  an end out of reach); she still climbs onto it from below, jumping for vines that start above her
  head. Under water a ladder is water: she floats there, and a way planned there starts where she
  floats up to, as the game starts a swimmer's. Blocks are read from the region the
  pathfinder plans in, as the game's own are; `isLadder` is given the world, as a region is not one (the
  game's only reader, the trapdoor's, looks at the block below). A way planned while she climbs starts
  where she holds on, not at the ladder's foot, and she follows it there as on the ground; her skills'
  own walking and their "can she get there" plan there too (`ReachableTargets.plansFromHere`: they had
  copied the game's rule, ground or water only, and left her hanging). On it she
  keeps to its middle and does not walk into its wall, which would climb her: she goes up holding
  jump, at the game's climbing speed, and down letting go, at its sliding speed, so a long way down
  costs her no fall, sprinting or not. Her walking pace stays set meanwhile, so the navigation still
  gives up a way she makes no headway on. Stopped on one, she holds on where she is, as a player
  sneaking does, rather than sliding to its foot (a follower behind someone on a ladder went up and
  down); a blow still knocks her off, as it would a player. Out at the top she steps out still holding
  jump, so she climbs on as she goes (walking alone, a vine left her sliding back until she reached
  the wall, and a follower's way, planned afresh twice a second, never got her over); off at the foot
  she steps without the mobs' hop, which would lift her and drop her further. Not yet: scaffolding
  (down it a player sneaks), and trapdoors, so a closed hatch over a ladder is a lid to her.
- *Step 1, her movement, third part (2026-10-21): trapdoors.* A shut trapdoor over a ladder, which
  open would be part of it (the game's rule: it faces the ladder's way), is a hatch to her: her
  pathfinder counts it as part of the ladder, and her door goal opens it on her way, up or down, by her
  hands' right-click as for doors (claims and spawn protection have their say), and shuts it behind her
  once two blocks past, unless someone is in it or a player is near. She clicks it as a player would,
  on its underside from below and its top from above. She opens one only where her way climbs through
  it: a trapdoor lying on a floor, even over a ladder, she walks over shut, as a player does; an iron
  one no hand opens; a hatch facing another way than its ladder, which a player could not climb
  through either, is a lid. That ends her movement in step 1: she walks, sprints, jumps, swims as the
  game's mobs swim (at the surface), climbs, and opens doors, gates and trapdoors. Known: a hatch that
  protection refuses stays on her ways, so she climbs up to it and tries again every five seconds, as
  at a refused door, but holding on to the ladder. Not yet: scaffolding.

## Steps

1. The body and the containers. 2. Company and affection. 3. Items and making. 4. The farm and the
animals. 5. Mining. 6. Danger, the urn first. 7. Digging and bridging. Each is recorded as built here
before the next starts.
