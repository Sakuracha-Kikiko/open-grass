# 移植说明（LambdaBetterGrass 1.5.2 / Quilt 1.20.1 → 1.21.1 NeoForge）

本仓库是 [LambdaBetterGrass](https://github.com/LambdAurora/LambdaBetterGrass) 1.5.2（MIT）在
Minecraft 1.21.1 / NeoForge（21.1.x）上的移植。上游按 Quilt + Fabric Rendering API（FRAPI）编写，
这里全部改用 NeoForge 原生 API 重写，**不使用 mixin，也不使用 access widener**。

## 架构映射

| 上游（Quilt 1.20.1） | 本移植（NeoForge 1.21.1） |
| --- | --- |
| `ModelLoadingPlugin` + `ModelModifier.WRAP_PHASE` | `ModelEvent.ModifyBakingResult` + `BlockModelShaper.stateToModelLocation` 逐 state 替换 |
| FRAPI `emitBlockQuads` / `pushTransform` | `BakedModelWrapper` + 5 参 `getQuads(state, side, rand, data, renderType)`，顶点数组直接改写 |
| FRAPI `quad.colorIndex()` / `nominalFace()` | `BakedQuad#getTintIndex()` / `getDirection()` |
| FRAPI `spriteBake(sprite, BAKE_LOCK_UV)` | `OpenGrassQuadUtil#withSprite`：把顶点 UV（int 偏移 4、5）重映射到 `sprite.getU(u / 16f)` |
| FRAPI `materialFinder().ambientOcclusion(FALSE)` | `new BakedQuad(vertices, tint, dir, sprite, shade, false)` |
| `world.getBlockState(pos)` 由 FRAPI 直接传入 | `getModelData(level, pos, state, data)` 写入 `OpenGrassData.BLOCK_CONTEXT`，渲染期取出 |
| `BlockRenderLayerMap.put` 全局改层 | 包装宿主方块的 `getRenderTypes(...)` 返回 `ChunkRenderTypeSet`，并让 `getQuads` 忽略 render type 参数把 quad 全交出去 |
| `InMemoryResourcePack` + 强制 resource reload | 自定义 `SpriteSource`（`open_grass:generated`）+ 自带 `assets/minecraft/atlases/blocks.json` |
| `ModelVariantMap.fromJson`（内联 block_state） | `BlockModelDefinition.fromStream(Context#setDefinition(...))` + `IModelBakerExtension#bakeUncached` |
| `BlockBehaviour#getModelOffset` / `isSideSolidFullSquare` | `getOffset` / `isFaceSturdy(..., SupportType.FULL)` |
| `Identifier`、`Registries.BLOCK` | `ResourceLocation`、`BuiltInRegistries.BLOCK` |
| SpruceUI 设置界面 + ModMenu + `VideoOptionsScreenMixin` | 原生 `Screen` + `IConfigScreenFactory`；视频设置界面用 `ScreenEvent.Init.Post` 追加独立入口按钮，`ClientTickEvent.Post` 随窗口缩放重排（无 mixin） |
| 视频设置入口（Sodium） | `SodiumOptionsGuiMixin` + `SodiumOptionPage`（2.0.4） | Sodium 0.8.14 的公开配置 API：`ConfigEntryPoint` + `createExternalPage()`，无 mixin；未安装 Sodium 时整类不加载 |
| `@EventBusSubscriber(bus = MOD)`（已废弃） | `modEventBus.addListener(...)`（`OpenGrass` 构造器，客户端分支用 `FMLEnvironment.dist` 守卫） |

## 目录结构

```
com.sakuracha.opengrass
├── OpenGrass / Config / OpenGrassMode    入口、配置（ModConfigSpec）、渲染模式枚举
└── client
    ├── OpenGrassClient                    客户端初始化（配置界面扩展点）
    ├── OpenGrassData                      资源加载结果缓存（states / layer types / 生成贴图）
    ├── event/OpenGrassClientEvents        模型烘焙替换、SpriteSource 类型注册
    ├── resource/OpenGrassSpriteSource     把运行时生成的贴图注册进方块图集
    ├── metadata/                          states、data、layer type、layer 的解析与烘焙
    ├── model/                             BakedModel 包装、烘焙器、顶点工具
    ├── gui/SettingsScreen                 设置界面
    └── util/                              贴图合成（mask）、邻块判定
```

## 与上游的行为差异

- **不再有“迁移到 Quilt”的拦截**：上游的 `MigrationNotice`、`MainMixin`（取消 `Main.main`）整体移除。
- **雪变体**：上游用两个 metadata 相互引用实现，这里直接在烘焙结果里取同一方块 `snowy=true` 的模型。
- **`getModelData` 上的额外修复**：上游 FRAPI 直接把 `world`/`pos` 传给 `emitBlockQuads`；
  NeoForge 只能经 `ModelData` 传递，因此 `OpenGrassBakedModel` 与 `OpenGrassLayerBakedModel` 都会写入
  `OpenGrassData.BLOCK_CONTEXT`（栅栏、苔藓地毯这类 `layer` 状态的外层包装正是后者）。
- **新增 `glow_lichen` 层类型**：幽匿脉络之外的第二种“底部贴面”层，数据里只有一份 JSON。
- **层类型改为渲染原版方块状态**：1.5.2 给每种层烘焙一份自定义模型（`snowy_layer`、`mossy_layer`、
  `sculky_layer`），换资源包不会跟着变，剔除行为也不好；这里改成直接渲染该层对应的原版方块状态
  （见下面的「layer type 格式」），三个自定义模型文件随之删除。
- **Sodium 集成**：Sodium 会整体替换原版视频设置界面，因此原版界面上的入口按钮在装了 Sodium 后不会出现；
  这里改为通过 Sodium 0.8.14 的公开配置 API（`ConfigEntryPoint`、`ExternalPageBuilder`）往它的视频设置
  页面列表里加一个「Open Grass → Settings」外部页，点击后打开同一个 `SettingsScreen`，父界面是 Sodium 的
  视频设置界面，按 Esc / Done 原路返回。入口通过 `neoforge.mods.toml` 的 `sodium:config_api_user` 属性声明，
  Sodium 不在时不会加载，也不产生硬依赖。
- **1.21.1 改名**：`states/grass.json`、`data/grass.json` 已按 `short_grass` 处理；
  上游 `resourcepacks/default` 里的 `materialmaps` 是 Canvas 渲染器的材质映射（不是 OptiFine），已移除；
  该内置包的内容已并入模组 assets（见下面的「关于「资源包」」）。
- **`cave_vines_head`、`skeleton_head`、`weeping_wines`、`wither_skeleton_head`** 并不存在对应方块，加载时跳过
  （315 = 319 − 4，与上游 1.20.1 上的行为一致）。

## layer type 格式

`assets/open_grass/bettergrass/layer_types/*.json` 定义一个「覆盖层」（雪、苔藓、幽匿脉络、发光地衣……）：

| 键 | 说明 |
| --- | --- |
| `block` | 必填。该层对应的方块，也用于读取默认渲染层。可写方块 id（`minecraft:snow`），也可写 2.0.x 的 `{ "Name": "...", "Properties": { ... } }` 对象；对象里的属性会成为 `display` 的默认值 |
| `display` | 实际渲染的方块状态，如 `minecraft:sculk_vein[down=true]`；缺省为 `block` 解析出的状态（含其属性） |
| `match` | 哪些方块算作这一层。支持方块 id、`#tag`、带属性的选择器（如 `minecraft:glow_lichen[down=true]`）和 2.0.x 对象 `{ "block": "...", "properties": { ... } }`；可写单个值或数组（可混用）。对象只校验列出的属性。缺省只匹配 `block` 本身 |
| `render_layer` | 改写**宿主方块**的渲染层：宿主当前的渲染层既不是 `default` 也不在 `accepted` 里时，把它的模型改成用 `default` 渲染（`solid` 会把透明像素画成黑色，因此需要 cutout） |

上游 2.0.x 的 layer type 文件无需转换即可加载；1.5.2 的字符串形式继续支持。加载器按 `bettergrass/layer_types` 路径遍历所有命名空间，因此放在 `assets/lambdabettergrass/bettergrass/layer_types` 下的上游文件也会被读到。上游文件没有本移植的 `render_layer` 键，加载时会从 `display` 状态的默认渲染层推断：若该状态是 cutout/translucent 一类，就把宿主方块强制到对应渲染层，避免透明像素被画黑。

本移植的四个层都用 `display`：

- `snow` → `minecraft:snow`（默认 `layers=1`，2px 厚）
- `moss` → `minecraft:moss_carpet`
- `sculk` → `minecraft:sculk_vein[down=true]`（原版模型旋转 90° 后的贴面，落在方块底部 2px 处）
- `glow_lichen` → `minecraft:glow_lichen[down=true]`（同样是底部贴面）

这样覆盖层完全跟随资源包：换了材质包、改了方块模型，层也跟着变；也不用再自己维护一份模型。

关于环境光遮蔽：宿主没有随机模型偏移时，覆盖层会打开宿主模型的模型级 AO（`useAmbientOcclusion` 返回 `TRUE`），否则草下方或墙边的雪不会收到阴影，和旁边的雪亮度不一致；有随机偏移时返回 `FALSE`，改由下面的平面光照和 tint 遮蔽处理。层的水平顶面放进 UP 方向输出，并带上 `Direction.UP`；如果上方是雪层、植物或栅栏，那一格由上方方块自己的模型负责画顶面。

`snowy_grass_block` 第二层的 `top` 使用原生雪贴图而不是 `snow_outline`：`connect` 贴图是从 `top` 生成的，继续用 outline 会把那条青灰棋盘带画到雪覆草方块的侧面上。

短草、花这类方块有随机模型偏移，层 quad 必须反向平移回方块网格，否则会露出下面的方块。平移后的顶点会让原版 AO 把顶面当成非立方体面，算出接近全黑的结果。因此宿主有模型偏移时，顶面改用平面光照。短草的顶面会拆成 4x4 小格，每格的邻接遮蔽（0.7–1.0，每有一个相邻实心方块降 10%）通过 `BlockColors` 的 tint 索引 1–16 提供，因为渲染器不读取顶点颜色；没有偏移的宿主仍走正常 AO。这样墙边和雪层边缘仍有渐变，同时不会出现黑面。

关于 `render_layer`：层 quad 是发进宿主方块那一个 render type 的，`solid` 没有 alpha test，
`glow_lichen` 这种带透明像素的贴图会被画成大片黑色，所以这两个层都声明了
`{"accepted": ["cutout", "cutout_mipped", "translucent", "tripwire"], "default": "cutout"}`：
宿主（墙、台阶等）通常是 `solid`，会被换成 `cutout` 渲染。换渲染层有个副作用——`multipart` 模型
（墙、`glow_lichen` 方块本身）会按部件自己的 render type 过滤 quad，一旦外层强制成 `cutout`，
`solid` 的部件就全被滤掉、方块整个消失；因此 `OpenGrassRenderTypeBakedModel` 把 5 参 `getQuads` 收到的
`renderType` 参数丢弃，直接返回全部 quad（该模型只会在一个 render type 里渲染，这样做是安全的）。

## 关于「资源包」

上游把「资源包」用在了三个不同的地方，很容易混淆；拿 1.5.2 的 release jar 逐层拆开看是这样：

1. **模组 jar 本身就是资源包（常开、不可关）**
   NeoForge 把所有模组 jar 的根目录合成一个 `mod_resources` 包（`ResourcePackLoader` 里 `PackSelectionConfig(true, …, TOP)`，
   `withChildren(hiddenPacks)`）；每个 jar 默认是它的隐藏子包，只有 `neoforge.mods.toml` 里 `showAsResourcePack=true` 才会单独列进界面。
   所以像 `assets/minecraft/bettergrass/states/*.json` 这种直接改原版命名空间的资源，不需要任何 `pack.mcmeta`，也不需要玩家启用。

2. **可选内置包 `resourcepacks/default` 与 `resourcepacks/32x`**
   这才是通常说的「资源包」：放在 jar 里，由加载器注册后出现在资源包界面，带图标与描述。
   上游在 `LambdaBetterGrass.java` 里注册：`ResourceLoader.registerBuiltinResourcePack(id("default"), mod, DEFAULT_ENABLED)`
   与 `(id("32x"), mod, NORMAL)` —— 前者默认启用、可关闭，后者默认关闭。
   内容（release jar 实测）：`default` 共 176 个文件、约 300 KB，包含 12 种栅栏的积雪/苔藓层
   （内联 `block_state` multipart、81 个模型 + 5 个模板、69 张 fence 贴图、`mycelium` 覆盖数据、3 个 Canvas materialmap）；
   `32x` 只有 `pack.mcmeta` 和 512×512 的 `pack.png`，没有实际内容。

3. **运行时生成的内存包**
   上游的 `LBGResourcePack extends InMemoryResourcePack`：把 mask 合成出来的 `connect`/`blend_up`/`blend_up_m`/`arch` 贴图
   写成 `textures/block/bettergrass/*.png`，插入资源栈最顶层并强制重载一次。它不在资源包界面里出现。

本移植的处理：

- `default` 的内容**并入模组自身的 assets**（`assets/minecraft/bettergrass/data/*_fence.json`、`assets/open_grass/models|textures/block/...`），
  行为等同上游的「默认启用」，但玩家无法关闭（也就不用 `pack.mcmeta`，格式问题随之消失）。
- `32x` 未复刻：上游本来就是空壳，没有内容可丢。
- `materialmaps` 删除：属于 Canvas 渲染器，NeoForge 没有对应物。
- 第三层换成 `OpenGrassSpriteSource`（`open_grass:generated`）+ 自带 `assets/minecraft/atlases/blocks.json`，
  不再需要「插入包 + 强制 reload」。
- 如果以后想让某个包在界面里可选：`AddPackFindersEvent#addPackFinders(new ResourceLocation("open_grass:resourcepacks/default"),
  PackType.CLIENT_RESOURCES, Component.literal("Open Grass - Default extension"), PackSource.BUILT_IN, false, Pack.Position.TOP)`。
  注意 NeoForge 的资源包只有「强制启用」与「默认关闭」两态（该方法的 javadoc 明确写了 resourcepack 默认是关的），
  没有上游 `DEFAULT_ENABLED` 那种「默认开、可关」；1.21.1 的资源包格式是 34（数据包 48）。

## 验证方式

```bash
export JAVA_HOME=/path/to/jdk21
./gradlew build          # 产出 build/libs/open_grass-<version>.jar
./gradlew runClient      # 开发客户端
```

- 日志应有 `Loaded 315 better grass states and 4 layer types.`，且没有 `Failed to retrieve texture` 警告。
- 渲染效果需要进游戏目视确认：`FANCY` 下草方块台阶的侧面应被草贴图覆盖（`OFF` 下是泥土），
  雪地上的栅栏顶部与横杆应有积雪层，`sculk_vein` 周围方块的底部应铺满幽匿贴图，
  `glow_lichen` 附近的石墙底部应透出带镂空的灰绿色贴图（不能是黑块）。

## 尚未完成 / 已知限制

- 没有做单元测试；渲染验证靠日志与游戏内目视。
- 未移植上游的 Fabric 数据生成器（datagen）；`states` / `data` JSON 直接维护，靠加载日志和游戏内场景验证。
- Sodium 集成要求 Sodium 0.8.14-beta.3 及以上（其公开配置 API 从 0.8.14 开始提供）；开发环境因此使用
  NeoForge 21.1.262（Sodium 自身的最低要求），发布元数据仍声明 21.1.250。
- 装了 Sodium 时，原版视频设置界面不会出现，入口只存在于 Sodium 的界面里；没有 Sodium 时入口按钮照旧。
- 上游 `resourcepacks/32x` 只有 `pack.mcmeta` + `pack.png`（512×512 图标）三个条目，是空壳占位包，本移植未复刻，因此资源包界面里看不到它。
- 不支持 Canvas 渲染器的 `materialmaps`；上游那三份（`bamboo`、`bamboo_sapling`、`grass`）已删除，NeoForge 上没有对应机制。
- 上游主 jar 还内置了 26 个 `assets/cinderscapes/bettergrass/states` + 26 个 `data` 兼容数据，本移植未搬运；
  1.5.2 的 `model` 兼容路径与 `cinderscapes:ash` 层也已一并移除（上游 2.0.x 同样没有 ash 层）。
- 设置界面只暴露 `mode` 与 `better_snow`（与上游一致），没有复用上游 SpruceUI 的样式。
