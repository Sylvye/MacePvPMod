# Two-client Paper shield registration check

Run `./gradlew runPaperShieldIntegration` with Java 25, Python 3, curl, and graphics available. It downloads official **Paper 26.2 build 135**, verifies its published metadata and SHA-256 `ef3dbc68b013deafdbbee3bebf1ba351671ebcda94a8f136809b7532d5ba2fe1`, and compiles the test-only fixture against that server/API.

The task launches an isolated Paper server and **two connected Minecraft clients**. The attacker uses the actual outgoing attack/STAB path. The defender holds/releases its shield using ordinary client item-use packets and moves using normal inputs. The server fixture sets up equipment and records damage-event ground truth, wear, and health in files; production HUD code never reads those files. No fake ServerPlayer opponent or private outcome packets are used.

Servers bind only to `127.0.0.1` on ephemeral ports under `build/run/paper-registration`. The test never touches installed Minecraft profiles, normal saves, public servers, or port 25565. Disposable player data is cleared between test invocations. Child processes are stopped in cleanup. The task passes Paper's EULA startup flag to these private test processes.

The matrix covers Paper defaults, item obfuscation, shield damage-tick suppression, and both options together. Cases include first-join baseline/server-bound settings; idle carried shields with real landed damage; cancelled, invulnerable, and out-of-range attacks; sustained blocks in both modes; all shield sounds/wear/use flags/item components removed; movement; rear hits; partial/zero-cost blocks; physical break/replacement; and real falling mace smashes. Observable Reported batches must equal server wear under 100/300/800 ms delays, duplicate delivery, batching, and reordering.

Unknown outcomes now **must leave the normal HUD and numerical totals unchanged**. A raised/carried shield alone never passes a positive assertion. Missing all differentiating signals remains quiet even if fixture ground truth says a block happened. `/shielddebug dev on` makes this uncertainty visible in a separate diagnostic overlay without changing combat totals.

For a focused development run, `SHIELD_PAPER_FIRST_ONLY=1 ./gradlew runPaperShieldIntegration` selects the default server. Adding `SHIELD_PAPER_SPEARS_ONLY=1` runs real spear jab/charge checks on that server instead of the main matrix. The charge uses an ordinary spear, a vanilla Speed effect, and normal forward/sprint/use inputs; the HUD receives no private fixture ground truth.

Evidence is saved under `build/verification/registration`: machine-readable `paper-evidence.json`, separate `paper-spear-evidence.json`, and rendered HUD screenshots. Console logs and per-server truth remain in `build/run/paper-registration`. Screenshots are copied outside the disposable client directory so subsequent combat checks do not delete them. These are automated loopback tests, not public-server playtesting.
