# Open Grass

[中文](README-zh_CN.md) | **English**

Port LambdaBetterGrass to 1.21.1 NeoForge.

Use the code from the original mod version 1.5.2 with MIT open-sourced.

## What's this mod?

Have you ever used LambdaBetterGrass' better grass feature?
I have, and I liked it a lot, but I do have some complaints about it.
The main issue, I think, is that it is too closed even under the most open conditions its license allows.
That's why I made a mod of my own to solve that, and to provide an alternative to the LambdaBetterGrass feature on the NeoForge ecosystem!
Grass blocks will now connect, and nearby grass blocks will also be smoothed.

## Features

- Connect grass blocks
- Connect mycelium blocks
- Connect podzol blocks
- Connect dirt path blocks
- Connect crimson nylium blocks
- Connect warped nylium blocks
- Add a snow layer to many non-full blocks when "Better Snow" is enabled
- Add a moss layer to many non-full blocks when "Better Snow" is enabled
- ~~Add an optional built-in resource pack to get snowy fences.~~ This mod now embeds the resource pack directly
- ~~Provide an API for resource pack creators and modders to add new block connections following the better grass rules, or new alternate models for blocks following the better snow rules.~~ That is LambdAurora's work, and has nothing to do with this mod
- And more!

## Usage

Using this mod is very simple!

Install it into your mods folder — no dependencies required.

You will notice that some blocks, such as grass blocks, connect together. If you want to try other options or want the same look as OptiFine, you can open the mod's config screen from the NeoForge mod list.

### Build

Just run `./gradlew build` and everything builds automatically.

### For resource pack creators and developers

This mod is compatible with the upstream 2.0.x layer type file format (`{Name, Properties}` objects for `block`, and objects/strings/arrays for `match`), and still accepts the 1.5.2 string format; the mod API is not guaranteed to be fully identical to the upstream one.

## Compatibility

- Resource packs: the 2.0.x layer type format is supported.
- Mods: Sodium is only compatible with 0.8.14-beta.1 and above, because the Mixin signatures changed in that version.
- Compatibility with other mods and resource packs may still vary or is not yet known.

## License

Dual-licensed: MIT or The Lambda License, whichever you want.

## Credits

Thanks to [LambdAurora](https://github.com/LambdAurora) for developing and open-sourcing LambdaBetterGrass 1.5.2 and earlier versions.

Thanks to [Hangzhou DeepSeek Artificial Intelligence Basic Technology Research Co., Ltd.](https://www.deepseek.com) for providing code support for this mod.

**Thanks to every creator in the Minecraft open-source community.**
