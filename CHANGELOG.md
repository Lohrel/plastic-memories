# Changelog

All notable changes to Plastic Memories are tracked here. Changes under `[Unreleased]` are not yet published as a release.

## [Unreleased]

### Added

- She gets about as a player does (ADR 027): she opens wooden doors and fence gates in her way and closes them behind her, unless a player is close behind her (in the name of the player she works for, or of whoever placed her, so a claim or spawn protection can keep her out; never iron doors), and sprints when she has far to go, unless too hungry; sprinting and swimming tire her as they tire a player. She climbs ladders and vines, up and down, as a player does, and holds on where she stops on one. She opens a hatch over a ladder to climb through it, and shuts it behind her.
- She earns experience as a player does (ADR 027): from the ore she breaks, the fish she catches and the furnace she cooks at, on the game's own level curve, kept with her; Mending on her gear mends from it; at her death she drops what a player would.
- She has a player's food bar (ADR 027), with the game's own numbers: work tires her, saturation goes first, then food; well fed she heals (she never healed before), starving she is hurt as the difficulty allows. Idle and hungry she eats the best of her own food as a player eats (never food she holds for someone, nor golden apples, rotten flesh or chorus fruit), and what you give her to eat feeds her. Too hungry to sprint, she leaves hard work for after a meal and says she is hungry. Protocol 20.
- She fishes as a player fishes (ADR 027): with her own rod she casts the game's own hook, reels in when the bobber goes under, and brings what bit. The bite and the catch are the game's: Lure, Luck of the Sea, treasure in open water and rain all count, each reel wears the rod, and other mods see her catches as a player's. You see her bobber and her line.
- She hands things over as a player does (ADR 027): what she brings, fetched, cooked, cut or caught, she tosses at your feet with a player's pickup delay, meant for you (no other player picks it up), instead of putting it into your inventory. Only what your pockets have room for: the rest she keeps, and says when your inventory is full.
- She chops as a player chops (ADR 027): log by log with her own axe, taking a player's time for it (Efficiency counts), the lowest first, from beside the trunk and then from where it stood, looking up; cracks show and the hits are heard. Each break is made by a player of her own that stands in for her, in the name of the player who asked, so protection mods and FallingTree treat it as theirs: where FallingTree is installed, her first log brings the whole tree down. What falls she picks up and brings. Leaves, vines and cocoa in the way of her aim she clears by hand, and leaves something fell on she clears so it drops. She takes on only a tree that will not be left floating: one she can finish from the ground (about seven logs tall), or one FallingTree, as it is set up, brings down for her. If her last axe breaks on a tree she finishes it by hand. The leaves now decay as the game decays them instead of falling with the trunk.
- Her hands are a player's (ADR 027): her main hand is the hotbar slot she holds, and what she holds is hers, from her pack, never a copy for show. She takes up what a task needs as a player would, choosing its hotbar slot, swapping it in from her pack, or swapping hands. She chops only with her own axe (never one she holds for someone), which wears a point a log, and fishes only with her own rod, whose Lure shortens the wait and Luck of the Sea improves the catch, a point of wear a catch; without one she says so (new `NO_TOOL` result). Food held out to her she takes into her own hand to eat. Protocol 19.
- She has a player's inventory (ADR 027): a pack of 36 (hotbar and main inventory), the armour she wears, which protects her and shows on her, and an off hand. Sneak and right-click her with an empty hand to open it; whoever placed her, operators and her home's people may give her things and take them. At her death everything she has drops, as a player's does. Saves from before load their 8 slots into the first 8.
- She fetches the item and count asked for (ADR 025, step 2): "bring me 12 iron ingots" or "get my iron pickaxe" brings that item from her home, looked for only where its kind is kept (food in the kitchen, armour in the bedroom, the rest in storage), going on from chest to chest until she has enough. "Bring me 6 apples" brings apples, not whatever food comes first. The item is chosen on the player's client among what she knows is there, by its name in the game's language or English; the count by rule (one tool, weapon or piece of armour, four of anything else). Only the item id and count reach the server, which checks them against its own items. Fewer there than asked, her reply says so as she sets off ("there were only 8"), and how many she brought when she is done; none of it there, she says what she looked for and where. Items she carries are her home's too: with a home, only its people may ask for them (food she carries she still shares with anyone). Carrying fewer than four bits of food, asked for food she now tops up from the kitchen rather than handing over what she has. Also `/plasticmemories do fetch_item <words>`. Protocol 17.
- She knows what her home holds (ADR 025): before each message the server tells the player's client what she carries and what each area of her home holds (item ids and counts, at most 15 kinds each, only to the home's people), and her reply is told it as fact, so "is there anything to eat?" is answered truthfully and she can offer to fetch it. Items are named by the player's own game, in their language. Replaces the old "could she cook?" hint. Protocol 16.
- Homes (ADR 021, step 4): a **Home Deed** (crafted from paper and any wooden door) marks a home and its kitchen, storage, bedroom and bathroom, each with two opposite corners; sneak and right-click the air to pick what to mark, sneak and right-click inside an area to clear it. Right-click an NPC to have her live there (sneak to let her go), a player to make them a member. Only the home's owner or an operator changes it; an NPC is housed by whoever may dress her. Homes never overlap; at most 8 per player; a fresh deed clicked inside your home marks it again, and sneak-right-clicking twice inside it, outside any area, deletes it. Saved with the world, versioned.
- Containers follow the server's protection (ADR 027): she opens a chest, barrel or furnace when the player asking could open it themselves (the game's rules and protection mods, checked at the container), wherever it is. Her home's areas only say where things are kept: food and cooking in its kitchen only, the rest in their areas; with nothing in the kitchen, she says she found nothing there. With no home she looks in the containers around her (16 blocks). A container the asker may not open is reported as protected (a claim, spawn protection, a lock), one with a block or an animal on its lid as in the way, never as empty. What she takes from a chest or furnace for a player is theirs until she hands it over, even on a later request, and goes to nobody else; her own food she shares. An item named in full is looked for even when she was not told it is there, and with nothing named she asks which item. Protocol 18.
- A local decision model decides what an NPC does, in two stages (category, then skill), off the game thread; the language model only writes the words (ADR 010, ADR 014).
- Chopping fells the whole tree, like FallingTree: she chops at the foot for a while (longer for bigger trees), then every log of that wood joined to the trunk comes down at once, branches and wide trunks included; a tree is felled whole or not at all, so nothing is ever left floating. Left standing: trees over 256 logs, trees joined to other wood of their species that is not their own (a cabin built against them, a building their branches touch, a neighbour's trunk), and any tree with a block the asking player may not break (checked for every block before anything is cut). Works alongside the FallingTree mod: her checks are raised in FallingTree's own terms, so it no longer fells the tree in the player's name with their axe.
- NPCs choose targets they can reach (ADR 021): chopping, bathing and fishing try the nearest few trees or spots and take the first one the pathfinder can reach; if none can be reached, she says so at once. Chopping credits wood only for logs actually removed. First in-world game tests (`./gradlew runGameTestServer`).
- The server answers first (ADR 014): when the NPC agrees to a task, her reply waits for what the server actually did (started, done, or why not) and says that, so she never promises something she is not doing. How a task ends later (done, or failed halfway) is told in her next reply. COOK checks for raw food and fuel before starting.
- The full decision cascade (ADR 014) with the v12 models: a gate reads whether anything is asked for, a router picks the group of skills, the skill model picks the skill. On the play set of real chat lines it reads 0.952 (was 0.890). 19 more skills are recognised though not built yet (eat, fetch and store items, craft, smelt, repair, plant, animals, sleep, defend, keep watch, shelter, hold hands, sing, bow, a gift), so asking for one is understood and answered as not yet possible. Protocol 13.
- 21 skills: cook, fetch food, share a meal, chop, fish, follow at the player's pace, wait where the player points, stop, face the player, look at what the player points at, show the way to a village place, sit, watch the sky, bathe, hug, kiss, dance, wave, a playful shove, pet an animal, say how she feels.
- The NPC is told what it can see: what the player points at, the time of day and the weather.
- The all-in-one jar (`bundledJar`) carries the decision model for Windows and Linux and unpacks it on first use, checked against SHA-256 checksums; an unfinished unpack is never loaded.
- `/plasticmemories do <skill> [words]`, `/plasticmemories stop` and `/plasticmemories debug`.
- The character-cards and lorebook-inbox folders are created when joining a world.
- Client-local lorebook and character-card library with inactive-by-default imports.
- Automatic inbox scanning when the lorebook library opens or refreshes.
- Duplicate-safe storage for files already imported from the inbox.
- Support for SillyTavern-compatible World Info, Character Card V1/V2/V3 JSON, PNG/APNG card metadata, `.charx` packages, and native Marinara envelopes.
- Automatic compatibility selection: native Marinara envelopes use Marinara semantics; other supported sources use SillyTavern semantics.
- Private prompt integration for activated lorebooks and locally bound character cards.
- Persistence migration for libraries created with the removed legacy profile names.

- Character-cards folder (`config/plastic_memories/character-cards/`) with a private portrait picker. PNG portraits and `.charx` icons are shown.
- Personas: saved player personas (name + description) with an active one, per-NPC locks, a manager screen (`/plasticmemories persona`) and `/plasticmemories persona next`.
- `{{user}}`/`<USER>` and `{{char}}`/`<BOT>` macros in cards, lorebooks and profiles are replaced with the persona and NPC names.
- "My card" view on the NPC profile screen: see and edit your card's fields for that NPC without changing the file.
- Lorebooks can be switched on for a single NPC, in addition to all NPCs.
- At-depth lore placement, inserted into the chat history like SillyTavern and Marinara.
- Optional sampling settings (temperature, top P/K, min P, penalties, max tokens), sent only when set.
- Compatibility fixtures for every saved format, and migration support for NPC profile data.
- Our own NPC (ADR 015), drawn with GeckoLib in the player-skin layout: placed with a spawn egg or `/plasticmemories npc spawn`; walks, runs, sits, waves, hugs, kisses, eats, and holds the axe, rod or food its task uses (never dropped).
- Appearance editor (ADR 017, `/plasticmemories appearance`): height (40% to 110%) and build, skin, eyes, hair and clothes layers, wide or slim arms, chest with a size slider, and sex. Operators, the host and whoever placed the NPC may change it; everyone sees the same look. A towel replaces the clothes in the bath.
- Drawing your own parts (ADR 018): a pixel editor for skin, eyes, hair and clothes on the unfolded skin layout, with the NPC wearing the drawing live; brushes (size 1-4, square or round, normal/lighten/darken/dither), fill, rectangle selection (fill, erase, paint inside it), a hue/saturation/brightness picker with opacity, palette, recent colours and hex, mirror, undo and redo, keyboard shortcuts. Drawings are PNGs in `config/plastic_memories/appearance/<layer>/` (files dropped there work too). A drawn part is uploaded to the world when a look using it is saved, and other players fetch it from the server. `/plasticnpc parts` and `/plasticnpc parts clear` show and clear the drawn parts no NPC wears.
- The chest has its own texture area at double resolution (x 56-63, y 16-47 of each part), filled from the torso unless drawn, so a bigger chest no longer looks stretched; the part editor shows it and can refit it from the torso.
- NPCs blink and show expressions (ADR 019): closed, happy, sad and angry faces, made from the eyes automatically or drawn by hand in the part editor (x 0/24/32/56, y 0-7 of each part). Happy while waving, eating or petting; eyes closed in hugs, kisses and the bath; sad when hurt; and a smile or frown as the NPC answers, from the reply's tone (only the expression is sent to the server). Protocol 12.
- Importing a skin (ADR 020, Import in the appearance editor): drop a PNG on the screen or pick one from `config/plastic_memories/appearance/import/`; old 64x32 and slim skins are read too. A first guess sorts every pixel into skin, eyes, hair or clothes (the skin layer's gaps filled with the skin tone); a brush, a one-click wand, a selection and a tone picker fix it, with the NPC wearing the result. Saved as four parts and a preset.
- Saved looks (presets) in `config/plastic_memories/appearance/presets.json`, from the appearance editor's Presets button.

### Changed

- The appearance screen is now her wardrobe (ADR 032, step 4): tabs for her body and each occasion, a strip of thumbnails per slot showing her wearing each part (built in and your own), and one Save that dresses her. Each occasion other than Everyday can have her own outfit or fall back; "=" wears her everyday one in that slot. The thumbnail clicked can be edited (your own: redrawn everywhere; anyone else's: copied), renamed, copied, deleted or taken into your wardrobe. Saved outfits go into any occasion of any NPC; saved looks hold a whole character. The old parts library and presets screens are gone.

- Your parts are now a wardrobe (ADR 032, step 3): config/plastic_memories/appearance/wardrobe.json gives each part file a lasting id, so a renamed or redrawn part is still the same item, and remembers its earlier pictures. Saved looks live there now and wear each item's newest picture; your presets.json looks are adopted the first time (presets.json itself is left as it was). Folders for hats, tops, bottoms, shoes and accessories are read too.

- She changes by herself (ADR 032, step 2): into her sleepwear while asleep, her swimwear in water over her waist (kept on for three seconds after, so a shore does not flicker), her bath wear in the bath. The server decides and every player sees the same. Until the wardrobe screen lets them be chosen, swimwear is her underclothes with her everyday hair, and sleepwear her everyday clothes.

- An NPC's look is now her body and an outfit per occasion, Everyday, Sleepwear, Bathwear and Swimwear, each with hair, hat, top, bottom, shoes, a full outfit and three accessories (ADR 032, step 1). Nothing new to choose yet: the appearance screen still sets Everyday's hair and full outfit and the bath wear. Hair is now drawn over the clothes, so long hair falls over a dress. Looks saved before load with their clothes as Everyday's full outfit; an older build shows a newer look but cannot change it. Saved looks keep every outfit. A world keeps up to 256 drawn parts per player and 4,096 in all (was 64 and 1,024). Protocol 26.

- `/plasticmemories wait` is now `/plasticmemories stop`; WAIT means going to wait where the player looks.
- Skill results and "thinking" no longer appear in chat unless developer messages are on; typed commands always report their outcome.
- Multiplayer protocol version 9: every player needs the same jar.
- The lorebook library holds lorebooks only; character cards moved to their own folder.

- Lorebook-library UI now focuses on activation, deactivation, binding, removal, and refresh instead of manual per-file importing.
- Chub is no longer a separate runtime compatibility profile. Chub-hosted card and lorebook files are handled through supported SillyTavern-compatible shapes.
- Ordinary lorebook activation remains client-global; character-card bindings remain scoped to a local world/player/NPC tuple.
- Client conversation orchestration now owns provider, memory, profile, skill, and lorebook request flow in one client-side coordinator.
- Gradle now resolves the pinned MCA Reborn dependency into ignored build output with checksum verification instead of requiring a local `run/mods` JAR.

- The mod now defaults to the provider's own temperature instead of forcing 0.
- Lorebook entries with unsupported placements or regex keys are skipped one by one instead of blocking the whole lorebook.
- Lore over the prompt budget is trimmed by priority instead of failing the message.

### Fixed

- Character cards with `spec_version` (every real V2/V3 card) and a character book were rejected.
- Character-book entry settings stored under `extensions` (position, depth, role, probability, groups, timing) were ignored.
- SillyTavern positions were read with Marinara's numbering, and `depth` blocked before-character entries.
- `useProbability: false` was ignored.
- Unreadable, corrupt, or newer-version save files could be overwritten with empty data. NPC profile data from a newer version is now kept read-only.
- NPC profile data no longer passes through vanilla's level data fixer.

- Marinara prompt roles now accept both numeric values and string names such as `system`, `user`, and `assistant`.
- Imported lorebooks preserve keyed entries, secondary-key behavior, disabled/constant state, insertion metadata, timed activation data, and recursion controls instead of flattening them silently.
- Unsupported runtime features and unsafe semantic approximations now prevent activation with structured diagnostics.

### Privacy

- Minecraft writes every chat line, private conversations included, to the player's own `logs/latest.log`. The docs now say so wherever they ask players to share logs.
- A skill request carries at most one bounded argument (a place name for SHOW_ME), read from the message on the client; the words never leave it.
- Imported files, normalized lorebooks, card bindings, activation state, provider credentials, and private memories remain client-local; activated content is included only in requests sent to the configured provider.
- Imported content is not placed in Minecraft packets, server saves, or server logs.
