# Release Notes

## Unreleased

## 0.3.0-beta

### Fixed
- **Contract rewards and generation:** Contracts now retry up to 5 times if their delivery value falls more than 10% below the tier's minimum reward. If all 5 attempts still come up short, the best attempt is kept and pays proportionally to what you actually deliver instead of granting the full tier minimum reward for small deliveries.
- **Creative-mode contract redemption:** Completed contracts can no longer be redeemed repeatedly in Creative mode when held in the offhand or when rewards merge into an existing inventory stack.
- **Breaking a printing Contract Terminal:** Breaking a terminal mid-print now restores the pending offer back to your daily offer board (when broken on the same Minecraft day and the slot is still empty), in addition to refunding the paper.
- **Terminal & Shipping Crate inventory UX:** Shift-clicking paper or contracts while the machine slot is full now falls back to moving items between your main inventory and hotbar. Locked-tier and empty-slot tooltips on the Contract Terminal no longer appear while you are carrying an item on the cursor.
- **Contract value safety:** Added protection against overflowing delivery line values when reading saved contract data.
- **Config validation:** Tightened validation in `sweetbusiness-valuation.toml` and `sweetbusiness-create.toml` so malformed IDs, zero/negative/non-finite prices, extra tokens, and tiers outside 1–5 are rejected instead of breaking the economy build. Added valid default entries when adding new list rows in the config screen.
- **Modded worldgen & recipe resilience:**
  - Unsupported modded surface rules/conditions no longer stop the rest of a dimension's surface rules from being read.
  - Recipes with empty optional tags are no longer mistakenly rejected as transitional-item failures when Create is installed.
  - Broken modded block loot tables, broken crafting recipes during crop scanning, and empty-ingredient cooking recipes with Create no longer abort the entire economy build.
  - Negative placement counts on modded ore features are now clamped at zero instead of producing negative yields.
  - Structure discovery now ignores non-jigsaw block entities that happen to store a `"pool"` NBT tag, matches biomes consistently by ID, guards against unexpected JSON value types in block state providers, and handles additional vanilla structure processors, position predicates, and feature pool elements.
- **Create item application recipes:** Non-consumed held items (`shouldKeepHeldItem()`) are now treated as reusable rather than consumed in direct and deployer routes.
- **Economy valuation accuracy:**
  - Block and mob anchor selection is now deterministic, lets cheaper or lower-tier block anchors win in baseline pricing, and keeps the cheapest diagnostic cost for config overrides instead of overwriting it.
  - Recipes with an invalid shallow ingredient alternative (where a container remainder costs more than the ingredient itself) no longer block deeper valid alternatives in baseline pricing.
  - Fixed cases where `bulkFarmable` flags could be forced on or lost across tiers.
  - Guarded block drop math against invalid (`NaN`/`Infinity`) yields, fixed tie-breaking order consistency, and used the frozen layer value when recording baseline crop/tree harvest steps.
- **Diagnostics & commands:**
  - `/sb value <item>` now still shows tier 1–5 manufacturing costs even when an item has no baseline value.
  - Invalid `sweetbusiness-contracts.toml` settings now report the configuration error in `/sb contract` instead of claiming no eligible items exist.
  - Economy build failure logs now include the full stack trace.
  - Heat labels in command traces and route listings now use consistent lowercase formatting.
  - Removed an unused translation entry from `en_us.json`.

### Improved
- **Multiplayer team progression & shared offers:** Players in the same team now share discovered items and daily Contract Terminal offers. Works out of the box with vanilla Scoreboard Teams, and automatically uses FTB Teams parties when FTB Teams is installed. Joining a team merges your discovered items into the team, and leaving copies the team's discoveries back to your personal ledger so you don't lose progress. Creating a new party carries your current personal offers to the party (and clears your personal board); joining an existing party discards your personal offers in favor of the party's board; leaving or disbanding a party clears your offers until the next Minecraft day. `/sb ledger` now shows whether you are viewing your personal ledger or a team ledger.
- **Shipping Crate redstone & feedback:** Shipping Crates now emit a comparator signal based on delivered contract value (`0` when empty, `1–14` while in progress, and `15` when complete). Automated deliveries also play subtle insert sounds and puffs (rate-limited so fast belts stay pleasant), with a celebratory chime and particles when a contract completes.
- **Create Display Link support:** When Create is installed, Display Links attached to a Shipping Crate can show either **Contract Progress** (percentage or progress bar mode) or **Contract Manifest** (each requested item with delivered/required counts).
- **Manual vs. industrial item limits in contracts:** Contracts now apply separate per-tier quantity limits for manual items (`maximumManualItemsPerLine` in `sweetbusiness-contracts.toml`, defaulting to `64 / 128 / 256 / 512 / 512` across tiers 1–5) alongside the larger limits for industrial (bulk-farmable) items. An item counts as industrial for a contract if either its baseline route or a manufacturing route at or below that contract's tier can be automated.
- **Smarter contract item selection:** When filling a contract line, generation now prefers eligible items whose capped stack can actually meet the line's value target (falling back to the highest-capacity options if none can), while still strictly excluding items from higher tiers than the contract.
- **Custom textures:** Added custom textures for the Shipping Crate, all five Contract Terminal tiers, and the Contract item.
- **Contract Terminal GUI redesign:** Replaced the plain terminal screen with a custom retro CRT layout matching the terminal blocks, a centered nameplate plaque, subtle locked-tier padlocks, ghost slot icons, a compact 16×16 contract-icon Print button, and a live real-time offer refresh countdown timer.
- **Shipping Crate GUI redesign:** Replaced the plain Shipping Crate screen with a matching mahogany-framed layout, centered nameplate plaque, recessed shipping bay with a ghost contract slot icon, and clearer automation instructions.
- **Concise contract tooltips & Shipping Manifest:** Contract tooltips now show a compact summary capped at around 60 characters instead of listing every delivery line and quantity. Plain right-clicking a held contract opens a custom manila clipboard Shipping Manifest with scrollable item rows, icons, progress bars, and Deliver/Redeem buttons. Right-clicking any offer inside the Contract Terminal opens the same manifest as a read-only preview.
- **Non-blocking baremetal export:** `/sb export unresolved-baremetal` now runs in the background off the server thread and posts the export result when finished.
- **Config reload reminder:** Editing and reloading economy-affecting config files now logs an info reminder to run `/reload` so the economy rebuilds with the new settings.
- **Consistent command messaging:** `/sb` commands now share the same economy-building / economy-unavailable messages.
- **Internal cleanup & team readiness:**
  - Centralized ledger owner lookup into a single resolver to prepare for future multiplayer team ledgers.
  - Separated recipe-type discovery from tier rule evaluation so discovery stays free of config reading.
  - Split the valuation calculator and economy builder into smaller, focused helpers with unified config validation and shared menu/screen/export helpers.
