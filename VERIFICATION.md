# Verification — September 3, 2026

- `./gradlew build`: passed; 9 unit tests, zero failures or errors.
- `./gradlew runClient`: Minecraft 26.2 reached the title screen with SylvyesPvPHud and Mod Menu 20.0.1 loaded.
- `./gradlew runClientGameTest`: both client game tests passed with Mod Menu installed.
- `./gradlew runClientGameTest -PwithoutModMenu`: both client game tests passed without Mod Menu loaded.
- Rendered and visually inspected basic settings, advanced settings, and the 40° gliding bar. The guide aligns with the crosshair and stays beneath it.
- Client tests cover draft isolation, Cancel, Save, Reset, invalid color validation, advanced switches, gliding versus grounded/non-gliding states, F1, first/third person visibility, menu hiding, death, disconnection, and rendering at requested GUI scales 1/2/3 (Minecraft clamps unsupported scales).
- Unit tests cover signed deviation, target alignment, travel limits, custom target/sensitivity, missing configuration, persistence, invalid file backup/recovery, missing fields, invalid types/schema versions, bounds, and failed saves preserving active configuration.

Environment: macOS ARM64, Java 25.0.4.1, Minecraft 26.2, Fabric Loader 0.19.3, Fabric API 0.158.0+26.2. Rendering backend: OpenGL 4.1 Metal.

Limits: Vulkan was not tested. Actual window resizing, spectator mode, the unbound shortcut after user assignment, and clicking the configuration button through Mod Menu itself were not manually exercised. Settings and optional Mod Menu integration compile against the real 26.2 APIs; configuration screens were exercised directly by the client tests. Live multiplayer combat has not been verified; damage reporting uses observed health changes, not damage predictions.

## Settings profiles — September 21, 2026

- Added a versioned, atomic profile catalog spanning all eight configuration records, with one-time import of the legacy loose files.
- Unit coverage verifies catalog creation/reload, invalid-catalog backup, exact address normalization, unique server ownership, matched/unmatched selection, connection-scoped overrides, automatic restoration, clipboard round trips, address exclusion, damaged imports, and collision-safe imported names.
- `/hudprofile`, `/hudprofile <name>`, and `/hudprofile auto` are client commands; profile activation and server matching send no packets.
- New clipboard payloads use a typed binary delta from defaults, optional raw DEFLATE, CRC32 integrity, and a 1 MiB decoded limit. Dense Unicode `SPH2:` is the shortest default; URL-safe Base64 `SPH2A:` is the compatibility fallback, and legacy gzip/Base64 `SPH1:` remains importable.
- Oversized Unicode exports are split into numbered sub-1,900-character Discord chunks. Import validates a complete, non-duplicated, single-format chunk set before decoding.
- Limitation: automated tests model connection transitions directly; live server, Realms, and operating-system clipboard interaction have not been manually exercised.


## Damage Counter update

- `./gradlew build runClientGameTest`: passed with 11 unit tests and both client game tests.
- Verified independent damage settings persistence, default migration, bounds, module navigation, separate fall/hit toggles, reset, and position preview.
- Client combat checks use a controlled entity and injected damage packets through Minecraft's real packet handler: no result before confirmation, an 8-point health decrease displays 8 damage, expiry after 60 ticks, unavailable health data, and ignoring non-mace attacks. The mixin loaded and executed successfully.
- Verified the strict fall threshold (hidden at 1.5, visible at 1.51, hidden after reset).
- Visually inspected the damage settings and both default HUD positions in the position preview.
- Limitation: these are controlled client checks, not an end-to-end multiplayer combat test. Reported damage is health lost; absorption and overkill are excluded, and overlapping damage can affect the observed delta.

## Reported / calculated damage update

- `./gradlew build runClientGameTest`: passed; 15 unit tests and both client game tests.
- Formula verified directly against Minecraft 26.2's `MaceItem.getAttackDamageBonus`, `MaceItem.canSmashAttack`, `Player.attack`, `Player.baseDamageScaleFactor`, `Player.canCriticalAttack`, and the bundled Density enchantment JSON.
- Math tests cover 1.5/3/8-block boundaries, fractional falls, Density I–V, long falls, cooldown, gliding, and critical scaling.
- Client checks verify reading Density V from a mace adds 20 raw points at 8 blocks; Breach IV leaves raw damage unchanged; calculated mode waits for hit confirmation but needs no health decrease; resetting fall distance and switching weapons after attacking does not change the saved calculation.
- Settings checks verify the new mode does not apply before Save, persists after Save, and resets to Reported. Old configuration files default to Reported.
- Visually inspected the calculated-mode settings page. Live multiplayer and custom server damage rules remain untested.

## Settings and HUD upgrade — September 4, 2026

- `./gradlew test build runClientGameTest`: passed with Mod Menu installed; 41 unit tests, zero failures/errors, and all three client game tests passed.
- An earlier full client run also passed with `-PwithoutModMenu`.
- Added regression coverage for template validation/persistence, legacy audio and HUD migration, empty/unavailable/duplicate sound entries, playlist iteration/reset, invalid styles, and damaged HUD file backup.
- Client checks cover HUD draft isolation, numeric validation, dragging, resizing, nudging, persistence, color validation, and attack-time `{blocks}` in calculated hit messages without a mode suffix.
- Captured and visually reviewed the picker, HUD controls/global preview, module directory, sound playlist, and damage template screen at requested GUI scales 1/2/3. Minecraft clamps scales unsupported by the test window.
- Existing combat confirmation, visibility, survival-item, and cadence tests continue to pass. The client runner uses disposable configurations under `build/run/clientGameTest`.
- Limits: no live multiplayer session or physical window-resize interaction was tested. Arbitrary sound content and audio-device behavior were not exhaustively auditioned.

## Attribute Swap HUD follow-up

- Attribute swap notifications now render as the sixth editable HUD element instead of using the actionbar; added the module shortcut and preserved the visual toggle.
- `./gradlew test build runClientGameTest` passed (42 unit tests and all three client tests).
- Verified old HUD-file migration preserves other styles, the new style persists, notifications expire after three seconds, and F1/menus hide them. Visually reviewed the global preview with Attribute swap selected.

## Vanilla fall counter fix — September 10, 2026

- Confirmed Minecraft 26.2 calls `Entity.checkFallDistanceAccumulation` from `LivingEntity.updateFallFlying`, capping its damage accumulator at 1 when vertical velocity exceeds -0.5 blocks/tick.
- Fall HUD now displays the local player's vanilla damage-relevant fall distance. Server teleports and position corrections explicitly reset the client accumulator.
- `./gradlew build runClientGameTest`: passed. New unit tests cover shallow descent, speed changes, level flight, ascent, and resets.
- Client regression checks that shallow elytra descent stays capped at 1 and hidden, normal falling accumulates, vanilla resets clear it, and a player-position packet clears pre-teleport distance.
- Mace calculations, the live HUD, and hit-template fall-distance snapshots all use Minecraft's damage accumulator. Live multiplayer flight has not been manually tested.

## Vectors HUD and confirmed mace-smash reset — September 13, 2026

- `./gradlew test build runClientGameTest`: passed with 78 unit tests and all three client game tests. The unit suite includes Vectors math, template validation, defaults and bounds, persistence, v1 migration, invalid-file backup, and equipment-filter rules; the client smoke test covers normal rendering, elytra/spear filter acceptance, F1/menu hiding, and the confirmed smash reset.
- Vectors defaults and behavior were checked against the implementation: grounded vertical velocity is ignored, airborne velocity contributes to magnitude and direction, magnitude is reported in blocks/second to one decimal place, the reticle uses camera-relative projection and screen-edge clamping, and the velocity readout remains independent of reticle filters and the stationary threshold.
- Verified all Vectors controls: module/output toggles, elytra and main/offhand spear filters with OR behavior, Circle/Crosshair/Star icons, size 3–31, opacity 5–100%, stationary threshold 0–20 blocks/second, `{magnitude}` validation, velocity placement in HUD Studio, and flat/gradient velocity color scales over the 0–40 default domain.
- Verified that a matching server damage event resets the local fall-distance accumulator only for a non-gliding mace smash above 1.5 blocks, while the hit message retains the attack-time fall-distance snapshot. Unconfirmed attacks and non-smash weapon paths do not reset it.
- Limits: the checks use controlled client entities and injected client packet handling; live multiplayer combat, server-specific damage rules, and live multiplayer flight remain untested.

## Repot Warning — October 24, 2026

- Added the Survival submodule with ordered effect selection, a shared 0–600 second threshold, natural-expiry grace, icon/text mode, icon spacing, message validation, and a ninth HUD Studio element. Defaults: enabled; Speed, Strength, Fire Resistance, Weaving; 15 seconds remaining and 10 seconds after expiry.
- Ambient effects are excluded from both warnings and expiry history. Switching to ambient clears existing grace. Infinite effects and instant effects do not warn; early removal does not start grace. Natural expiry is inferred from observing the final countdown tick.
- Matching reads actual potion contents across drinkable, splash, and lingering forms, including custom effects and all strengths. Main inventory, hotbar, and offhand count; arrows, food, and nested containers do not.
- Existing Survival/HUD files and profiles receive defaults. Custom settings survive module toggles and clipboard round trips; existing clipboard field IDs and HUD indices are preserved.
- `./gradlew.bat test build runClientGameTest`: passed with 140 unit tests, zero failures/errors, and all four client game tests. Added coverage for threshold boundaries, grace lifetime, ambient transitions, early removal, reapplication, infinite effects, inventory gating, resets, persistence, migration, profile toggles, malformed settings, and shared formats.
- Client checks exercised real potion contents, ambient/non-ambient transitions, simultaneous warnings, profile activation resets, effect search, selector Done/Cancel, display toggles, template validation, shared drafts, Apply, and module toggles. Captured and visually inspected settings (including scrolling), the selector, and both HUD preview modes at requested GUI scales 1/2/3; Minecraft clamps unsupported scales to the test window.
- Limits: controlled client game tests and previews; live multiplayer and server-specific effect timing were not tested.

## Repot visibility and totem clears — October 30, 2026

- Added independently configurable pulsing and ended-effect colors. Defaults: pulsing on, 1.5-second period at the warning threshold, 0.35-second period at zero, and red (#FF3333) for ended effects. Pulse opacity remains at 35–100% of the configured HUD opacity. Ended text names are colored individually; native effect icons receive a one-pixel border.
- Confirmed local-player totem events correlate with effect-removal packets within two client ticks, in either order. Capture occurs before vanilla removes the effect and only on the client thread. Cleared effects reuse the existing grace duration and carried-potion requirement; retained/reapplied, ambient, infinite, and unrelated-player effects are excluded. Ordinary early removal without a confirmed pop remains quiet.
- Added defaultable attention settings so older configurations/profiles retain existing repot and HUD values. Clipboard field IDs were appended without changing existing IDs. Added Low duration, Ended, and Mixed HUD preview states.
- `./gradlew.bat test build runClientGameTest`: passed with 162 unit tests (zero failures/errors) and all six registered client game tests. New unit coverage includes pulse bounds/speed, interval validation, defaults/migration, custom profile sharing, both packet orders, correlation-window boundaries, ordinary removals, retained/reapplied effects, ambient/infinite exclusions, grace duration, inventory gating, zero grace, and resets.
- Client checks exercise the real remove/update-effect and entity-event packet handlers, local/other-player pops, ambient removals, reapplication, zero grace, mixed text colors, settings toggles, validation, Apply/draft isolation, preview-state controls, and GUI scales 1/2/3. Fixed the client test cleanup to remove effects individually: vanilla's removeAllEffects is server-only.
- Visually reviewed the attention settings, mixed icon/text previews with a custom ended color, and a controlled preview of default red borders/names at both maximum and minimum pulse opacity. Minecraft clamps unsupported requested GUI scales to the test window.
- Limits: controlled client game tests and previews; live multiplayer/server-specific effect timing was not tested. Totem correlation intentionally uses a bounded two-client-tick window.

## Lag-tolerant combat correlation — November 2, 2026

- With JDK 25, the focused unit run passed: **41 tests**, zero failures/errors, covering attack correlation, mace/spear math, defenses, shield totals, and cumulative damage totals.
- `./gradlew runClientGameTest jar -PcombatTests -PwithoutModMenu` passed all **three combat client checks** and produced `build/libs/sylvyespvphud-1.0.0.jar`. The new `combatTests` property selects HUD/combat client checks without running unrelated client suites.
- Deterministic checks exercise 100/300/800 ms delays, a pending smash followed by weak swings, ordered/ambiguous confirmations, expiry and capacity limits, quick shield raises, activation delay, stale active flags, partial blocks with snapshotted armor, sounds/equipment in either order, duplicate/coalesced wear, and actual movement packet history while rendering trails the server.
- Checks also cover measured Unbreaking wear, Reported fallback and late corrections without timer refresh, shield repair/replacement, break/removal order, another attacker, death, disconnect, disabled shield displays, off-ray spear snapshots, and delayed confirmations during a new fall.
- The integrated server checks use real vanilla block, equipment, silent durability, spear jab/charge, and break packets. Test targets resist knockback so the confirmation wait does not move them outside the controlled attack range.
- Public multiplayer servers and custom combat plugins have not been playtested. Server events have no client swing identifier or exact damage amount; ambiguous attribution is withheld, and Calculated values remain estimates.

## Sustained-fight shield/damage hotfix — November 2, 2026

- Reproduced the 1.2.14 regression in the released resolver: different pending estimates suppressed confirmed blocks, later observations postponed entire groups, and expiry propagated cancellation into newer confirmations. A continuous stream of identical confirmations emitted no results until attacks stopped. The previous isolated-contact tests did not cover this behavior.
- Confirmations now consume saved eligible attacks in order on their own deadlines. Expiry and cancellation are local. Bounded history evicts old unconfirmed swings while protecting candidates reserved for received confirmations, without quarantining the whole target. Shield measurements accept differing attack snapshots; stale observations cannot absorb newer wear, and completed break reports cannot consume a replacement shield's first sound.
- With JDK 25, `./gradlew test --tests '*AttackHistoryTest' --tests '*MaceDamageMathTest' --tests '*SpearDamageMathTest' --tests '*DamageDefenseTest' --tests '*ShieldDamageTotalsTest' --tests '*CumulativeDamageTrackerTest' --tests '*Repot*Test' runClientGameTest jar -PwithoutModMenu` passed **73 focused unit tests** (zero failures/errors) and **all seven client checks**, including the existing repot checks.
- New continuous client streams cover both calculation modes, sound-only/wear-only/combined evidence, varying cooldown damage, and simulated 100/300/800 ms delivery. They assert that results appear during combat within the observation's settling deadline plus one client tick (or the existing Reported sound-only fallback wait), correct totals, and zero health damage from full blocks. Additional regressions cover sparse confirmations, history capacity, coalesced mixed estimates, expired observations, and silent breaks followed by a replacement shield.
- The new dedicated-server check performs **48 ordinary client attacks** across Calculated and Reported passes over a real loopback TCP connection, using vanilla shields and server-controlled attack speed with varying attack intervals. It does not invoke `DamageHud.attacked`, `hurtServer`, or fabricate damage/equipment packets for those attacks. Shield results remain visible while fighting; Reported totals match the server's item damage, and the defender loses no health. Tracking is not reset between attacks.
- Dedicated tests use a private loopback port and vanilla's development startup flag, restored afterward. The deterministic test clock advances with test ticks. Simulated latency checks and local dedicated-server validation are distinct from public-server playtesting, which has not been performed.
- Five byte-identical untracked ` 2.java` duplicates were preserved with a SHA-256 manifest under `build/backups/shield-hotfix-source-copies-*`, outside compiled source folders. The distributable is `build/libs/sylvyespvphud-1.0.0-shield-hotfix.jar`, accompanied by its `.jar.sha256` file.


## Immediate shield prediction rework — November 4, 2026

This supersedes the confirmation-gated shield behavior described in the two earlier combat entries. Implemented on `main` at `c41f6e7`, retaining repot warnings and liquid outlines.

- Shield display liveness now comes from local contact prediction at the outgoing melee/STAB packet path, before combat state resets. Spear charges retain unique contact/cooldown tracking. Vanilla shield identity survives missing durability/blocking data; recent poses and a 15° facing tolerance accommodate interpolation and fast raises. Rear contacts remain excluded.
- A per-attack ledger owns prediction, classification, numeric quality, and HUD correction receipts. Reported batch measurements replace estimates once; Calculated snapshots stay estimated. Missing observations freeze estimates instead of cancelling them. Zero-cost blocks remain visible. Corrections retain the original timers and cannot revive old streaks or select an older hit over a newer display.
- Added `/shielddebug` with build/profile/outputs, transmitted attack, prediction, observed signals, and render diagnostics. Shield settings/templates stay compatible; no compatibility toggle is required.
- The pinned official Paper **26.2 build 135** binary matches its published SHA-256: `ef3dbc68b013deafdbbee3bebf1ba351671ebcda94a8f136809b7532d5ba2fe1`. The isolated task is `./gradlew runPaperShieldIntegration`; its test-only fixture and fault injector are excluded from the shipped JAR. See [fixture details](integration/paper/README.md).
- Paper verification exercises defaults, item obfuscation, shield damage-tick suppression, and both together; both modes; repeated real outgoing attacks; no optional sounds/wear/use flags/components; 100/300/800 ms delays with batching/duplicates/reordering; movement; rear/health corrections; visible partial/zero-cost blocks; breaks/replacements; falling mace smashes; and enabled baseline/server-bound profiles on the first attack after joining. Ground truth stays in fixture files and never enters production tracking.
- Rendered HUD screenshots and machine-readable case evidence are retained under `build/verification/shield`. Numeric tracker assertions are accompanied by actual rendered-frame captures and visual inspection.
- These are automated local Paper and Fabric client checks. Public-server playtesting has not been performed. Hidden server damage remains unknowable to a client-only HUD; frontal carried-shield predictions may remain unverified and are explicitly marked `~`.

- Final verification: **110 focused unit tests**, **six combat/repot client checks**, and the isolated Paper task passed (**38 case records, 32 screenshots**). Fresh release: `build/libs/sylvyespvphud-1.2.15-shield-rework.1.jar`; SHA-256 `c2e04fe9ee03b0249d673eb47becd22abcfc321a8ea3b90c9c71400b2505ebf1`. Artifact contents were checked for the correct version, retained repot/liquid-outline classes, and absence of test fixtures.


## Evidence-based shield registration — December 6, 2026

- Reproduced the carried-shield false positive using the existing prediction test and inspected its rendered `~7.0 shield damage` despite no block evidence. Previous tests required that behavior; their acceptance criteria have been replaced.
- Outgoing attacks now remain pending. A shared outcome queue uses attributable damage events and correlated block observations, separately tracking whether an outcome is known and whether its amount is known. Different pending calculations retain generic Blocked/Hit landed feedback instead of inventing numbers or silencing a confirmed outcome. Amount uncertainty follows remaining candidates. Shield possession, active flags, facing, misses, generic sounds, and silence create no outcomes.
- Added bounded diagnostics and `/shielddebug dev on|off` / `dump`; normal unconfirmed attempts leave displays/totals/timers unchanged. Estimated health/shield values use `~`. Preserved repot, profiles, liquid outlines, formulas, templates, and client-only operation.
- **116 focused unit tests**, **six combat/repot client checks**, and a final **three-check shield registration run** passed. Coverage includes carried/raised shields without evidence, rejected/expired attacks, other attackers and swings, Thorns, source-type mismatch, partial/zero-cost blocks, movement, sounds/wear in both orders, duplicates/coalesced wear, timers, death/disconnect, and sustained confirmation streams.
- The isolated official **Paper 26.2 build 135** task passed all four configurations with **two actual connected Minecraft clients**, using standard shield-use and attack packets. Recorded **74 matrix cases/screenshots**, plus **two additional spear jab/charge cases**. Reported visible wear matched ground truth under 100/300/800 ms delays/batches/duplicates/reordering. First real health hits against carried shields produced 6.0 health damage and 0 shield damage in all four configurations.
- Artifact: `build/libs/sylvyespvphud-1.2.16-shield-registration.1.jar`. SHA-256: `4ecc2a4687443e8d900001a7de6865e366e53cf3d716def593f10579db484703`. Correct version, bytecode contents, retained repot/liquid classes, and absence of test fixtures were checked. Evidence: `build/verification/registration/REPORT.md`.
- Limits: automated loopback multiplayer, not public-server playtesting. Fully suppressed outcome evidence intentionally stays quiet outside developer mode; no exact hidden-server guarantee is claimed.

- Final equipment regressions also passed: equipping a used shield establishes its baseline without confirming an impact; explicit main/offhand swaps preserve the same shield generation and measured total; replaying unchanged equipment is not a swap. Rebuilt JAR bytecode was compared to the final compiled classes and the checksum was refreshed.

## Item Highlight — December 7, 2026

- Added profile-owned item colors and independent Dropped/Inventory flags, searchable inline controls, shared item selection, and a color palette drawn from the whitelist. Defaults follow the configured loot priorities, with inventory-only netherite, wind charges, pearls, and apples.
- Ground scaling changes model geometry only and keeps the model's bottom at its vanilla bob height. Item outlines share the existing depth-tested player outline pass, retain native-glow priority, and work while Player Outlines is disabled. Inventory fills render behind occupied slot icons, with 0–100% opacity and no HUD-hotbar changes.
- Replaced the color picker's custom drag handling with a proper saturation/brightness widget. Verified real mouse press/move/release, out-of-bounds clamping, hue dragging, hex synchronization, and cancellation. Item-list wheel events reach its own scroll area; color edits retain the search and scroll position.
- JDK 25: `./gradlew test --tests '*ItemHighlightConfigTest' --tests '*ProfileClipboardTest' --tests '*ProfileManagerTest' --tests '*SettingsWorkspaceTest' --tests '*PlayerOutlinesTest' runClientGameTest jar -PitemHighlightTests -PwithoutModMenu` passed **35 focused unit tests** and **three client checks** (Item Highlight, Survival item selection, and Player Outlines).
- Client checks cover draft isolation, Apply/discard, adding/removing items, both item flags, palette reuse, mouse-wheel scrolling, potion identities, scaling, simultaneous player/item outlines, wall occlusion, resource reload, player/chest/creative inventory screens, and opaque/transparent slot fills. Visually inspected item/settings layouts at requested GUI scales 1/2/3 (Minecraft clamps unsupported scales), the picker, mixed ground items, and inventory fills.
- Screenshots: `build/run/clientGameTest/screenshots/*item-highlight*.png`. Built `build/libs/sylvyespvphud-1.2.16-shield-registration.2.jar`; checked that it contains the new module and excludes client test fixtures. Public-server playtesting was not performed.
