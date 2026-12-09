# OmniAnimation - Architecture, Provenance, and Verification

## Development Provenance

Developed from July 2026 with a custom hand-rigged Blockbench weapon model (`assets/modelengine/flex_greatsword.bbmodel`), custom first-person hand resource pack (`assets/resourcepack/omnianimation-hide-firstperson-hand`), and 26 Kotlin source classes.

## Module Architecture

Category resolver (`category`), directional cone combat executor and combo state machine (`combat`), built-in 3D particle slash-arc fallback + optional ModelEngine R4 rig controller (`model`), and GUI browser (`gui`).

## Concurrency, Folia Safety, and Persistence

Folia-supported (`folia-supported: true`), per-player state isolation, `self-view-only` arm rig filtering, and zero external hard dependencies via particle slash fallback.

## Project Icon Asset

The project icon (`assets/icon_3d.png`) is a deterministic 3D orthographic isometric render created in Blender 5.0.1 (`BLENDER_EEVEE`, `Closest` nearest-neighbor pixel filtering) using standard Minecraft 1.21.4 block and extruded 3D item geometry. Zero generative AI image models were used.

## Automated Testing and Live Verification

Verified with 4 JUnit 5 test suites, strict bytecode audit, and full 05:52 live Paper 1.21.4 + ModelEngine R4 combo showcase.

- Public Source Repository: https://github.com/SalyyS1/OmniAnimation
- 3D Blender Icon Asset: https://github.com/SalyyS1/OmniAnimation/blob/main/assets/icon_3d.png
- Live Paper 1.21.4 Gameplay Walkthrough: https://omnisamp.github.io/omni-media/videos/omnianimation_showcase.mp4?v=4
