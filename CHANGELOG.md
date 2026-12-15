# Changelog / 更新日志

[简体中文](#更新日志-简体中文) | [English](#changelog-english)

---

## 更新日志 (简体中文)

### v1.0.4 (2026-12-15)

#### 新增
- **全新功能方块：秘传铭刻台（`lizi_enchantments:arcane_inscription_table`）**
  - **祭坛实体与悬浮渲染**：内置 5 格持久化方块实体（向下兼容旧存档），台面支持目标物品平滑自转悬浮展示与发光符文环渲染；生存模式支持使用 `紫水晶碎片 + 钻石 + 附魔台 + 黑曜石` 合成。
  - **双模式物理隔离 (`CreativeInscriptionMenu` / `SurvivalInscriptionMenu`)**：创造玩家右键进入创造模式并可在右上角一键切换生存视图预览，生存玩家强制路由至生存模式，服务端入口严格校验权限与容器距离。
  - **创造模式 + 开发者极限测试模式**：
    - 稳定适配优先排序（放入具体装备时适配附魔置顶，单次调级/应用/移除绝不跳行）；
    - 全量多选与底部批量快捷操作条（`批量 [-]`、`批量 [+]`、`批量满级`、`批量祛魔` 与顶栏 `已选 N ✕` 一键清空）；
    - 开发者极限测试开关：一键解锁 `255` 级上限、无视附魔互斥与物品类型限制（支持 `Shift ±10` / `Ctrl ±50` / `Ctrl+Shift` 或右键直达 `255` / `0`）。
  - **生存模式三大页签与双密卷体系**：
    - 新增 **普通密卷（`common_scroll`）** 与 **珍宝密卷（`treasure_scroll`，自带附魔微光）**，支持工作台合成、常见/高阶遗迹宝箱 GLM 掉落以及学徒/大师牧师村民交易。
    - **页签一「铭刻」**：基于自定义数据驱动配方类型 `lizi_enchantments:inscription` 定向觉醒 I 级魔咒，槽位 1~3 提供半透明幽灵材料预览；内置全部 **27 个本体附魔 + 40 个原版 1.21.1 非诅咒附魔**（含重锤 `density`/`breach`/`wind_burst`）共 67 个配方。
    - **页签二「升阶」**：1 中心 + 四周星阵 4 槽无序匹配触媒（密卷 + 青金石 + 特性材料，无配方附魔自动回退为密卷 + 青金石）；放入 **回响碎片 + 青金石块 + 珍宝密卷 + 下界合金锭** 共鸣触发炽金 **「终极灌注」**，一键全附魔满级并彻底回满耐久。
    - **页签三「剥离」**：消耗普通书、经验与少量耐久提取非诅咒附魔至输出槽；装备剩余耐久不足时切换红色警示按钮触发 **「碎器保咒」**（装备碎裂但完整保住附魔书）。
  - **统一配方解析器 (`InscriptionRecipeResolver`) 与第三方兜底**：
    - 新增附魔黑名单标签 `#lizi_enchantments:inscription_blacklist`（默认含 `#minecraft:curse`）与配置项 `allowVanillaInscription` / `enableFallbackForOtherMods`（默认关闭，开启后可为无显式 JSON 配方的第三方模组附魔按装备大类自动生成触媒配方）。
- **零依赖纯 Java 拼音搜索 (`PinyinSearchHelper`)**
  - 基于 Java 原生 `GB2312` 一级汉字表（3,755 字）+ Minecraft/模组高频二级汉字与常见多音字映射，全面支持中文原文、英文 ID、完整拼音与拼音首字母即时检索，同步接入「秘传铭刻台」与《栗子的附魔典》。

#### 改进
- **《栗子的附魔典》体验升级与触媒联动**
  - **全局快捷键随时呼出**：注册可自定义按键 `OPEN_GRIMOIRE_KEY`（默认 `H` 键），无需在手或背包持有书本即可随时开关手册；同时继续支持背包内悬停附魔物品按 `H` 精准跳转，物品 Tooltip 动态统计全部已注册栗子系列附魔总数。
  - **创造模式快捷操作栏**：创造模式下查看附魔详情时，可在推演等级旁一键执行「附魔主手（自动顶替互斥）/ 获取当前等级魔咒书 / 从主手移除」。
  - **秘传铭刻配方小卡**：浏览任意支持铭刻的附魔时，详情页自动读取客户端 `RecipeManager` 并渲染轻量「✦ 秘传铭刻配方」小卡（展示所需密卷、特性材料图标与悬停提示及经验消耗）。
- **契约文档更新**：`docs/API_CONTRACT.md` 补充 `lizi_enchantments:inscription` 数据驱动配方规范、`#lizi_enchantments:inscription_blacklist` 与第三方动态兜底说明。

### v1.0.3 (2026-12-14)

#### 新增
- **内置轻量 Bedrock `1.8.0` 玩家骨骼动画引擎（零外部依赖）与 `LiziAnimationApi`**
  - 无需 GeckoLib 或 playerAnimator，内置客户端 Bedrock `1.8.0` 动画解析、Cross-Fade 动作平滑过渡、热重载（`F3+T`）与网络同步管线。
  - 还原 Blockbench 父子骨骼层级（`controller -> body -> head / right_arm / left_arm`）、双腿平滑覆写、外层皮肤同步、左手主手镜像，以及 `right_item` / `left_item` 手持物品虚拟骨骼。
  - 对外暴露服务端安全公共接口 `com.lizi.enchantments.api.LiziAnimationApi`（`playAnimation` / `stopAnimation`），支持附属模组通过 `assets/<mod_id>/animations/*.animation.json` 跨命名空间共用同一套玩家动画引擎。
- **「剑仙诀 (`sword_immortal`)」与「剑阵 (`sword_array`)」专属玩家动作**
  - 彻底替换这两个附魔原有的原版三叉戟举起动画，实装 5 套专属骨骼动作：
    - 剑仙诀：`animation.sword_immortal_charge`（立剑掐诀蓄势）、`animation.sword_immortal_release`（剑诀开阵绽放）；
    - 剑阵：`animation.sword_array_charge`（引剑蓄锋）、`animation.sword_array_release`（疾剑布阵敕令）、`animation.sword_array_recall`（潜行空手召回）。
  - 补全切快捷栏、丢弃物品、玩家死亡及退出时的动画安全打断与模型姿态归位机制。

### v1.0.2 (2026-12-14)

#### 新增
- **非破坏性公共 API 层与本地 Maven 发布（`com.lizi.enchantments:lizi_enchantments`）**
  - **通用 / 服务端安全 API（`com.lizi.enchantments.api`）**：`LiziEnchantmentApi`（动态标签与掉落途径接入）、`LiziChargeableApi`（蓄力武器 Mixin 扩展点）、`LiziCombatApi`（Boss 保护名单、友伤过滤、安全传送与寻踪转向）、`LiziEffectApi`（地面震荡涟漪网络发包）。
  - **客户端扩展 API（`com.lizi.enchantments.api.client`）**：`LiziHandbookApi` 与 `LiziGuiRenderApi`，支持附属模组零冲突注册附魔手册专题与词条。
  - 新增 `docs/API_CONTRACT.md` 与 `docs/DESIGN_BASELINE.md`，配置 `withSourcesJar()` 与 `publishToMavenLocal`。

#### 改进
- **《栗子的附魔手册》UI 架构升级与视觉对比度修复**
  - 升级为「**顶部模组专题 (`HandbookModule`) + 左侧装备分类 (`HandbookCategory`) + 右侧可滚动详情与拓展卡片 (`DetailSection`)**」三层布局，支持多专题 `<` / `>` 横向翻页与实时交集筛选，并为万象投射挂载分类弹药说明卡片。
  - 修复二次背景遮罩覆盖与着色状态未复位导致的文字/图标发暗问题，统一高对比三阶文字色阶。

### v1.0.1 (2026-12-13)

#### 新增
- **《栗子的附魔手册》（`lizi_enchantments:enchantment_guide`）**
  - **魔导书物品与合成**：可在创造栏「工具与实用物品」获取，也支持使用 `书 + 青金石` 无序合成；采用自定义 2D 星辉矢量微光渲染管线与展开动效。
  - **动态数值推演与装备展示**：点击右页 `I / II / III...` 等级按钮，实时读取当前配置文件（`config/lizi_enchantments-common.toml`）计算对应等级的飞剑数量、范围、概率、无敌帧缩减与伤害上限等真实参数，并在展示区呈现适用装备与特性徽章。
  - **双向快捷筛选与直达配置**：支持实时搜索、**「主手」** 一键过滤（手持任意装备打开手册，即可快速筛选该装备可用的全部附魔）、实时获取途径状态条（附魔台 / 村民 / 宝箱钓鱼）、右上角 `⚙配置` 一键直达配置页，以及底部互斥附魔胶囊点击跳转。
  - **背包悬停 `[H]` 一键直达**：在背包、附魔台或铁砧中鼠标悬停任意本模组附魔书或附魔装备按 `H`，直接弹出魔导书并精准跳到对应词条。

#### 改进
- **开放 `万象投射 (payload_shot)` 与 `天降震荡 (seismic_slam)` 可配置随等级放宽的伤害上限**
  - `payload_shot` 新增：`velocityBonusPerLevel`（默认 `0.20`）、`damageBonusPerLevel`（默认 `0.25`）、`maxDamageBonusPerLevel`（默认 `0.25`，`I / II / III` 级对应方块上限 `20 / 25 / 30`、物品上限 `30 / 37.5 / 45`；设为 `0.0` 即恢复全等级固定封顶）。
  - `seismic_slam` 新增：`maxDamageBonusPerLevel`（默认 `0.25`，`I / II / III` 级对应上限 `30 / 37.5 / 45`；设为 `0.0` 即恢复固定封顶）。

### v1.0.0
- 首个正式版本发布：包含 27 个数据驱动附魔、动态标签数据包、万象投射全物品扩展、可选通用机械（Mekanism）核素球联动与三配置文件游戏内配置中心。

---

## Changelog (English)

### v1.0.4 (2026-12-15)

#### Added
- **New Functional Block: Arcane Inscription Table (`lizi_enchantments:arcane_inscription_table`)**
  - **Altar BlockEntity & Floating Renderer**: 5-slot persistent BlockEntity (backward-compatible with legacy 4-slot saves) featuring a rotating floating target item renderer and glowing rune ring; craftable in Survival via `Amethyst Shard + Diamonds + Enchanting Table + Obsidian`.
  - **Physically Isolated Dual Modes (`CreativeInscriptionMenu` / `SurvivalInscriptionMenu`)**: Creative players open the Creative Omni-Enchanting UI (with a top-right Survival preview toggle), while Survival players are strictly routed to the Survival UI with full server-side validation.
  - **Creative + Developer Limit-Break Mode**:
    - Stable compatibility-first sorting (compatible enchantments stay pinned at the top without rows jumping when applying/editing levels);
    - Full multi-select checkboxes across all enchantments with a bottom Batch Action Bar (`B[-]`, `B[+]`, `B-Max`, `B-Del`) and header selection clear pill (`Sel N ✕`);
    - Developer Mode toggle unlocking Lv.255 cap, ignoring conflicts and item type restrictions (`Shift ±10`, `Ctrl ±50`, `Ctrl+Shift` or Right-Click for `255` / `0`).
  - **Three-Tab Survival Mode & Dual Scroll Progression**:
    - Added **Common Scroll (`common_scroll`)** and **Treasure Scroll (`treasure_scroll`, foil-glinted)** obtainable via crafting recipes, chest loot GLMs (common & endgame structures), and Apprentice/Master Cleric villager trades.
    - **Inscribe Tab**: Awakens Lv.I enchantments via data-driven `lizi_enchantments:inscription` recipes with translucent ghost previews in catalyst slots; ships with **67 built-in recipes** covering all 27 mod enchantments and all 40 non-curse vanilla 1.21.1 enchantments (including Mace `density`, `breach`, `wind_burst`).
    - **Upgrade Tab**: 1 center + 4 surrounding star-array slots with unordered catalyst matching (Scroll + Lapis + recipe materials, falling back to Scroll + Lapis for non-recipe enchantments); placing `Echo Shard + Lapis Block + Treasure Scroll + Netherite Ingot` resonates for golden **Ultimate Infusion** (maxes all enchantments & fully restores durability).
    - **Strip Tab**: Extracts non-curse enchantments (`#minecraft:curse` excluded) into Enchanted Books using a plain Book, XP, and minor durability loss; low-durability gear triggers red-warning **Shatter & Preserve** (breaks the item while safely preserving the extracted book).
  - **Unified `InscriptionRecipeResolver` & Third-Party Fallback**:
    - Added `#lizi_enchantments:inscription_blacklist` tag (defaults to `#minecraft:curse`) and config toggles `allowVanillaInscription` / `enableFallbackForOtherMods` (opt-in dynamic catalyst generation for third-party mod enchantments without explicit JSON recipes).
- **Zero-Dependency Pure Java Pinyin Search (`PinyinSearchHelper`)**
  - Built on native Java `GB2312` Level-1 Hanzi tables (3,755 chars) plus Minecraft/mod Level-2 Hanzi & polyphonic overrides; supports Chinese text, English IDs, full Pinyin, and Pinyin initials in both the Arcane Inscription Table and the Enchantment Grimoire.

#### Improved
- **Enchantment Grimoire Upgrades & Recipe Integration**
  - **Global Hotkey (`OPEN_GRIMOIRE_KEY`, default `H`)**: Open/close the Grimoire anywhere without holding or carrying the guide book item; retains container hover-jump and dynamically displays the total registered LiZi series enchantment count in the item tooltip.
  - **Creative Quick Action Bar**: Creative players can apply the previewed enchantment level to their mainhand item (auto-replacing conflicts), give themselves the Enchanted Book, or remove it directly inside the Grimoire.
  - **Inscription Recipe Card**: Automatically reads the client `RecipeManager` via `InscriptionRecipeResolver` to display a compact Arcane Inscription Recipe card with scroll/catalyst icons, tooltips, and XP cost.
- **API Contract Docs**: Extended `docs/API_CONTRACT.md` with Section 6 documenting `lizi_enchantments:inscription` JSON recipes, `#lizi_enchantments:inscription_blacklist`, and third-party fallback rules.

### v1.0.3 (2026-12-14)

#### Added
- **Built-in Lightweight Bedrock `1.8.0` Player Skeletal Animation Engine (Zero Dependencies) & `LiziAnimationApi`**
  - Zero dependency on GeckoLib or playerAnimator: built-in client Bedrock `1.8.0` animation parser, smooth Cross-Fade transitions, `F3+T` resource hot-reload, and S2C synchronization pipeline.
  - Reproduces Blockbench parent-child bone hierarchy (`controller -> body -> head / right_arm / left_arm`), weighted leg overrides, outer skin layer sync, left-handed main-arm mirroring, and virtual held-item bones (`right_item` / `left_item`).
  - Exposes server-safe public API `com.lizi.enchantments.api.LiziAnimationApi` (`playAnimation` / `stopAnimation`), enabling addons to share the player animation engine across namespaces via `assets/<mod_id>/animations/*.animation.json`.
- **Custom Player Animations for `Sword Immortal (sword_immortal)` and `Sword Array (sword_array)`**
  - Replaces the vanilla trident-raise pose on both enchantments with 5 dedicated skeletal animations:
    - `Sword Immortal`: `animation.sword_immortal_charge` (upright blade & sword-seal channeling) and `animation.sword_immortal_release` (expansive sword-halo release);
    - `Sword Array`: `animation.sword_array_charge` (side-drawn blade windup), `animation.sword_array_release` (forward sword-array command thrust), and `animation.sword_array_recall` (sneak empty-handed recall gesture).
  - Added safe charge-interruption cleanup and `PlayerModel` pose reset safeguards across hotbar switching, item dropping, player death, and logout.

### v1.0.2 (2026-12-14)

#### Added
- **Non-Breaking Public API Layer & Local Maven Publishing (`com.lizi.enchantments:lizi_enchantments`)**
  - **Common / Server-Safe APIs (`com.lizi.enchantments.api`)**: `LiziEnchantmentApi` (dynamic tags & loot integration), `LiziChargeableApi` (chargeable item Mixin extension), `LiziCombatApi` (shared Boss protection, friendly-fire checks, safe teleport, and homing steering), and `LiziEffectApi` (ground ripple VFX packets).
  - **Client-Only APIs (`com.lizi.enchantments.api.client`)**: `LiziHandbookApi` and `LiziGuiRenderApi`, allowing addons to register custom grimoire modules and entries cleanly.
  - Added `docs/API_CONTRACT.md` and `docs/DESIGN_BASELINE.md`, plus `withSourcesJar()` and `publishToMavenLocal` support.

#### Improved
- **Arcane Grimoire UI Architecture Upgrade & Contrast Fix**
  - Rebuilt into a three-tier layout: **Top Module Tabs (`HandbookModule`) + Left Category Filter (`HandbookCategory`) + Right Scrollable Detail & Extension Cards (`DetailSection`)**, supporting `<` / `>` horizontal tab paging, intersection filtering, and dedicated `Payload Shot` ammo cards.
  - Fixed dark/dim rendering caused by a secondary background overlay and unreset shader colors, establishing a crisp high-contrast 3-tier typography palette.

### v1.0.1 (2026-12-13)

#### Added
- **LiZi's Enchantment Grimoire (`lizi_enchantments:enchantment_guide`)**
  - **Guide Item & Recipe**: Available in the Tools & Utilities creative tab or via shapeless crafting (`Book + Lapis Lazuli`), rendered with a custom 2D arcane glow pipeline and opening transitions.
  - **Live Level-Scaling Stat Preview & Gear Showcase**: Click `I / II / III...` level buttons on the right page to compute live stats directly from `config/lizi_enchantments-common.toml` (blade counts, radii, chances, i-frame reduction, damage caps, etc.), alongside compatible gear icons and mechanic badges.
  - **Filtering & Quick Navigation**: Real-time search, **Hand** one-click mainhand compatibility filter, live obtainability status pills (Enchanting Table / Villager Trade / Loot & Fishing), `⚙Config` shortcut button, and clickable mutually exclusive enchantment pills.
  - **Inventory Hover `[H]` Shortcut**: Press `H` while hovering any mod enchanted book or enchanted gear in inventories, enchanting tables, or anvils to open the Grimoire directly to that entry.

#### Improved
- **Configurable Level-Scaling Damage Caps for `Payload Shot` and `Seismic Slam`**
  - `payload_shot`: added `velocityBonusPerLevel` (default `0.20`), `damageBonusPerLevel` (default `0.25`), and `maxDamageBonusPerLevel` (default `0.25`; levels `I / II / III` scale block caps to `20 / 25 / 30` and item caps to `30 / 37.5 / 45`; set `0.0` for a flat cap).
  - `seismic_slam`: added `maxDamageBonusPerLevel` (default `0.25`; levels `I / II / III` scale damage caps to `30 / 37.5 / 45`; set `0.0` for a flat cap).

### v1.0.0
- Initial release: 27 data-driven enchantments, dynamic server tag pack, full-item Payload Shot expansion, optional Mekanism pellet integration, and a three-file in-game configuration hub.
