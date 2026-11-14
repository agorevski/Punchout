# :pixelart — procedural original pixel art

Pure-Kotlin (JVM, no Android deps) generator for every visual asset in **Haymaker**: opponents, the
player boxer (seen from behind), portraits, referee, arenas, crowd, effects, logo and a bitmap font.
Nothing is loaded from image files — every pixel is computed into ARGB `IntArray`s (`PixelImage`), so
the art is 100% original and license-clean. Output is deterministic (same input → identical pixels).

![opponents](../docs/art/curated_opponents.png)

## Entry points

```kotlin
val sf: SpriteFactory = PixelArt.sprites      // ProceduralSpriteFactory
val font: PixelFont   = PixelArt.font         // 5x7 + 1px drop shadow, glyphHeight = 8
val big: PixelFont    = PixelArt.fontLarge    // 2x variant, glyphHeight = 16
val cache: SpriteCache = PixelArt.cache       // LRU memo keyed by (look, pose, frame)
```

| Call | Size | Notes |
|---|---|---|
| `opponent(look, pose, frame)` | 96×128 (HEAVY 108×128, GIANT 128×168) | every `OpponentPose`; feet at bottom, centred. Frame index wraps. |
| `player(look, pose, frame)` | 80×110 | back view, waist at 80% height, legs cropped at the bottom |
| `portrait(look, size)` | size×size | head & shoulders on a trunk-coloured burst, framed |
| `referee(frame)` | 96×128 | `refereeFrameCount()` = 6: 0-1 idle, 2-3 counting, 4 "fight!", 5 wave-off |
| `arena(style, w, h)` | w×h | full scene (backdrop + static crowd + mat + ropes) |
| `arenaForeground(style, w, h)` | w×h | ropes/posts only (transparent) — layer over an animated crowd |
| `crowdArea(w, h)` | `[x,y,w,h]` | where the crowd strip sits inside `arena(w,h)` |
| `crowd(style, w, h, frame, excitement)` | w×h | 8-frame cycle; more arms/flash bulbs as excitement → 1 |
| `effect(name, frame)` | 16–90 px | `spark star sweat pow bam ko tko block whoosh combo flash dust`; unknown → small spark. `effectFrameCount(name)` |
| `logo(w, h)` | w×h | "HAYMAKER" chunky italic, gradient, extrusion, outline, glove motif |

Suggested render order for a fight: `arena` → `crowd` (at `crowdArea`, animated) → `arenaForeground` →
opponent → referee → player (optionally with alpha) → effects.

### Side conventions
Sides are **anatomical**, matching `:motion`:
* Opponent faces the camera, so his **LEFT hand is on screen-right** (`PUNCH_LEFT_HIGH` comes from screen-right).
* `HIT_HEAD_LEFT` = hit by the *player's* left punch → opponent's head snaps toward screen-right.
* `DODGE_LEFT` = opponent moves to his left (screen-right).
* Player is seen from behind, so his LEFT = screen-left.

### Frame counts
Opponent: IDLE 4, GUARD/BLOCK_*/DODGE_*/DUCK 2, TELEGRAPH_* 4 (glint on odd frames; SPECIAL has an aura),
PUNCH_* 3 (wind → extended & foreshortened → recover), UPPERCUT 3, SPECIAL 4, HIT_* 2, STUNNED 4 (orbiting stars),
KNOCKDOWN 4, DOWN 2, GETUP 4, TAUNT 4, VICTORY 4, DEFEATED 2.
Player: IDLE 4, guards 2, every punch 3, SLIP_*/DUCK 2, HIT 2, KNOCKDOWN 4, VICTORY 4.

## Utilities
`ImageOps`: `scale` (integer NN), `resize` (NN), `flipH`, `paletteSwap`, `tint`, `flashWhite` (hit frames),
`silhouette`, `fade`, `blit` (alpha composite), `crop`, `outline`, `bounds`.
`Colors`: ARGB/HSL helpers, `lerp`, `over`. `Ramp.of(color)`: 6-step hue-shifted shading ramp.
`BitmapFont`: `render`, `renderOutlined`, `drawInto`, multi-line `\n` support, `measureHeight`.

## Technique
1. **Parametric skeleton** (`Rig.kt`): `Build` holds per-`BodyType` proportions (head radii, shoulder/waist/hip
   widths, limb lengths, glove radius, belly, muscle). A `Pose` describes one frame (crouch, lean, twist, head
   offset/turn/squash, hand targets in arm-length units relative to each shoulder, glove scale for
   foreshortening, face expression, FX flags). `Rig.solve` → joints, with 2-bone IK for elbows/knees.
2. **Shape toolkit** (`Painter.kt`): body parts are unions of analytic ellipses, tapered capsules and polygons
   rasterised at native resolution. Each pixel gets a pseudo-normal → lit by a fixed top-left light →
   quantised onto a `Ramp` with 4×4 Bayer dithering at band edges. Each part gets a 1px *selective outline*
   (darkest ramp colour, softened on the lit side) and an optional right-edge rim light. Parts are drawn in
   z-order (cape → hair back → legs → trunks → torso → head → arms → gloves → overlays).
3. **Hand-placed detail**: faces (eyes/brows/mouth per `Face` expression), muscle lines, abs, laces, trims are
   pixel-level strokes clipped to the part they decorate.
4. **Arenas**: a real perspective projection (`RingGeom`) of a 6m ring: per-pixel mat with lighting falloff and
   a logo mapped in mat space, apron stripes, 3D rope capsules and posts, plus style-specific backdrops
   (`Backdrops.kt`) and a procedural crowd (`Crowd`).

Performance (desktop JVM): all ~75 opponent frames for one look ≈ 50 ms; all 8 arenas at 320×180 ≈ 40 ms.

## Adding things
* **New look option**: add the enum value in `Contracts.kt`, then draw it in `Heads.drawFront/drawBack`
  (head items) or `FrontBoxer`/`PlayerBack` (body items). Use `p.part(ramp) { ellipse(..); capsule(..) }`
  for shaded/outlined shapes and `p.px/line/curve(..., clip = true)` for detail.
* **New signature**: add a flag in `Style` (parsed from `look.signature`, case-insensitive substring) and
  branch on it where needed (see `robot`, `clown`, `tattoo`, `scar`, `zombie`, `gold`).
* **New pose/frame**: add a case to `OpponentPoses.pose` / `PlayerPoses.pose` and its count in `frameCount`.
  Prefer describing one side and calling `mirror()` for the other.
* **New arena**: add an `ArenaStyle`, an `ArenaTheme` in `Arenas.theme` and a backdrop function.

## Tests & previews
`./gradlew :pixelart:test` — completeness (every pose/frame/body type, in-canvas), determinism, look
attributes all change pixels, arena distinctness, crowd/effects/font/logo/portrait/referee, ImageOps, cache,
and a <150 ms performance bound.

Visual contact sheets: `HAYMAKER_PREVIEW=$PWD/pixelart/build/art-preview ./gradlew :pixelart:test --tests '*PreviewTest*' --rerun`
writes PNGs (opponent pose sheets per look, player, arenas landscape/portrait, composed scene, crowd,
effects, logo, font, referee, portraits, accessory/hair/signature gallery). Curated copies live in `docs/art/`.
