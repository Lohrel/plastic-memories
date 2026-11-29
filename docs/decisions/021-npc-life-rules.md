# ADR 021: NPCs live by players' rules: inventory, tools, a home, and an urn

- Status: Accepted (rules); built in steps, see Order
- Date: 2026-09-24
- Builds on: [ADR 014](014-outcome-first-cascade.md) (the server answers first), [ADR 015](015-own-npc-entity.md) (our own NPC)

## Context

Research into Mineflayer (a library for player-like bots) and our own playtests point the same way:
an NPC is believable when she works with what she has, where she lives, and the world pushes back.
Today her tools are conjured for show, she opens any chest the asking player could, and her death is
final. These are the rules from now on.

## Decision

### She has what a player has

- A player's inventory: hotbar, main inventory, armour and off hand. It persists with her, versioned.
- Work uses only what she carries. Chopping needs an axe in her inventory, mining a pickaxe, defending
  a weapon; tools take normal durability damage and can break. No tool is ever conjured for a task.
- She gets drops the way a player does, and what does not fit falls to the ground.
- An inventory screen, like a player's, lets people give her things and take them back. Who may open
  it follows ADR 017's editors (operators, the host, her owner) and players associated with her home.

### A home, marked in the world

- An item marks a home and named areas within it: Kitchen, Storage, Bedroom, Bathroom. Positions come
  from the player's clicks in the world, validated by the server; never from the language model.
- NPCs are assigned to a home explicitly; several may share one. Players are associated with a home
  explicitly too. Home access is separate from any land-claim mod, and never overrides one.
- *Changed by ADR 027 §2 (2026-10-09): whether she may open a container is the server's protection,
  asked as the player who asked her, wherever it is; her home's areas organize where things are kept,
  and with no home she looks around her. The two rules below on chests are kept for the record.*
- **She opens chests only inside her assigned home**, when normal access and protection allow it.
  Outside it she will not, even when asked. **With no home she opens no chest at all**; she works from
  her own inventory. Area names guide her choices (food from the kitchen), they grant nothing.
- Every transfer rechecks location, permission, contents and room just before it happens. NPCs sharing
  a home never duplicate items or promise stock another has taken.

### Danger

- She may seek shelter and defend on her own. Attacks are reactive, against hostile mobs only, and only
  for a threat to herself, another NPC of her home, or a player associated with it. Strangers do not
  trigger it; nothing is attacked on sight; never players, other NPCs, pets or neutral animals.
- Cooldowns, time limits and a maximum pursuit distance. An emergency may interrupt work; the
  interrupted task still reports what happened and keeps account of its items.
- Needs and personality (ADR 016) may later decide whether she fights, warns, retreats or hides, never
  past the rules above.

### Death: the urn

- When she dies, her items drop as a player's do, and an **Urn** is left where she fell, holding who
  she is: name, look, relationships, home, memories kept on the server.
- Using a **Totem of Undying** on the urn consumes it and brings her back. The urn can be picked up and
  carried; it keeps her. Its data is versioned like hers.

### Unchanged boundaries

The decision model and the language model choose only registered skills. They never give coordinates,
commands, targets or inventory changes; the server chooses targets and makes every change on its own
thread. Private dialogue stays on the client. Pathfinding never digs or builds to reach a goal.

## Order

1. Reachable targets: try a few candidates (trees, chests, furnaces, water) and pick one the pathfinder
   can reach; arrival rules per task (next to a chest, in reach and sight of a block, following at a
   distance). Drops only for a block actually removed. *Built for trees, bath water and fishing water
   (ReachableTargets, BlockSearch), with game tests; per-task arrival rules and chests/furnaces next.*
   *Chopping fells whole trees (TreeShape, TreeFelling), FallingTree-style; compatible with the
   FallingTree mod (FallingTreeCompat). Whole or not at all: a tree is left standing if it is over
   256 logs, joined to wood that is not its own (below its foot, beyond 8 blocks, at ground level
   beyond its trunk, or standing on the ground away from it: a building), or if any of its blocks is
   off limits to the asking player. In dense same-species groves this leaves more trees standing
   than FallingTree would fell; safe over sorry. The crown falls a moment after the trunk
   (FallingLeaves): the leaves the game would let decay, those left with no log in reach, are broken
   at once, dropping their saplings and apples; a crown grown into a neighbour's is held by that tree
   and stays, as in the game.* *She looks for a tree up to 128 blocks around her
   (the one the player looks at first; block by block within 16 blocks, beyond that trees standing in
   the open, chunk by chunk and only in chunks already running), with a longer path reach for that
   task alone. FOLLOW, WAIT and STOP can be asked from 64 blocks by typed command, other skills from 32;
   chat reaches 32 (ADR 004, earshot, 2026-11-28). EAT: she eats
   what the player holds out, else her own food, never from a chest.*
2. Task phases on the server, and her speaking up when a running task fails.
3. The player-like inventory and its screen; then real tools and durability.
4. The home and area item, shared homes, chests only at home. *Built (2026-09-25): the Home Deed
   marks a home and its areas with two opposite corners each (HomeMarking, HomeDeedItem), at most
   64 blocks across and 32 high, areas inside it and not overlapping; saved per world
   (HomesSavedData, v1 fixture). The owner or an operator changes a home; members are added by
   right-clicking a player; an NPC is housed by whoever may dress her (ADR 017). She opens chests,
   barrels, furnaces and smokers only inside her home's area for the task (HomeContainers), checked
   at the start and again at the container; food and cooking use the kitchen (ADR 025). With no home
   she opens none: NO_HOME. Only for the home's owner, its members and operators (NOT_A_MEMBER);
   both halves of a double chest inside the area; at each container, a right-click event in the
   asking player's name, which claim and protection mods may cancel (OpenPermission). Its handlers may
   act as well as refuse (pick the block up, place the held item, say "you may not"), so it is posted
   for the off hand and asked once per player and block every five seconds; untested with claim mods,
   to be seen in play. Homes never
   overlap, at most 8 per player (operators excepted); a fresh deed clicked inside one's own home
   marks it again, and two sneak-clicks inside it, outside any area, delete it. *2026-11-28: a click counts
   the block on the side it came from too, so a floor, wall or ceiling clicked from inside an area clears
   that area, and a click from outside the home never starts a delete.* Game tests: no home,
   bread outside the kitchen, a stranger asking, a furnace with no home.*
5. Shelter and defence; the urn and revival come with it, before any fighting ships.

## Consequences

- Until step 4 ships, the chest rule has nothing to point at; it lands together with the home item, so
  food tasks keep working until then.
- Until step 3 ships, tasks keep their show-only tools; real tools replace them in the same release as
  the inventory screen, so nobody is left unable to chop.
- Save data grows: a bigger inventory, homes, urns. Each is versioned with a frozen fixture.
