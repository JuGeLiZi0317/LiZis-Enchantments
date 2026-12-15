# LiZi's Enchantments Public API Contract

- **Target**: Minecraft `1.21.1` / NeoForge `21.1.244` / Java `21`
- **Mod ID**: `lizi_enchantments`
- **Root Package**: `com.lizi.enchantments`
- **Local Maven Coordinate**: `com.lizi.enchantments:lizi_enchantments:1.0.3`（含主 JAR 与 `-sources.jar`）

## 1. Gradle 依赖接入（附属模组 `build.gradle`）

先在本体工作区执行 `./gradlew publishToMavenLocal`，附属工作区按以下方式引入：

```groovy
repositories {
    mavenLocal()
}

dependencies {
    implementation "com.lizi.enchantments:lizi_enchantments:1.0.3"
}
```

并在附属 `neoforge.mods.toml` 中声明对 `lizi_enchantments` 的依赖（`mandatory` 或 `optional`）。

---

## 2. 双端隔离与调用时机规则

| 包路径 | 双端安全性 | 推荐注册/调用时机 |
| :--- | :--- | :--- |
| `com.lizi.enchantments.api` | **双端 / 独立服务端安全**（零客户端依赖） | 模组构造方法或 `FMLCommonSetupEvent`（线程安全） |
| `com.lizi.enchantments.api.client` | **仅限客户端（`@OnlyIn(Dist.CLIENT)`）** | `@Mod(dist = Dist.CLIENT)` 构造方法或 `FMLClientSetupEvent`（线程安全） |

> **红线**：严禁在通用/服务端代码中直接 `import` 或触碰 `com.lizi.enchantments.api.client.*`。所有注册表底层均使用 `ConcurrentHashMap` / `CopyOnWriteArrayList`，支持并行生命周期事件安全注册。

---

## 3. 通用 / 服务端安全 API (`com.lizi.enchantments.api`)

### 3.1 `LiziEnchantmentApi` — 动态附魔标签与获取途径接入

接入本体 `DynamicTagPack`（`SERVER_DATA` 内存数据包）与钓鱼兜底 GLM。所有开关采用 `BooleanSupplier` 延迟求值，在世界加载与 `/reload` 时自动生成：
- `#minecraft:in_enchanting_table`
- `#minecraft:tradeable`
- `#minecraft:on_random_loot`
- `#minecraft:treasure`（凡 `enabled == true && allowEnchantingTable == false` 自动纳入，触发村民双倍定价）

```java
// 注册条目 Record
public record EnchantmentTagEntry(
    ResourceKey<Enchantment> key,
    BooleanSupplier enabled,
    BooleanSupplier allowEnchantingTable,
    BooleanSupplier allowVillagerTrade,
    BooleanSupplier allowLootAndFishing,
    BooleanSupplier allowFishingOnly // 可选，5 参数构造器默认 () -> false
)
// 便捷判定方法：isEnabled(), canUseEnchantingTable(), canUseVillagerTrade(),
//               canUseLootAndFishing(), isTreasureEnchantment(), isFishingOnlyFallback()

public static void registerEnchantmentTags(EnchantmentTagEntry entry);
public static void registerEnchantmentTags(
    ResourceKey<Enchantment> key,
    BooleanSupplier enabled,
    BooleanSupplier allowEnchantingTable,
    BooleanSupplier allowVillagerTrade,
    BooleanSupplier allowLootAndFishing
);
public static Collection<EnchantmentTagEntry> getRegisteredEntries();
public static Optional<EnchantmentTagEntry> getEntry(ResourceLocation enchantmentId);
public static int getEnchantmentLevel(ItemStack stack, ResourceKey<Enchantment> enchantmentKey);
```

### 3.2 `LiziChargeableApi` — 蓄力武器 Mixin 扩展点

复用本体对 `ItemStack#getUseDuration(LivingEntity)` 与 `ItemStack#getUseAnimation()` 的 Mixin。**仅在物品原本 `useDuration <= 0` 或 `useAnimation == UseAnim.NONE` 时查询**，附属模组无需编写任何 Mixin。

```java
public record ChargeProfile(int useDuration, UseAnim useAnimation) {
    public static final ChargeProfile DEFAULT_SPEAR = new ChargeProfile(72000, UseAnim.SPEAR);
}

@FunctionalInterface
public interface ChargeableProvider {
    @Nullable ChargeProfile resolve(ItemStack stack, @Nullable LivingEntity entity);
}

public static void registerPredicate(Predicate<ItemStack> predicate);
public static void registerPredicate(Predicate<ItemStack> predicate, int useDuration, UseAnim useAnimation);
public static void registerPredicate(Predicate<ItemStack> predicate, ChargeProfile profile);
public static void registerProvider(ChargeableProvider provider);
@Nullable public static ChargeProfile resolveProfile(ItemStack stack, @Nullable LivingEntity entity);
public static boolean isChargeable(ItemStack stack);
public static boolean isUsableOffhandItem(ItemStack offhand, Player player);
```

> 蓄力的触发与释放仍由附属在 `PlayerInteractEvent.RightClickItem`（推荐先检查 `!isUsableOffhandItem(offhand, player)` 后调用 `player.startUsingItem(MAIN_HAND)`）与 `LivingEntityUseItemEvent.Stop` 中处理。

### 3.3 `LiziCombatApi` — Boss 保护名单、友伤过滤与通用物理工具

```java
// 共享本体 #c:bosses + general.globalBossLikeEntities（默认含 Warden / Elder Guardian）
public static boolean isBossOrProtected(@Nullable LivingEntity target);
public static boolean isBossOrProtected(@Nullable EntityType<?> entityType);

// 统一排除自身、无敌、旁观/创造玩家、同队、PvP 保护玩家与玩家驯服宠物
public static boolean isValidCombatTarget(@Nullable Entity attacker, @Nullable LivingEntity candidate);

// 防卡墙安全传送（检测 basePos 至 +1.0 格碰撞箱，自动解除骑乘并服务端同步客户端）
@Nullable public static Vec3 findSafeTeleportPosition(ServerLevel level, LivingEntity entity, Vec3 basePos);
public static boolean safeTeleport(ServerLevel level, LivingEntity entity, Vec3 targetPos, boolean resetFallDistance);

// 复用本体锥形平滑寻踪转向（仅服务端 tick 调用，保持原速率不变）
public static boolean applyHomingSteering(
    Entity projectile, @Nullable Entity owner, @Nullable UUID ownerUuid,
    int homingLevel, boolean updateRotation
);
```

### 3.4 `LiziEffectApi` — 服务端安全视觉涟漪发包

复用本体 S2C 网络包与纯客户端视觉渲染器（绝不破坏真实世界方块）。

```java
// 同心圆地面方块震起涟漪（radius 安全钳制 [1.0, 24.0]）
public static void triggerSeismicRipple(ServerLevel level, BlockPos center, float radius);
public static void triggerSeismicRipple(ServerLevel level, BlockPos center, float radius, double broadcastRange);

// 指定地表方块组瞬时推进波浪（单包最多 128 格，peakHeight 钳制 [0.1, 2.0]）
public static void triggerWaveRowRipple(
    ServerLevel level, List<BlockPos> blocks, float dirX, float dirZ, float peakHeight
);
public static void triggerWaveRowRipple(
    ServerLevel level, Vec3 origin, List<BlockPos> blocks,
    float dirX, float dirZ, float peakHeight, double broadcastRange
);
```

### 3.5 `LiziAnimationApi` — 轻量 Bedrock `1.8.0` 玩家骨骼动画引擎

零外部依赖（无需 GeckoLib / playerAnimator），服务端直接驱动玩家及其周围观察者客户端播放或淡出骨骼动画：
- **动画 JSON 放置路径**：`assets/<mod_id>/animations/*.animation.json`（引擎启动与 `F3+T` 热重载时自动扫描所有已加载模组与资源包）；
- **动画注册键**：`<mod_id>:<animation_key>`（例如 `lizi_battle_expansion:iaido_flash_charge`）；
- **支持格式特性**：
  - `animation_length`（秒）、`loop`（`false` / `true` / `"hold_on_last_frame"`）；
  - 关键帧兼容时间戳映射对象（`{ "0.0": { "vector": [...], "easing": "..." } }`）、无时间戳静态姿势对象（`{ "vector": [...] }`）与裸数组（`[x, y, z]`）；
  - 缓动曲线：`linear`、`easeIn/Out/InOut` 的 `Quad` / `Cubic` / `Quart` / `Back`（未知名称安全回退 `linear`）；
- **支持骨骼清单**（还原 Blockbench 父子层级 `controller -> body (腰部支点 0,12,0) -> (head, right_arm, left_arm)`，自动同步外层皮肤与左手主手镜像）：
  - `controller`（整体重心位移与旋转）、`body`、`head`、`right_arm`、`left_arm`、`right_leg`、`left_leg`、`right_item`、`left_item`（手持物品虚拟骨骼，作用于 `ItemInHandLayer`）。

```java
public static final float DEFAULT_PLAY_FADE_SECONDS = 0.08F;
public static final float DEFAULT_STOP_FADE_SECONDS = 0.10F;

// 播放动画并同步至玩家自身及所有追踪观察者（支持与上一动作平滑 Cross-Fade）
public static void playAnimation(ServerPlayer player, ResourceLocation animationId);
public static void playAnimation(ServerPlayer player, ResourceLocation animationId, float fadeSeconds);

// 停止动画（平滑淡出至原版姿态；传入 expectedAnimationId 时仅当前动画匹配才停止，防止误打断新动作）
public static void stopAnimation(ServerPlayer player);
public static void stopAnimation(ServerPlayer player, @Nullable ResourceLocation expectedAnimationId);
public static void stopAnimation(ServerPlayer player, @Nullable ResourceLocation expectedAnimationId, float fadeSeconds);
```

---

## 4. 仅客户端 API (`com.lizi.enchantments.api.client`)

### 4.1 `LiziHandbookApi` — 附魔手册双层导航与拓展卡片注册

手册采用「**顶部模组专题 (`HandbookModule`) + 左侧装备/功能分类 (`HandbookCategory`) + 右侧可滚动详情与拓展卡片 (`DetailSection`)**」三层结构：
- 顶栏固定置顶 `MODULE_ALL`（全部）与 `MODULE_CORE`（本体），附属专题按 `sortOrder` 排列（超宽自动显示 `<` / `>` 横向翻页箭头）；
- 词条自动融入搜索、「主手」过滤、左侧 7 颗分类胶囊交集筛选、背包悬停 `[H]` 键直达、注册表互斥附魔跳转及 `LiziEnchantmentApi` 获取状态同步（若未显式提供 `statusSupplier`）。

```java
// 内置顶部专题常量
public static final ResourceLocation MODULE_ALL;  // lizi_enchantments:all
public static final ResourceLocation MODULE_CORE; // lizi_enchantments:core

// 左侧装备/功能分类枚举
public enum HandbookCategory { TOOLS, RANGED, MELEE, ARMOR, CONTROL, SPECIAL }

// 顶部模组专题书签
public record HandbookModule(ResourceLocation id, Component title, ItemStack icon, int sortOrder, int accentColorRgb);

// 右侧可滚动详情区下方的自动折行拓展说明卡片
public record DetailSection(Component heading, List<ItemStack> icons, Component body, int accentColorRgb);

// 实时启用与获取途径状态快照
public record EntryStatus(boolean enabled, boolean allowEnchantingTable, boolean allowVillagerTrade, boolean allowLootAndFishing);

// 词条链式构造器：HandbookEntry.builder(entryId, moduleId, category)
//   .enchantment(ResourceKey<Enchantment>)
//   .title(Component)
//   .description(Component)
//   .showcaseIcons(List<ItemStack>) / .addShowcaseIcon(ItemStack)
//   .mechanicBadges(List<Component>) / .addMechanicBadge(Component)
//   .dynamicStats(IntFunction<List<Component>>)
//   .addSection(DetailSection) / .sections(List<DetailSection>)
//   .status(Supplier<EntryStatus>) / .status(enabled, table, villager, loot)
//   .configOpener(Consumer<Screen>)
//   .themeColor(int rgb)
//   .sortOrder(int)
//   .build()

public static void registerModule(HandbookModule module);
public static List<HandbookModule> getRegisteredModules();
public static void registerEntry(HandbookEntry entry);
public static List<HandbookEntry> getAllEntries();
public static Optional<HandbookEntry> findEntryByEnchantment(@Nullable ResourceLocation enchantmentId);
public static void openHandbook(@Nullable Screen parent);
public static void openHandbookToEnchantment(@Nullable Screen parent, @Nullable ResourceLocation enchantmentId);
```

### 4.2 `LiziGuiRenderApi` — 轻量 2D 星辉 GUI 渲染工具

静态门面，严格恢复 OpenGL 状态，适合在附属自定义 `Screen` 中复用：

```java
public static void drawArcanePanel(GuiGraphics g, float x, float y, float w, float h, float bevel,
                                   int topColor, int bottomColor, int borderColor, boolean cornerAccents);
public static void drawHorizontalGradient(GuiGraphics g, float x, float y, float w, float h,
                                          int leftColor, int rightColor, boolean additive);
public static void drawGlowDisc(GuiGraphics g, float cx, float cy, float radius, int argb, boolean additive);
public static void drawGlowArc(GuiGraphics g, float cx, float cy, float radius, float thickness,
                               float startRad, float sweepRad, int segments, int argb, boolean additive);
public static void drawGlowLine(GuiGraphics g, float x1, float y1, float x2, float y2, float thickness,
                                int startArgb, int endArgb, boolean additive);
public static void drawStarburst(GuiGraphics g, float cx, float cy, float radius, float rotationRad, int coreArgb);
public static void drawGlowCone(GuiGraphics g, float ox, float oy, float length, float centerRad,
                                float halfAngleRad, int originArgb, int edgeArgb);
public static int lerpArgb(int startArgb, int endArgb, float t);
public static int withAlpha(int rgb, float alpha);
public static float easeOutBack(float t);
public static float easeOutCubic(float t);
```

---

## 5. 附属模组最小接入示例 (Minimal Example)

```java
// ===== 通用主类（双端安全） =====
@Mod("lizi_battle_expansion")
public final class BattleExpansionMod {
    public static final ResourceKey<Enchantment> SHOCKWAVE_SLASH = ResourceKey.create(
            Registries.ENCHANTMENT,
            ResourceLocation.fromNamespaceAndPath("lizi_battle_expansion", "shockwave_slash")
    );

    public BattleExpansionMod(IEventBus modBus) {
        modBus.addListener(this::onCommonSetup);
    }

    private void onCommonSetup(FMLCommonSetupEvent event) {
        // 1. 接入本体动态标签（宝藏级：移出附魔台自动进 #minecraft:treasure）
        LiziEnchantmentApi.registerEnchantmentTags(
                SHOCKWAVE_SLASH,
                () -> true,  // enabled
                () -> false, // allowEnchantingTable (false => treasure)
                () -> true,  // allowVillagerTrade
                () -> true   // allowLootAndFishing
        );

        // 2. 复用蓄力武器 Mixin（零 Mixin 实现长按蓄力剑）
        LiziChargeableApi.registerPredicate(
                stack -> LiziEnchantmentApi.getEnchantmentLevel(stack, SHOCKWAVE_SLASH) > 0,
                72000,
                UseAnim.SPEAR
        );
    }

    // 3. 服务端战斗逻辑复用 Boss 保护、地面涟漪特效与 Bedrock 玩家骨骼动画
    public static void triggerSlashImpact(ServerLevel level, ServerPlayer attacker, LivingEntity target) {
        ResourceLocation slashAnim = ResourceLocation.fromNamespaceAndPath("lizi_battle_expansion", "iaido_flash_slash");
        LiziAnimationApi.playAnimation(attacker, slashAnim, 0.06F);
        if (LiziCombatApi.isBossOrProtected(target)) {
            return;
        }
        LiziEffectApi.triggerSeismicRipple(level, target.getOnPos(), 4.5F);
    }
}

// ===== 客户端初始化类（严格隔离于 Dist.CLIENT） =====
@Mod(value = "lizi_battle_expansion", dist = Dist.CLIENT)
public final class BattleExpansionClient {
    public static final ResourceLocation MODULE_BATTLE =
            ResourceLocation.fromNamespaceAndPath("lizi_battle_expansion", "battle_arts");

    public BattleExpansionClient(IEventBus modBus) {
        modBus.addListener(this::onClientSetup);
    }

    private void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            LiziHandbookApi.registerModule(new LiziHandbookApi.HandbookModule(
                    MODULE_BATTLE,
                    Component.translatable("module.lizi_battle_expansion.battle_arts"),
                    new ItemStack(Items.NETHERITE_SWORD),
                    10,
                    0xFF6B6B
            ));

            LiziHandbookApi.registerEntry(LiziHandbookApi.HandbookEntry.builder(
                            ResourceLocation.fromNamespaceAndPath("lizi_battle_expansion", "shockwave_slash"),
                            MODULE_BATTLE,
                            LiziHandbookApi.HandbookCategory.MELEE
                    )
                    .enchantment(BattleExpansionMod.SHOCKWAVE_SLASH)
                    .title(Component.translatable("enchantment.lizi_battle_expansion.shockwave_slash"))
                    .description(Component.translatable("enchantment.lizi_battle_expansion.shockwave_slash.desc"))
                    .showcaseIcons(List.of(new ItemStack(Items.NETHERITE_SWORD)))
                    .mechanicBadges(List.of(Component.literal("蓄力触发"), Component.literal("主动战技")))
                    .themeColor(0xFF6B6B)
                    .dynamicStats(lv -> List.of(Component.literal("震荡半径 " + (3.5F + lv) + " 格")))
                    .addSection(new LiziHandbookApi.DetailSection(
                            Component.literal("战技连招说明"),
                            List.of(new ItemStack(Items.NETHERITE_SWORD)),
                            Component.literal("蓄力满 10 Tick 松手向前斩出冲击波并触发地面方块涟漪。"),
                            0xFF6B6B
                    ))
                    .build());
        });
    }
}
```

---

## 6. 数据驱动秘传铭刻配方 (`lizi_enchantments:inscription`)

附属模组与整合包**无需编写任何 Java 代码**，只需在数据包 `data/<namespace>/recipe/inscription/<name>.json` 中放置符合下方规范的 JSON 配方，即可自动接入：
1. **秘传铭刻台（生存模式「铭刻」与「升阶」页签）**；
2. **《栗子的附魔典》详情页「秘传铭刻配方」触媒展示卡片**（自动经由客户端 `RecipeManager` 同步渲染）。

### 6.1 JSON 结构示例

```json
{
  "type": "lizi_enchantments:inscription",
  "enchantment": "lizi_battle_expansion:shockwave_slash",
  "treasure": true,
  "materials": [
    { "item": "minecraft:iron_sword", "count": 1 },
    { "tag": "c:gems/amethyst", "count": 4 }
  ],
  "xp_cost": 10
}
```

### 6.2 字段规范

| 字段 | 类型 | 必填 | 默认值 | 说明 |
| :--- | :--- | :---: | :---: | :--- |
| `type` | `string` | 是 | — | 固定为 `"lizi_enchantments:inscription"` |
| `enchantment` | `ResourceLocation` | 是 | — | 目标附魔的注册 ID（须存在于 `minecraft:enchantment` 注册表） |
| `treasure` | `boolean` | 否 | `false` | `true` 消耗 `lizi_enchantments:treasure_scroll`（珍宝密卷），`false` 消耗 `lizi_enchantments:common_scroll`（普通密卷）；同时影响升阶与剥离的宝藏级判定 |
| `materials` | `SizedIngredient[]` | 否 | `[]` | 最多 **2** 项特性材料，采用 NeoForge 1.21.1 扁平 `SizedIngredient` 格式（支持 `item` / `tag` + `count`），槽位匹配支持无序摆放 |
| `xp_cost` | `int` (`>= 0`) | 否 | `5` | 「铭刻」觉醒 I 级附魔时消耗的经验等级 |

> **说明**：若某条附魔（如原版或其他模组附魔）未提供 `lizi_enchantments:inscription` 配方，在铭刻台「升阶」页签中会自动回退为仅消耗对应密卷 + 青金石 + 经验等级，且不影响「终极灌注」与「剥离」功能。

### 6.3 铭刻黑名单标签与第三方兜底规则

统一配方解析器（`InscriptionRecipeResolver`）在双端严格按以下优先级裁决某条附魔是否可铭刻及所需触媒：

1. **黑名单拦截 (`#lizi_enchantments:inscription_blacklist`)**：
   - 标签路径：`data/lizi_enchantments/tags/enchantment/inscription_blacklist.json`（默认包含 `#minecraft:curse`）。
   - 凡命中 `#minecraft:curse` 或 `#lizi_enchantments:inscription_blacklist` 的附魔一律禁止在铭刻台「铭刻」与「附魔典配方卡」中出现，整合包或附属模组可通过 `"replace": false` 追加屏蔽任意强力/机制附魔。
2. **显式 JSON 配方优先**：
   - 本体已内置全部 27 个本体附魔与 40 个原版 1.21.1 非诅咒附魔（含重锤 `density`/`breach`/`wind_burst`）配方；
   - 若配置文件 `inscription_table.allowVanillaInscription = false`（默认 `true`），则隐藏并拒绝全部 `minecraft:` 原版铭刻配方（不影响「升阶」与「终极灌注」）。
3. **第三方模组动态兜底（默认关闭）**：
   - 当 `inscription_table.enableFallbackForOtherMods = true`（默认 `false`）且某条附魔**无显式 JSON 配方**、命名空间既非 `minecraft` 也非 `lizi_*`、且未命中黑名单时，自动按以下规则生成兜底配方：
     - **密卷与经验**：命中 `#minecraft:treasure` 或不在 `#minecraft:in_enchanting_table` 中 → 消耗 `珍宝密卷`（`8` 级经验）；否则消耗 `普通密卷`（`5` 级经验）。
     - **大类触媒自动推导**（基于 `ItemStack#supportsEnchantment` 探测）：
       | 装备大类 | 常规密卷触媒 | 珍宝密卷触媒 |
       | :--- | :--- | :--- |
       | 武器类（剑/斧/重锤） | 烈焰粉 × 2 + 铁锭 × 4 | 烈焰粉 × 2 + 钻石 × 1 |
       | 远程类（弓/弩/三叉戟） | 羽毛 × 4 + 铜锭 × 4 | 羽毛 × 4 + 末影珍珠 × 2 |
       | 防具类（盔甲/盾牌） | 紫水晶碎片 × 4 + 铁锭 × 4 | 紫水晶碎片 × 4 + 幻翼膜 × 2 |
       | 工具类（镐/铲/锄/钓竿/剪刀） | 红石粉 × 4 + 金锭 × 2 | 红石粉 × 4 + 钻石 × 1 |
       | 通用 / 未归类 | 紫水晶碎片 × 4 + 绿宝石 × 2 | 紫水晶碎片 × 4 + 钻石 × 1 |
   - **升阶兜底**：当第三方附魔既无显式 JSON 配方且 `enableFallbackForOtherMods = false` 时，「升阶」页签仍自动回退为“仅需密卷 + 青金石 + 经验”。
