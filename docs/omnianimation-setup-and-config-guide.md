# OmniAnimation - Setup & Configuration Guide

OmniAnimation delivers multi-hit weapon combo animations with built-in 3D particle weapon-slash arcs, directional swing audio, and ActionBar combo counters, plus optional ModelEngine R4 player-arm rig integration. No MythicMobs or Crucible plugin is required.

## Requirements

| Component | Version |
|---|---|
| Paper / Purpur | 1.21.0 - 1.21.11+ (built against Paper API 1.21.4) |
| Java | 21 |
| ModelEngine (Optional) | R4.1.x (`softdepend`) |

## Quick Installation (Standalone 3D Particle Mode)

1. Drop `OmniAnimation-1.0.0.jar` into your server's `plugins/` folder and start the server.
2. Hold any sword, hoe, or trident, or run `/omnianim gui` to browse the 5 built-in weapon categories (`Greatsword`, `Katana`, `Scythe`, `Spear`, `Dual Daggers`).
3. Admins can right-click any category inside `/omnianim gui` to receive a PDC-tagged demo weapon, or open `/omnianim admin` to toggle categories and settings live.

## Optional ModelEngine R4 Rig Setup

If ModelEngine R4.1+ is installed, OmniAnimation automatically attaches any `.bbmodel` blueprint matching a category's `model` key. Categories without a loaded blueprint continue running in 3D particle slash mode.

1. Place your `.bbmodel` blueprint file into `plugins/ModelEngine/blueprints/`.
2. In `plugins/ModelEngine/config.yml`:
   - Set your MineSkin API key if you use `USER_LIMB` bones so player arms display each player's actual skin (falls back to default Steve/Alex skins without a key).
   - Keep `Create Shader: true` so ModelEngine generates its limb core shader resource pack.
   - Enable State Machine / Hybrid animation support for priority layering (`hold` at priority 2, combat actions at priority 5).
3. Run `/meg reload` so ModelEngine compiles the blueprint and generates `plugins/ModelEngine/resource pack/`.
4. Serve `plugins/ModelEngine/resource pack/` to clients via `server.properties` or merge it into your server resource pack (ItemsAdder/Oraxen/Nexo). Verify that `assets/minecraft/models/custom/entities/player/right_arm.json` exists in the generated pack; without this pack, client `player_head` limb bones render as stacked heads.
5. Optional: to hide the vanilla first-person held weapon while using an arm-only rig, merge a resource pack override setting `firstperson_righthand.scale: [0, 0, 0]` on dedicated weapon models (or run `python3 scripts/generate_hide_firstperson_hand_pack.py`).

## Configuration Reference (`config.yml`)

- `mode`: `always-on` (session active whenever a matching weapon is held) or `combat-only` (activates on first strike and releases after `combat-idle-ticks`).
- `view-range-blocks`: Display entity view distance in blocks for full-body ModelEngine rigs (default `32`).
- `self-view-only`: Keeps arm-only ModelEngine rigs visible only to the wielder so bystanders do not see doubled arms.
- `prevent-block-break`: Prevents breaking blocks while holding an active flex weapon.
- `damage.enabled`: When `false`, OmniAnimation runs animations, VFX, and fires `FlexAttackEvent` without applying vanilla damage directly.
- `particle-fallback`:
  - `enabled`: Enables built-in 3D particle slash arcs when ModelEngine or a category blueprint is absent.
  - `always-show-with-model`: Layers 3D particle slashes on top of active ModelEngine rigs when `true`.
  - `actionbar-enabled`: Displays `%category% | Combo %step%/%max%` and finisher banners on the player ActionBar.
- `update-checker`: Async Modrinth/SpigotMC update check settings (`enabled`, `modrinth-slug`, `spigot-resource-id`).
- `detect`:
  - `pdc-category-key`: Item PDC string tag selecting a category directly (`omnianimation:category`).
  - `pdc-weapon-key`: Item PDC string tag selecting a bespoke entry in `overrides` (`omnianimation:weapon`).
  - `materials`: Maps vanilla `Material` names to category IDs.
- `gui.browser` & `gui.admin`: Full layout, title, row count, filler material, and slot customization for `/omnianim gui` and `/omnianim admin`.
- `categories.<id>`: Per-category toggle (`enabled`), display metadata (`display-name`, `description`, `icon`, `demo-material`), particle style (`SLASH_ARC`, `CRESCENT_CUT`, `REAPING_SWEEP`, `PIERCING_THRUST`, `TWIN_CROSS`), colors (`particle-color`, `finisher-color`), sounds (`swing-sound`, `finisher-sound`), ModelEngine blueprint ID (`model`), and combo moveset (`hold`, `unheld`, `flourish`, `inspect`, `attacks`, `special`).

Resolution priority order:
1. Override PDC weapon key (`detect.pdc-weapon-key`)
2. Override exact display name (`overrides.<id>.display-name`)
3. Category PDC key (`detect.pdc-category-key`)
4. Vanilla material mapping (`detect.materials`)

## Developer API

Listen to `com.omni.animation.api.FlexAttackEvent` to inspect, rescale, or cancel weapon combo hits before damage is applied. When `damage.enabled` is `false`, `FlexAttackEvent` still fires on the exact configured damage frame so external RPG systems can apply custom damage formulas.

## Rig Classification (Full-Body vs Arm-Only)

OmniAnimation inspects ModelEngine blueprint limb behaviors automatically via `BodyCoverage`:

| Rig Type | Detection Condition | Behavior |
|---|---|---|
| Full-body | Contains body/head/leg limb bones (`head`, `body`, `chest`, `waist`, `root`, `*_leg`, `*_foreleg`) | Hides vanilla player body and renders full rig within `view-range-blocks`. |
| Arm-only | Contains only arm bones plus item bone | Keeps vanilla player body visible; overlays arms and held weapon for the wielder (`self-view-only: true`). |

## Known Client Notes

- **Shader packs (Iris/OptiFine):** ModelEngine limb bones use vanilla core shaders; players running incompatible shaders can toggle personal animations off with `/omnianim toggle`.
- **Standalone 3D particle mode:** Works on all vanilla and modded Java clients with zero resource pack or shader requirements.
