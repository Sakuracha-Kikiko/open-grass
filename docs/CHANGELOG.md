# Open Grass Changelog

## Unreleased

- Fixed the teal checker band on snowy grass block sides. The second layer of
  `snowy_grass_block` used `snow_outline` as its top texture, and the generated
  connect texture inherited that outline. That layer now uses plain snow, so the
  connected snowy side is solid white.

- Fixed the lighting of layered snow under plants and next to walls. Layer
  overlays use the host model's ambient occlusion when the host has no random
  model offset. For short grass and flowers the exposed top face is lit with flat
  lighting instead. Shifting that face back to the block
  grid made vanilla treat it as a non-cubic face and shade it almost black.
  For short grass the top is split into a 4x4 grid and each cell carries its
  neighbour-occlusion shade as a block tint (tint indices 1..16, each solid
  neighbour reduces the cell by 10%), because vertex colours are not read by
  the renderer. This keeps the gradient next
  to solid blocks and matches the surrounding snow. Overlays on blocks
  without a model offset keep the normal ambient occlusion.

## 2.0.0

- Fixed dangling state metadata references. Restored the candle, double-flower
  and wither-rose metadata files that the earlier cleanup had deleted while
  their states still pointed at them, and pointed `short_grass` at its own
  metadata file. Removed the four state files for blocks that do not exist in
  1.21.1 (`cave_vines_head`, `skeleton_head`, `weeping_wines`,
  `wither_skeleton_head`) together with their orphaned metadata, and dropped
  the two unreferenced hanging-roots and spore-blossom metadata files.

- Added the missing layer metadata for end rods, tripwires and lit campfires,
  matching upstream 2.0.x: moss on end rods, snow on tripwires (with a small
  vertical offset), and no snow, moss or glow lichen on lit campfires.

- Layer type files now accept both the 1.5.2 format and the LambdaBetterGrass
  2.0.x format. `block` can be a block id or a `{Name, Properties}` state
  object; `match` accepts strings, tags, bracket selectors, and
  `{block, properties}` objects, as a single value or a mixed array. When the
  `render_layer` extension is absent, the host render layer is inferred from
  the display state so upstream files keep transparent layers out of solid
  rendering.

- Updated the README compatibility notes and the layer type documentation to
  describe the accepted formats.

- Fixed the missing snow-layer side next to a fence. The host block's occlusion
  shape culled the layer face while the fence did not cover the boundary, which
  exposed the grey side of the snowy grass block. The culled layer faces are
  now emitted in the unculled pass when the neighbour has no layer of its own.

## 1.5.2.5

- Completed the language files. Added Catalan (ca_es), Malay (ms_my),
  Swedish (sv_se) and Malay in Jawi script (zlm_arab); filled in the missing
  better-grass mode labels and Sodium page name in the existing languages;
  renamed the settings screen title from "LambdaBetterGrass" to "Open Grass"
  everywhere; and dropped the removed Cinderscapes ash example from the
  Simplified Chinese better-snow tooltip.

- Removed the legacy `model` layer type key and the `cinderscapes:ash`
  layer inherited from 1.5.2. Every layer now renders a block state through
  `display`; the `ash_layer` model and the per-block `ash` entries in the
  data files were deleted. Upstream 2.0.x also ships no ash layer.

- Added Sodium integration. When Sodium is installed, Open Grass
  registers a "Settings" page in Sodium's video settings screen through
  Sodium's public configuration API, so the settings are reachable even
  though Sodium replaces the vanilla video settings screen. Closing the
  page returns to Sodium's screen. Sodium stays a soft dependency: the API
  is compile-only and the entry point is declared as a
  `sodium:config_api_user` mod property.

- Added an "Open Grass" entry button to the vanilla video settings screen
  that opens the mod's settings. It sits at the bottom-left, next to the
  centered "Done" button, and moves to the title row when the window is too
  narrow. No mixin is involved: `ScreenEvent.Init.Post` adds the button and
  `ClientTickEvent.Post` repositions it when the window is resized.

## 1.5.2.4

- Fixed snowy grass never connecting to blocks covered by a faux snow layer
  (a snow-covered fence, for example). The connection code looked the layer
  block up with a `bettergrass/states/` prefixed identifier, while states
  are indexed by block identifier only, so the branch could never match and
  the connected side texture was never used.

## 1.5.2.3

- Added the `glow_lichen` layer type: glow lichen (the `down=true` state) is
  drawn on blocks next to it, like snow and sculk.
- `match` now accepts block state selectors with properties, e.g.
  `minecraft:glow_lichen[down=true]`.
- Data coverage: 43 new `states` and 24 new `data` files (candle cakes,
  copper doors and trapdoors including the waxed variants, mud/polished
  tuff/tuff/tuff brick walls, `chorus_flower`, `chorus_plant`,
  `dragon_egg`, bamboo and cherry buttons, `sculk_vein`); 19 empty `data`
  files were removed. 319 states and 212 data files now ship.
- Fixed transparent layers drawn as solid black: the layer is emitted in the
  host block's render type, so hosts that rendered as `solid` (walls,
  stairs, ...) turned the transparent pixels of the lichen texture black.
  They are now rendered on the layer's declared render type (`cutout`), and
  models that split their quads per render type (multipart walls) no longer
  lose geometry.

## 1.5.2.2

- Layer types can now render a vanilla block state instead of a custom model.
  - Added the `display` key: the block state drawn by the layer, e.g.
    `minecraft:sculk_vein[down=true]`.
  - Added the `match` key: which blocks count as this layer (block ids,
    `#tags`, or a list of both); it defaults to the `block` itself.
  - `snow`, `moss` and `sculk` now draw vanilla states; `snowy_layer`,
    `mossy_layer` and `sculky_layer` were removed.
  - Layers follow resource packs and are culled like the vanilla block.
  - The old `model` key was kept for compatibility (`ash` used it); both were
    removed later, see 2.0.0.
- Documented the layer type format in the porting notes.

## 1.5.2.1

Initial port of LambdaBetterGrass 1.5.2 (MIT) to Minecraft 1.21.1 /
NeoForge 21.1.x, without mixins and without an access widener.

- Better grass: `OFF`, `FASTEST`, `FAST` and `FANCY` modes, including the
  `blend_up` and `arch` connection shapes.
- Better snow: snow, moss and sculk layers on non-full blocks, and snowy
  fences (built in, no resource pack to enable).
- The 1.5.2 JSON data is kept: 207 `data` and 276 `states` files, renamed
  for 1.21.1 (`grass` → `short_grass`); 272 states load, the four unknown
  blocks (`cave_vines_head`, `skeleton_head`, `weeping_wines`,
  `wither_skeleton_head`) are skipped as upstream does.
- Settings screen with mode, better snow and reset, reachable from the mod
  list; stored in `config/open_grass-client.toml`.
- Fixed `blend_up_m` connection textures being mirrored: the dirt part of
  the side texture flipped while only the grass shape should mirror.
- Removed the Quilt migration notice and the `Main` mixin that refused to
  start on Fabric.
