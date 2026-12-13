# SylvyesPvPHud

SylvyesPvPHud is a client-only Fabric HUD and quality-of-life mod for Minecraft **26.2**, designed for modern PvP (mace, spear, cart, etc.) and survival awareness. It provides configurable visual and audio feedback without changing gameplay mechanics or Minecraft server traffic.

The mod includes six modules plus the shared HUD Studio workspace:

- **Elytra Pitch Bar** — a configurable on-screen pitch reference for repeatable elytra approaches and mace dives.
- **Damage Counter** — displays accumulated fall distance, mace smash damage, and shield drain, with Reported and Calculated modes.
- **Attribute Swaps** — gives visual and audible feedback when the client registers an attribute swap.
- **Survival instincts** — warns when a totem should be moved to the offhand and displays configurable low-health and low-saturation alerts, including optional audio cues.
- **Reach Outlines** — highlights reachable placement faces in wireframe or tint mode, with independent liquid source outlines. Color, opacity, width, and hard-to-reach face behavior are configurable for each.
- **Vectors** — shows a motion-direction reticle and a configurable velocity readout. Useful for movement in elytra or for dealing maximum damage with a spear.

**HUD Studio** is the shared editor for overlay placement, size, colors, and previews.

Created by **Sylvye**. Source code: [github.com/Sylvye/SylvyesPvPHud](https://github.com/Sylvye/SylvyesPvPHud).

## Settings

Open **Mods → SylvyesPvPHud → Configure**, or assign **Open SylvyesPvPHud settings** under **Options → Controls → Key Binds → SylvyesPvPHud**. The shortcut starts unbound.

The mod checks GitHub Releases once per launch. If a newer stable version is available, **Settings → Overview** links to its release page.
Compatibility with **ModMenu** is also present.

Select a module from the directory. Each module has its own settings page and configuration file; HUD Studio edits the shared overlay styles.

### Settings profiles

Every module, behavior setting, and HUD layout belongs to the active profile. Open **Manage** on the Settings overview to create, duplicate, rename, delete, and share profiles. `/hudprofile` reports the active profile; `/hudprofile profile <name>` switches directly (quote names containing spaces), and `/hudprofile profile auto` clears a temporary override and reapplies the current server assignment. Toggle modules with `/hudprofile <module> on|off`; omitting the value reports the current state. Commands provide setting, value, and profile-name autocomplete.

Profiles may own exact multiplayer server addresses. Hostnames are case-insensitive, trailing dots are ignored, and an omitted port means `25565`; wildcard matching and DNS resolution are not used. One address can belong to only one profile. Joining a matched server selects its profile, an unmatched server keeps the pre-connect baseline, and disconnecting restores that baseline. A manual switch while connected lasts until disconnect. **Add current server** is available during identifiable multiplayer connections; single-player worlds are not assigned.

**Share** opens an offline export screen. **Copy shortest** uses a compact binary delta and a dense Unicode `SPH2:` string designed to fit a standard 2,000-character Discord message; **Copy ASCII** provides a URL-safe Base64 `SPH2A:` fallback. Very large profiles can be copied as numbered Discord chunks and reassembled by importing all chunk lines together. **Import clipboard** accepts both new formats, chunk sets, and legacy `SPH1:` strings, validates the complete payload, and creates a new inactive profile. Shared data excludes server addresses and internal IDs; name collisions receive a numeric suffix.

`config/sylvyespvphud-profiles.json` is the canonical, atomically replaced profile catalog. On first launch with profiles, the existing eight `sylvyespvphud*.json` files are combined into `Default` and retained as recovery copies. Invalid catalogs are backed up as `sylvyespvphud-profiles-invalid-*.json` before recovery.

### Player Tracker

Open **Player Tracker** in the sidebar. The **Tracker** tab configures the locator HUD, and **Outlines** configures player highlighting. Each tab has its own enable switch and profile settings.

Turn on **Outline**, **Shader**, or both to highlight players. Outline draws the player's list color around visible surfaces and equipment. **Outline weight** scales the border with the player's size on screen, so it grows on nearby players and stays visible at range. Minecraft's glowing effect keeps its normal color, priority, and through-wall visibility. Shader has independent **Glow intensity** and **Color intensity** sliders. Glow brightens visible skin and armor even with fullbright enabled. Color blends from the original colors to full multiplication by the list color. Held items keep their usual color and lighting. Outline starts on and Shader starts off. When you turn on Shader, its default intensities are Glow 0% and Color 100%.

Compare the original and highlighted player models in the settings preview. The preview updates as you change the settings, and you can cycle through your list colors before applying.

Open **Player Tracker → Outlines → Manage lists** to create a named list, choose its color, and add players by Java username. Each member’s head appears beside their name. Every list, including the pre-made green **Default** list, can be recolored, renamed, or deleted. List colors are shared across profiles. Adding a player to another list moves them there. Deleting a list removes its members’ highlight assignments.

`/playeroutline add <username>` uses the only list when exactly one exists. If you have multiple lists, specify a destination, as in `/playeroutline add Alex Arena Rivals`. Use `/playeroutline list` for all lists or `/playeroutline list Arena Rivals` for one list. Both commands offer list-name tab completion. `/playeroutline remove <username>` removes someone from their list. The client verifies Java usernames with Mojang and saves their account UUIDs. Lookup works from the main menu, singleplayer, and multiplayer with internet access. Stored names refresh when a listed UUID appears in the player list.

Lists save immediately to `config/sylvyespvphud-player-outlines-whitelist.json` and apply to all profiles. Apply or cancel appearance changes through the settings screen. Toggle the module with `/hudprofile player-outlines on|off`.

### Item Highlight

Open **Item Highlight → Items** to choose loot priorities. Each row has a color swatch and independent **Dropped** and **Inventory** switches (shown as **Drop** / **Inv** on compact layouts). **Add items** uses the shared searchable item selector. The color picker supports click-and-drag selection, hex input, presets, and a palette of colors already used in your list. All changes belong to the current profile and take effect with **Apply**.

**Dropped** controls visual scale (0.5–4×; default 1.5×) and colored outlines. Outlines respect walls and retain native glowing-effect priority. Only entries with Dropped enabled receive either effect. **Inventory** colors occupied slots in player and container screens, with 0–100% intensity (default 30%); the gameplay HUD hotbar is unchanged.

Defaults highlight elytra in gold, mace in purple, and TNT minecarts/crystals/obsidian/anchors in blue in both locations. Netherite equipment is blue and inventory-only. Wind charges, ender pearls, and golden apples are green and inventory-only; enchanted golden apples are gold and inventory-only. Toggle the whole module with `/hudprofile item-highlight on|off`.

### HUD Studio

Select an element to see a centered appearance sample, then choose **Edit position & size**. The layout editor shows a scaled view of the whole screen with the other elements muted for context. Drag the selected text or bar to move it, drag its bottom-right handle to resize it, use arrow keys to nudge it, or use the synchronized position and size sliders. The pitch bar uses width and thickness controls; color and opacity remain on the Studio page.

Switch between **all elements** and **selected only** previews. Samples remain visible even when the corresponding module is disabled. The healing warning has separate low-health, low-saturation, and combined colors. Preview edits apply only after **Save**; **Cancel** discards them.

Legacy HUD appearance from `config/sylvyespvphud-hud.json` is imported into the first profile. Until that legacy file exists, older module appearance settings are used for the initial migration.

### Elytra Pitch Bar

- **Basic:** enabled and a shortcut to the HUD editor.
- **Advanced:** target pitch, pixels per degree, maximum vertical travel, and third-person visibility.
- **Save** applies and persists edits. **Cancel** or Escape discards them. **Reset behavior defaults** resets both pages; Save applies the reset.

Defaults: 100 GUI-pixel width, 1-pixel thickness, `999999` grey, 40% opacity, +40° target, 2 GUI pixels per degree, ±60 GUI pixels of travel.

Existing `config/sylvyespvphud.json` settings are imported when the first profile catalog is created. Missing fields use defaults and numeric values are bounded.

### Damage Counter

- **Fall distance:** appears above the configurable **Fall threshold (blocks)**, set to 1.5 by default, at 14 GUI pixels below the crosshair. Shows Minecraft's damage-relevant fall distance. Slow elytra descents are capped at 1 block by vanilla and remain hidden at the default threshold. Vanilla fall-ending conditions and server teleports or position corrections reset the counter.
- **Weapon damage:** independently enable mace (default on), spear (default on), and sword & axe (default off). Choose **Damage: Reported** (default) or **Damage: Calculated**. Both show damage points (2 points = 1 heart) after a server-confirmed hit on a living entity, for 3 seconds by default.
- Each feature has its own enable toggle and message template. Hit duration is configurable from 1–10 seconds. Appearance is edited in **HUD Studio**.
- Fall defaults to `{blocks} blocks`; hit defaults to `{damage} damage`. Hit messages also support `{blocks}` for the same Minecraft fall distance captured at attack time. Values use one decimal place. For example, `{damage} damage from {blocks} blocks` becomes `18.0 damage from 12.5 blocks`.
- A non-gliding mace smash is identified at attack time when fall distance is strictly above 1.5 blocks. After matching server evidence has settled, the local fall-distance accumulator is reset when no newer attack is pending. The hit message still uses the attack-time snapshot, so the reset does not change its `{blocks}` value. Spear, sword, axe, and elytra-gliding attacks do not trigger this reset.
- Variable insertion buttons, explanations, and live examples appear beside the fields. Blank messages and unsupported variables block saving. Each new hit replaces the previous hit message.
- **Save** applies changes to the active profile; **Cancel** or Escape discards them.

**Reported** prefers server health updates and uses the saved calculation when no positive health delta arrives within 500 ms of a confidently attributed confirmation. Absorption damage is not included; overlapping damage from other sources may affect observed health loss.

**Calculated** works without target health updates. It snapshots the weapon and relevant attack state, includes weapon attributes, cooldown, critical hits, and applicable damage enchantments, and predicts spear charges from client-visible movement and targeting data. Spear prediction is read-only and never invokes combat actions or sends packets. Charge damage uses the player's base attack damage plus the relative-velocity bonus; unlike a jab, it does not include the spear's material attack modifier or Strength and Weakness modifiers. Health damage requires an attacker-tagged server damage event. Shield outcomes require matching block evidence. Calculated mode estimates the amount of a confirmed outcome; it does not guess whether an attack landed or was blocked.

Strength, Weakness, custom attack attributes, and attribute swaps are included in attack snapshots. Reported mode prefers observed health loss, but uses the saved calculation when health synchronization, invulnerability behavior, or a totem activation prevents a reliable positive health delta.

**Bold critical damage** is enabled by default. It bolds damage only after a server-confirmed ordinary attack met every vanilla critical-hit condition at attack time. Falling alone is insufficient, and spear jabs and charges are never styled as critical hits.

Each attack retains its own weapon, cooldown, fall distance, critical state, and defense snapshot. A later weak swing cannot overwrite a pending smash. The queue reserves ordered slots for server observations, but reservation does not prove which swing caused an event. Different possible calculations remain unavailable; developer mode can still show the confirmed outcome. This uncertainty follows the remaining candidates, so consuming an old slot cannot make a weak follow-up falsely certain. Confirmed contributions survive reconciliation expiry until their ordinary HUD/reset timeout.

Outgoing attacks are pending attempts. Carrying a shield, raising it, facing the attacker, swinging, or receiving no health update never establishes a block. Confirmed server damage events attributable to the local melee attack establish landed hits; matching block sounds, statuses, shield wear, or physical breaks establish blocks. Supporting animation and facing information helps correlation but never creates damage by itself. Classification remains active with shield displays disabled.

Outcome certainty and amount certainty are independent. The normal HUD displays numerical damage only, including legitimate zero-cost blocks. Text-only **Hit landed**, **Hit blocked**, and **Partially blocked** notices appear exclusively in the developer overlay (`/shielddebug dev on`; disable with `/shielddebug dev off`). Developer mode is off by default. Known partial blocks can contribute to both numerical channels; adjacent blocked and landed contacts remain separate. Unknown amounts do not change numerical totals or display placeholder zeroes. Calculated values and Reported calculation fallbacks are marked `~`; measurements retain their existing damage/durability units.

Network correlation uses monotonic time. Attempts are retained for `clamp(2 × ping + 500 ms, 2000 ms, 6000 ms)`; related evidence settles for `clamp(ping / 2 + 100 ms, 150 ms, 500 ms)` (2000/200 ms without ping). Developer outcome feedback does not wait for amount attribution. Positional sounds use recorded target positions and require a unique target; entity-bound sounds identify their target directly. Missing or expired evidence leaves the normal HUD and its timers unchanged. Some servers suppress every differentiating block signal; these attacks remain unconfirmed rather than becoming invented shield hits.

**Use enemy gear** is available only in calculated mode. It estimates post-gear health damage using client-visible armor, toughness, Protection, and Breach. It intentionally excludes Resistance, absorption, server plugins, and equipment hidden from the client, so the result is a best-effort estimate. Shield amount estimates also depend on client-visible state and may differ from server decisions under latency or custom combat rules.

The Minecraft 26.2 formula, verified against the bundled `MaceItem` and `Player` implementations and `data/minecraft/enchantment/density.json`, is:

- Base: attack damage attribute (normally 6 for a mace) × `(0.2 + 0.8 × cooldown²)`.
- Smash bonus, only when fall distance `f > 1.5` and not elytra-gliding: `4 × min(f, 3) + 2 × min(max(f − 3, 0), 5) + max(f − 8, 0)`.
- Density adds `0.5 × level × f` to a smash. Without Density, including a Breach mace, this addition is zero.
- A valid critical hit at cooldown above 0.9 multiplies the combined base and smash damage by 1.5, matching this version's attack code. Cooldown does not scale the smash bonus.

Existing configurations retain reported mode. Non-living targets are not tracked.

### Vectors

Vectors has a module **Enabled** switch and two independent outputs:

- **Motion reticle:** **Show reticle** controls it. **When gliding** allows it while the player is actively gliding, and **When charging** allows it while the player is holding right-click to charge a spear attack. When both filters are enabled, either condition is sufficient; when both are disabled, the reticle is unrestricted. The reticle is hidden below **Stationary threshold** speed, measured in blocks/second. It points toward the player’s current velocity relative to the camera and is clamped inside the screen using the configured **Size** margin.
- **Velocity readout:** **Show velocity** controls it. **Display threshold** hides it at or below the configured speed and defaults to 0.0, so it disappears while stationary. It remains independent of the reticle’s activity filters and stationary threshold. **Message** must contain the only supported variable, `{magnitude}`; the value is formatted to one decimal place. The readout uses a configurable **Velocity colors** scale and is placed and scaled through **HUD Studio → Velocity**.

The Vectors module is disabled by default. Reticle settings are **Icon** (`Circle`, `Crosshair`, or `Star`), **Size** (3–31 GUI pixels), **Opacity** (5–100%), **Reticle color**, and the stationary threshold (0–20 blocks/second). The default is Circle, size 7, white, 90% opacity, and a 0.05 blocks/second threshold. Both activity filters are enabled by default, allowing the reticle while gliding or charging a spear. The default velocity message is `{magnitude} blocks/s`.

The displayed magnitude is the length of the effective client movement vector multiplied by 20, in blocks/second. While grounded, vertical movement is ignored; while airborne, vertical movement contributes to both the magnitude and direction. The default velocity color scale is a gradient over 0–40 blocks/second: `#55FF88` at the low end, `#FFFF55` at the midpoint, and `#FF5555` at the high end. The color editor supports Flat or Gradient mode, a flat color, domain minimum/maximum, and ordered gradient keys with editable colors and intermediate positions.

Vectors is hidden while no world/player is loaded, a menu is open, the HUD is hidden (F1), the player is dead, or the player is spectating. Legacy version 1 files migrate to version 2 during initial profile creation by retaining supported values, enabling both activity filters, and removing the old radius field.

### Attribute Swaps

Detects an attribute-changing hotbar swap during combat and optionally shows an **Attribute swap!** HUD message for three seconds and plays a configurable sound. By default, it registers only after a successful hit and only when swapping to a weapon; both filters can be disabled. Visual and sound feedback can be controlled separately. The default sound is `minecraft:entity.experience_orb.pickup`. Move, resize, and color the text through **HUD Studio → Attribute swap** or **Edit in HUD**. It appears in individual and global previews and does not use the actionbar.

### Survival instincts

- **Totem warning:** displays a configurable alert when the player has a Totem of Undying in the inventory but the offhand is empty.
- **Repot warning:** a compact effect-icon row (default) or text such as `Repot Speed, Strength`. Select and reorder effects, set a shared remaining-duration threshold and post-expiry/totem-clear grace period (both 0–600 seconds; 0 disables that phase), edit the `{effect}` message, and adjust icon spacing. Defaults: Speed, Strength, Fire Resistance, Weaving; 15-second threshold; 10-second grace. A matching drinkable, splash, or lingering potion must be in the hotbar, main inventory, or offhand. Custom potion effects and all strengths count; arrows, food, and nested container contents do not. Ambient effects (including beacon effects) and infinite effects are ignored. A confirmed local-player totem pop starts grace for effects it clears, even if their duration was still high. Retained or reapplied effects use their current duration. Other early removals do not start grace; natural expiry is inferred from an observed final countdown tick. **Pulsing** is enabled by default and speeds up from a 1.5-second period at the warning threshold to 0.35 seconds at zero; both intervals are configurable (0.1–5 seconds, fast must not exceed slow). The pulse stays between 35% and 100% of HUD opacity. **Change color when ended** defaults on with configurable red (`#FF3333`): ended effect names change color in text mode, and ended icons receive a border. Both features have independent toggles. Style and place the row in **HUD Studio → Repot warning**, with Low duration, Ended, and Mixed preview states.
- **Health and saturation warnings:** displays separate configurable messages for low health, low saturation, or both at once.
- **Audio cues:** an ordered playlist plays one entry per warning beat and loops. Add, remove, reorder, search, and preview registered sounds; each entry has volume and pitch controls. An empty playlist mutes warnings. Missing sound events are skipped and remain editable.
- Low health increases volume and shortens the gap between beats. Existing harp/bass settings migrate into two playlist entries with their original volume and pitch.
- Text, thresholds, and timing remain here; colors, size, and placement live in **HUD**. Playlist **Done** returns a draft; save Survival instincts to apply it.

These alerts are hidden while viewing menus, spectating, dead, paused, or hiding the HUD. Existing attribute-swap and survival files are imported into the initial profile.

### Shield durability tracking

In **Damage → Tracker**, **Show shield total** adds a separate HUD field with its own message, position, scale, color, and opacity. It tracks each player's shield total independently of health damage, sharing the existing tracker reset timeout and HUD visibility settings. It also works with **Show damage total** off.

In **Damage → Hit Damage**, **Include shield damage** displays a running shield sum using its own message and the existing hit appearance and display duration. Each shield hit refreshes the sum and timer. A health hit, including a partial block, ends only that opponent's hit shield streak. Other opponents keep their sums until their own timeout.

Both features default off and follow enabled mace, spear, and sword/axe settings. Confirmed numerical shield damage reaches both enabled outputs once its amount is available. Unknown amounts remain silent in the normal HUD; developer mode can show **Hit blocked**. Known zero-cost blocks remain visible as `~0.0 shield damage`.

**Reported** records the observed shield durability decrease once, including coalesced updates and actual Unbreaking rolls. A matching measurement replaces the corresponding calculation, never adds the original hit twice. **Calculated** retains a saved calculation when its numerical attribution is reliable; **Use enemy gear** applies average visible Unbreaking reduction. Different possible calculations leave the amount unavailable; the generic outcome is available in developer mode. Other attackers and competing projectiles exclude ambiguous anonymous observations from local totals.

Corrections retain original display deadlines and cannot revive expired streaks or replace newer hit displays. Equipping a used shield establishes a baseline: its pre-existing damage is never credited as a new hit. Explicit hand swaps preserve that baseline and shield generation. Shield replacement and physical breaks separate generations; cosmetic data changes and cached lower-durability packets do not prove replacement. Legacy disable status 30 is distinct from physical breakage. Death, disconnect, and profile changes reset ownership.

`/shielddebug` reports build, profile, enabled outputs, transmitted attacks, observed evidence, and rendering. `/shielddebug dev on` adds a separate neutral diagnostic overlay for **Unconfirmed**, **Hit landed**, **Hit blocked**, and **Partially blocked** outcomes; `/shielddebug dev off` hides it. Development feedback never changes normal HUD counters or timers and defaults off, including after disconnect. `/shielddebug dump` saves a bounded local combat trace under `logs/`; it contains no chat or server address. Normal use requires no command, server plugin, or compatibility toggle.

## Build and test

Requires JDK 25; Gradle is provided by the wrapper.

```sh
./gradlew build
./gradlew runClient
./gradlew runClientGameTest
./gradlew runClientGameTest -PwithoutModMenu
./gradlew runClientGameTest -PwithoutModMenu -PreachOutlineTests
./gradlew runClientGameTest -PwithoutModMenu -PplayerOutlineTests
./gradlew runClientGameTest -PwithoutModMenu -PcombatTests
./gradlew runClientGameTest -PwithoutModMenu -PshieldRegistrationTests
./gradlew runPaperShieldIntegration
```

Windows: use `gradlew.bat`. The installable mod and source JAR are in `build/libs/`. Unit test reports are in `build/reports/tests/test/`; in-game screenshots are in `build/run/clientGameTest/screenshots/`. Game tests use an isolated disposable instance under `build/run/`; they do not touch your normal Minecraft saves or configuration.

Pinned toolchain: Minecraft 26.2, Fabric Loader 0.19.3, Fabric API 0.158.0+26.2, Loom 1.17.20, Gradle 9.5.1, Mod Menu 20.0.1. Rendering uses Fabric's HUD API and Minecraft GUI drawing rather than backend-specific OpenGL calls.

## Code structure

`dev.sylvyespvphud` contains the client entrypoint, independent pitch math and immutable settings, configuration persistence, HUD renderer, native settings screen, and optional Mod Menu integration. The mod identifier and asset namespace are `sylvyespvphud`; the displayed name is **SylvyesPvPHud**. Future informational features can have separate renderers and settings sections.
