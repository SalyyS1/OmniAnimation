# OmniAnimation

Paper/Purpur 1.21+ Kotlin plugin that adds multi-hit weapon combo animations, built-in 3D particle weapon-slash arcs, directional swing audio, ActionBar combo indicators, and optional ModelEngine R4 player-arm rig integration. No MythicMobs or Crucible dependency is required.

## Highlights

- **Works out of the box (ModelEngine optional):** Ships with 5 configured weapon categories (`Greatsword`, `Katana`, `Scythe`, `Spear`, `Dual Daggers`) that render 3D world-space particle slash arcs, directional swing sounds, and ActionBar combo indicators (`Combo 1/3 -> 2/3 -> 3/3 Finisher`) even when ModelEngine or custom `.bbmodel` packs are not installed.
- **Optional ModelEngine R4.1+ hook:** Automatically hooks ModelEngine as a `softdepend` when installed and attaches player-skin arm rigs plus live held-item mirroring whenever a category blueprint is loaded.
- **Category-based movesets:** Map vanilla materials, PersistentDataContainer (`PDC`) category tags, or bespoke weapon overrides in `config.yml`.
- **In-game Chest GUIs:**
  - `/omnianim gui`: Player Weapon Category & Combo Style Browser with 1-click live 3D combo preview and 1-click demo weapon giver for admins.
  - `/omnianim admin`: Toggle weapon categories, toggle 3D particle fallback, switch `always-on` / `combat-only` modes, toggle cone damage, and reload configs live.
- **Frame-synced cone combat & API:** Fires cancellable `FlexAttackEvent` per hit target so external RPG/stat plugins can rescale or handle damage (`damage.enabled: false`).
- **Async update checker:** Checks Modrinth (with optional SpigotMC fallback) off the main thread and reports status in `/omnianim version`.

## Requirements

- **Server:** Paper or Purpur 1.21.0 - 1.21.11+ (compiled against Paper API `1.21.4-R0.1-SNAPSHOT`)
- **Java:** JDK 21+
- **Optional:** ModelEngine R4.1+ (for `.bbmodel` player-arm rigs)

## Commands & Permissions

| Command | Description | Permission |
|---|---|---|
| `/omnianim` or `/omnianim gui` | Open Weapon Category & Combo Style Browser | `omnianimation.use` (default: true) |
| `/omnianim toggle` | Toggle personal weapon animations on/off | `omnianimation.use` (default: true) |
| `/omnianim version` | Display version, backend status, and update status | `omnianimation.use` (default: true) |
| `/omnianim admin` | Open Admin Control Panel GUI | `omnianimation.admin` (default: op) |
| `/omnianim reload` | Reload `config.yml` and refresh online players | `omnianimation.admin` (default: op) |
| `/omnianim test [category|model]` | Preview a category or toggle a ModelEngine test rig | `omnianimation.admin` (default: op) |

## Default Weapon Categories

| Category | Style | Default Materials | PDC Tag Value |
|---|---|---|---|
| `greatsword` | `SLASH_ARC` | `NETHERITE_SWORD`, `DIAMOND_SWORD` | `greatsword` |
| `katana` | `CRESCENT_CUT` | `IRON_SWORD`, `GOLDEN_SWORD` | `katana` |
| `scythe` | `REAPING_SWEEP` | `NETHERITE_HOE`, `DIAMOND_HOE`, `IRON_HOE` | `scythe` |
| `spear` | `PIERCING_THRUST` | `TRIDENT` | `spear` |
| `dual_daggers` | `TWIN_CROSS` | `STONE_SWORD`, `WOODEN_SWORD` | `dual_daggers` |

Right-click any category in `/omnianim gui` as an admin to receive a tagged demo weapon immediately.

## Architecture

- `HeldItemListener`: Tracks all main-hand item transitions and converges players to active or vanilla state.
- `CombatInputListener`: Routes LMB/RMB inputs and cancels vanilla melee swings when a combo is active.
- `FlexComboController`: Drives ordered/random combo chains, cooldowns, cone hit windows, `FlexAttackEvent`, and VFX rendering.
- `SlashGeometry` & `SlashVfxRenderer`: Pure-math 3D arc generator, particle spawner, directional sound player, and ActionBar formatter.
- `ModelBackend` & `ModelEngineBackend`: Clean runtime boundary isolating all `com.ticxo.modelengine.*` classes so the plugin loads with zero errors when ModelEngine is absent.
- `BodyCoverage`: Pure-logic check preventing arm-only ModelEngine rigs from hiding the vanilla player body.

See [`docs/omnianimation-setup-and-config-guide.md`](docs/omnianimation-setup-and-config-guide.md) for ModelEngine blueprint setup, resource pack notes, and full configuration reference.

## Build from Source

```bash
./gradlew clean test assemble --no-daemon -Dorg.gradle.jvmargs="-Xmx896m -XX:MaxMetaspaceSize=320m"
```

The shaded JAR (with Kotlin stdlib relocated to `com.omni.animation.libs.kotlin`) is produced in `build/libs/OmniAnimation-1.0.0.jar`.

## License

MIT License. See [`LICENSE`](LICENSE).
