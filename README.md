# LiZi's Enchantments（栗子的附魔）

[![Minecraft](https://img.shields.io/badge/Minecraft-1.21.1-62B47A?style=flat-square)](https://www.minecraft.net/)
[![NeoForge](https://img.shields.io/badge/NeoForge-21.1.244-orange?style=flat-square)](https://neoforged.net/)
[![Java](https://img.shields.io/badge/Java-21-blue?style=flat-square)](https://adoptium.net/)
[![License](https://img.shields.io/badge/License-MIT-yellow?style=flat-square)](LICENSE)

面向 **Minecraft 1.21.1 (NeoForge)** 的独立数据驱动附魔模组，包含 **27 个**兼顾实战强度、物理连招与沙盒整活趣味的原创附魔，并配套 **《栗子的附魔典》**、**「秘传铭刻台」双模式附魔工作站**、**动态内存标签数据包**、**零依赖 Bedrock `1.8.0` 玩家骨骼动画引擎**与**完整独立服务端联机安全性**。

---

## 核心特性

- **《栗子的附魔典》（`lizi_enchantments:enchantment_guide`）**
  - 全局自定义快捷键（默认 **`H` 键**）随时开关，无需背包持有书本；在容器内悬停附魔书或附魔装备按 `H` 可精准跳至对应词条。
  - 支持 **零依赖中文拼音搜索（全拼 + 首字母）**、装备分类交集筛选、「主手可用」一键过滤、实时配置数值推演、**秘传铭刻配方小卡**与创造模式快捷附魔操作栏。
- **秘传铭刻台（`lizi_enchantments:arcane_inscription_table`）与双密卷体系**
  - **生存模式三大页签**：
    - **铭刻**：基于数据驱动 `lizi_enchantments:inscription` 配方（内置 27 个本体 + 40 个原版 1.21.1 非诅咒附魔共 67 个配方）定向觉醒 I 级魔咒，槽位自带幽灵材料预览；
    - **升阶**：1 中心 + 四周 4 槽星阵无序投入触媒提升单条魔咒，放入 `回响碎片 + 青金石块 + 珍宝密卷 + 下界合金锭` 可触发炽金 **「终极灌注」**（全附魔满阶 + 耐久回满）；
    - **剥离**：轻度有损提取非诅咒附魔为附魔书，剩余耐久不足时触发 **「碎器保咒」** 警示并完整保留附魔书。
  - **双密卷获取**：新增 **普通密卷** 与 **珍宝密卷**，支持工作台合成、遗迹宝箱战利品（GLM）与学徒/大师牧师交易；提供 `#lizi_enchantments:inscription_blacklist` 黑名单标签与可选第三方模组动态兜底。
  - **创造 + 开发者极限测试模式**：稳定适配优先排序（调级不跳行）、全量多选与底部批量操作条、以及一键解锁 `255` 级上限/无视互斥/无视物品类型的开发者模式。
- **内置零依赖玩家骨骼动画引擎与公共 API 生态**
  - 内置轻量 Bedrock `1.8.0` 玩家骨骼动画引擎（无需 GeckoLib 或 playerAnimator），为 `剑仙诀` 与 `剑阵` 提供 5 套专属施法动作。
  - 提供非破坏性公共 API 层（`LiziEnchantmentApi`、`LiziChargeableApi`、`LiziCombatApi`、`LiziEffectApi`、`LiziAnimationApi`、`LiziHandbookApi`、`LiziGuiRenderApi`）及数据驱动配方契约，详见 [`docs/API_CONTRACT.md`](docs/API_CONTRACT.md)。
- **1.21.1 原生数据驱动与动态获取控制 (`DynamicTagPack`)**
  - 全部附魔定义位于 `data/lizi_enchantments/enchantment/*.json`，不写死原版静态标签文件。
  - 通过内存动态数据包在世界加载或 `/reload` 时，依据 `config/lizi_enchantments-common.toml` 自动生成：
    - `#minecraft:in_enchanting_table`
    - `#minecraft:tradeable`
    - `#minecraft:on_random_loot`
    - `#minecraft:treasure`（所有已启用且移出附魔台的宝藏附魔自动同步至原版宝藏标签，触发图书管理员双倍定价）
  - 额外提供 `allowFishingOnly` 钓鱼宝藏兜底 GLM，支持“箱子不出、仅钓鱼可获取”的精细配置。
- **精细分附魔配置、独立联动与客户端视听设置**
  - 采用 **三配置文件物理拆分**：`config/lizi_enchantments-common.toml`（本体）、`config/lizi_enchantments-compat.toml`（联动）、`config/lizi_enchantments-client.toml`（客户端视听舒适度）。
  - 游戏内配置中心提供分类筛选、搜索、一键预设、联动安装状态识别，以及全部配置项与描述的完整中英文悬停提示（修改启用或产出开关后世界内执行 `/reload` 即时生效）。
  - 提供全局准 Boss 名单 `general.globalBossLikeEntities`（默认包含 `minecraft:warden` 与 `minecraft:elder_guardian`），与 `#c:bosses` 合并判定，防止默认设置下秒杀或无伤硬控高阶生物。
- **完全适配多人联机与独立服务端**
  - 物理动量、方块涟漪动效、剑气拖影、3D 生物捕获物品模型、铭刻台悬浮渲染与骨骼动画等客户端逻辑均严格隔离于 `Dist.CLIENT`，并通过 1.21.1 `CustomPacketPayload` + `StreamCodec` 进行服务端权威同步。

---

## 实机演示 (Showcase)

| 剑仙诀 (`sword_immortal`) | 剑阵 (`sword_array`) |
| :---: | :---: |
| <img src="demo/剑仙诀.gif" width="400" alt="剑仙诀演示" /> | <img src="demo/剑阵.gif" width="400" alt="剑阵演示" /> |
| 随身背后扇形剑阵，幻影剑依次出鞘穿刺后归位消散 | 脱手展开自动索敌剑阵，触发「万剑归一」合剑飞回 |

| 万象投射 (`payload_shot`) | 通用机械联动 · 反物质/核素球 |
| :---: | :---: |
| <img src="demo/万象投掷.gif" width="400" alt="万象投射演示" /> | <img src="demo/mek联动.gif" width="400" alt="通用机械联动演示" /> |
| 弓弩发射副手方块、抓捕生物、刷怪蛋与各类交互物品 | 钚球/钋球/反物质球专属物理与四段式电影级湮灭演出 |

| 怪物保龄球 (`home_run`) | 强制蹦迪 (`boogie`) |
| :---: | :---: |
| <img src="demo/保龄球.gif" width="400" alt="怪物保龄球演示" /> | <img src="demo/强制蹦迪.gif" width="400" alt="强制蹦迪演示" /> |
| 满蓄力击飞怪物触发连锁保龄球撞击与撞墙重伤 | 迫使怪物伴随彩色音符与五声音阶节拍旋转蹦跳停火 |

> 更多实机录制 GIF（包含 `投掷之刃`、`镐击`、`打地鼠`、`缴械`）请查看仓库目录 [`demo/`](demo/)。

---

## 附魔一览（共 27 个）

> 获取分级中：**宝藏级** 表示默认 `allowEnchantingTable = false`（通过宝箱战利品、钓鱼或双倍价村民交易获取，可在配置中随时改回）；其余默认可通过附魔台、交易与战利品获取。

### 1. 工具与采集（3 个）

| 中文名 | 英文名 / 注册 ID | 最高等级 | 适用装备 | 获取分级 | 核心机制与互斥 |
| :--- | :--- | :---: | :--- | :---: | :--- |
| **自动冶炼** | Auto Smelt (`auto_smelt`) | I | 挖掘工具 | 附魔台 | 挖掘方块直接按熔炉配方冶炼掉落物，保留时运加成并掉落熔炉经验；与 `精准采集` 互斥 |
| **镐击** | Pickaxe Throw (`pickaxe_throw`) | III | 镐 | 附魔台 | 长按右键蓄力掷出旋转飞镐，命中实体后伤害并返回；命中方块先按 3x3x3（或配置半径）扩散、再沿飞行方向向前穿孔挖掘，完整兼容时运/精准采集/自动冶炼 |
| **打地鼠** | Bury Bonk (`bury_bonk`) | III | 铲 | 附魔台 | 满蓄力敲击站在泥土/沙子/雪等 `#minecraft:mineable/shovel` 松软地面上的怪物时，将其半截拍入土中定身且免疫窒息，到期或挖空脚下方块后弹出 |

### 2. 远程与箭矢弹道（9 个）

| 中文名 | 英文名 / 注册 ID | 最高等级 | 适用装备 | 获取分级 | 核心机制与互斥 |
| :--- | :--- | :---: | :--- | :---: | :--- |
| **失重箭** | Weightless (`weightless`) | I | 弓 / 弩 | 宝藏级 | 箭矢在一段时间内不受重力直线飞行，超时或落地后恢复重力；与 `移形换影` 互斥，可与 `寻踪箭`、`弹跳箭` 共存 |
| **寻踪箭** | Homing (`homing`) | III | 弓 / 弩 | 宝藏级 | 箭矢在前方锥形视野内自动索敌并平滑弯道追踪（排除友军与驯服宠物）；支持联动 `万象投射` |
| **破隙** | Rapid Breach (`rapid_breach`) | V | 弓 / 弩 | 宝藏级 | 每级缩短目标受击无敌帧窗口（5 级共缩短 10 Tick），解决多重齐射弹空问题，且不破坏火焰/中毒跳伤间隔 |
| **弹跳箭** | Ricochet (`ricochet`) | IV | 弓 / 弩 | 附魔台 | 箭矢命中方块按法线反射弹跳 2~5 次，每次累计增伤并在锥形视野内微吸转向无遮挡目标；与 `移形换影` 互斥，可与 `失重箭` 共存 |
| **奇点漩涡** | Gravity Well (`gravity_well`) | III | 弓 / 弩 | 附魔台 | 箭矢最终命中生物或结束弹跳后生成虚空奇点，将周围敌怪平滑聚拢成团（默认每名玩家最多同时存在 2 个） |
| **移形换影** | Transposition (`transposition`) | III | 弓 / 弩 | 附魔台 | 箭矢造成有效伤害后与范围内目标互换位置，仅重置发射者摔落高度并带防卡墙校验；与 `失重箭`、`弹跳箭` 互斥 |
| **万象投射** | Payload Shot (`payload_shot`) | I | 弓 / 弩 | 宝藏级 | 潜行右键抓捕怪物为 3D 预览 `captured_mob`，置于副手配合弓/弩发射生物、方块（龙蛋孤品防毁/海绵吸水/TNT/铁砧/火把/冰块等）、**刷怪蛋**（落点生成生物）、**终局奇物**（下界之星/回响碎片音爆/重核心落差粉碎/海洋之心/附魔金苹果/末地水晶/凋灵头）及**全右键交互物品**（各类桶返还空桶/骨粉/打火石/剪刀/紫颂果/船抓怪/矿车/山羊角/钟/食物喂食/三叉戟/重锤/火药殉爆等） |
| **离间计** | Discord (`discord`) | III | 弓 / 弩 | 附魔台 | 大幅降低箭矢自身伤害，挑唆命中怪物与最近同行互相锁仇内讧，击败当前对手后自动续接下一只 |
| **强制蹦迪** | Boogie (`boogie`) | III | 弓 / 弩 | 附魔台 | 大幅降低箭矢伤害，迫使命中怪物伴随彩色音符粒子与五声音阶节拍原地旋转蹦跳，完全无法锁敌并立刻打断苦力怕自爆 |

### 3. 近战与飞剑武学（7 个）

| 中文名 | 英文名 / 注册 ID | 最高等级 | 适用装备 | 获取分级 | 核心机制与互斥 |
| :--- | :--- | :---: | :--- | :---: | :--- |
| **投掷之刃** | Blade Throw (`blade_throw`) | III | 剑 | 附魔台 | 长按右键蓄力掷出旋转飞剑，命中触发锋利/火焰附加等剑身附魔与耐久结算并自动飞回；与 `剑阵`、`剑仙诀` 互斥 |
| **剑阵** | Sword Array (`sword_array`) | III | 剑 | 宝藏级 | 长按右键脱手部署远程剑阵并分裂多把带剑纹理主题色拖影的虚影穿梭斩敌，结束时触发两段式「万剑归一」螺旋合剑飞回；潜行空手右键可主动召回；与 `投掷之刃`、`剑仙诀` 互斥 |
| **剑仙诀** | Sword Immortal (`sword_immortal`) | III | 剑 | 宝藏级 | 长按右键在玩家后脑勺后方凝聚随身竖直扇形剑阵（原剑保留手中不扣除），飞剑依次出鞘弧线穿刺并按次扣除原剑耐久，结束后依次归位再消散；与 `投掷之刃`、`剑阵` 互斥 |
| **斩首** | Beheading (`beheading`) | III | 剑 / 斧 | 宝藏级（仅村民交易） | 击杀生物或玩家时有几率掉落对应头颅（支持玩家皮肤头颅与配置表扩展模组生物头颅），受抢夺加成；默认仅通过双倍定价村民交易获取 |
| **破甲** | Armor Piercing (`armor_piercing`) | IV | 剑 / 斧 / 弓 / 弩 | 附魔台 | 在单次伤害管线内按比例返还被护甲减免的伤害（无视护甲），最高默认 85% |
| **斩杀** | Execution (`execution`) | III | 剑 / 斧 / 弓 / 弩 | 宝藏级 | 伤害结算后若目标剩余生命值低于阈值则直接处决，保留完整击杀归属、经验与掉落 |
| **怪物保龄球** | Home Run (`home_run`) | III | 剑 / 斧 | 附魔台 | 满蓄力近战挥砍将目标高速击飞，沿途撞飞其他怪物触发连锁保龄球撞击，高速撞墙触发额外重伤 |

### 4. 防具与身法（6 个）

| 中文名 | 英文名 / 注册 ID | 最高等级 | 适用装备 | 获取分级 | 核心机制与互斥 |
| :--- | :--- | :---: | :--- | :---: | :--- |
| **木头人** | Medusa Gaze (`medusa_gaze`) | III | 头盔 | 宝藏级 | 潜行并正眼直视前方无遮挡敌人时将其短暂石化定格，锁死姿态、攻击与苦力怕引信，移开视线或松开潜行 0.3 秒后自动恢复 |
| **熔岩行者** | Lava Walker (`lava_walker`) | II | 靴子 | 附魔台 | 行走时将周围静止岩浆源临时凝结为 4 阶段 `裂纹岩浆块`，并免疫炙热地面伤害；与 `冰霜行者`、`深海探索者` 互斥 |
| **天降震荡** | Seismic Slam (`seismic_slam`) | III | 靴子 | 附魔台 | 从高处潜行落地时减免自身摔伤，释放环形地面震荡波伤害击飞敌怪，并在客户端呈现出同心圆地面方块弹起涟漪（纯视觉不破坏地形）；可与 `弹簧靴` 共存 |
| **弹簧靴** | Slime Bounce (`slime_bounce`) | III | 靴子 | 附魔台 | 非潜行状态落地时免除摔伤并弹性起跳，参考匠魂 2 史莱姆靴机制接管客户端真实水平动量与空中滑翔转向，支持高速连跳跑图；可与 `天降震荡` 共存 |
| **完美弹反** | Parry (`parry`) | III | 盾牌 | 附魔台 | 在举盾前摇结束后的精准窗口内格挡受击：免疫盾牌耐久损耗，近战格挡击退/眩晕并反弹伤害，远程格挡加速反弹箭矢、火球与潜影贝子弹 |
| **立体机动钓竿** | Grappling (`grappling`) | III | 钓鱼竿 | 附魔台 | 抛钩初速提升并可锚定实心方块或生物，收杆时高速牵引玩家飞向锚点并附带短暂落地免摔伤保护（不影响常规水下钓鱼，且兼容 `缴械`） |

### 5. 特殊工具与控场（2 个）

| 中文名 | 英文名 / 注册 ID | 最高等级 | 适用装备 | 获取分级 | 核心机制与互斥 |
| :--- | :--- | :---: | :--- | :---: | :--- |
| **翻江倒海** | Earth Wave (`earth_wave`) | III | 锄 | 附魔台 | 非潜行手持锄头右键释放贴地推进的直线地面波浪，依次拱起地形方块并伤害掀飞沿途敌怪（潜行保留原版耕地功能） |
| **缴械** | Disarm (`disarm`) | III | 剑 / 钓鱼竿 | 宝藏级 | 剑满蓄力挥砍或钓鱼竿勾中生物收杆时有几率打落目标手持武器（怪物武器按比例限制耐久防止无限刷装，且短期内禁止捡回武器） |

---

## 推荐连招示例

- **物理聚怪轰炸流**：`失重箭` + `弹跳箭` + `奇点漩涡` 配合 `万象投射（TNT / 铁砧）`，先绕掩体弹射聚怪，再切换 `立体机动钓竿` + `弹簧靴` + `天降震荡` 空中砸地收割。
- **双剑仙御敌流**：主剑 `剑阵` 脱手展开「万剑归一」控制前排，副手切换 `剑仙诀` 在背后生成随身飞剑扇面护体输出。
- **杂技控场流**：`缴械` 钓竿夺下骷髅长弓并触发立体机动拉近，随后 `打地鼠` 拍入草地、`强制蹦迪` 或 `木头人` 定格自爆苦力怕。

---

## 可选模组联动（零硬依赖）

- **通用机械（Mekanism 1.21.1）**：未安装 Mekanism 时本模组可完全独立运行；安装后自动为「万象投射」解锁三枚终局核素球专属物理机制、官方 `IRadiationManager` 辐射联结与定制程序化 3D 光效几何渲染（**100% 全光影兼容**）：
  - **钚球（`mekanism:pellet_plutonium`）**：切伦科夫青蓝临界闪光 + 官方辐射剂量注入 + 中子链式裂变闪电弧。
  - **钋球（`mekanism:pellet_polonium`）**：极速低重力 α 射线 + 高剂量急性辐射 + 5 秒旋转三叶辐射警示高热衰变领域。
  - **反物质球（`mekanism:pellet_antimatter`）**：
    - **四段式电影级湮灭演出**：向心光丝内吸坍缩（前置 0.25s 真空死寂音效抽空）→ 1~2 帧黑底白影真反色打击帧 → 冷电光青白/深紫球壳 + 3 道扁平冲击波环 + 3 对 180° 严格对称 γ 射线光束 + 延迟低频重击 → 零浓烟洁净电离光尘余波（支持内置慢镜倍率 `visualDurationScale` 与光敏/震屏开关）。
    - **分级抹除与 FE 护甲过载**：支持 `STANDARD / MECHANISM_BREAKER / ABSOLUTE_ERASURE` 三档实体抹除穿透与 NeoForge `EnergyStorage` 科技护甲过载抽能；可选 `STANDARD / DEEP_VAPORIZE / ABSOLUTE` 光滑球形地形气化（最大 24 格半径分帧扩孔 + 炽白切面光晕）及掉落物 100% 质能转化。

---

## 配置与调试

- **三配置文件架构**：
  - 本体配置：`config/lizi_enchantments-common.toml`（通用全局配置 + 秘传铭刻台生存配置 + 27 个附魔独立参数）
  - 联动配置：`config/lizi_enchantments-compat.toml`（第三方模组联动独立配置，按联动模组及物品细分）
  - 客户端配置：`config/lizi_enchantments-client.toml`（反色打击帧、镜头震动/FOV、真空音效抽空、慢镜倍率与切面光晕等纯客户端控制）
- **游戏内配置中心**：在主界面/暂停菜单的 **Mods -> LiZi's Enchantments -> Config** 进入配置中心，分为 **【模组设置】**（附魔分类筛选、搜索、全开/全关、三套获取途径预设、Boss 生效总控、防地形破坏总控与各附魔细化子页）、**【联动设置】**（实时安装状态标识、快捷总开关与各联动模组细化子页）与 **【客户端视觉设置】**，全部配置项、枚举选项与描述均提供完整中英文悬停提示。
- 修改任意附魔的 `enabled`、`allowEnchantingTable`、`allowVillagerTrade`、`allowLootAndFishing` 后，在世界内执行：
  ```mcfunction
  /reload
  ```
  即可热刷新附魔台、村民交易、战利品与 `#minecraft:treasure` 动态标签，无需重启游戏。
- 常用测试命令示例：
  ```mcfunction
  /enchant @s lizi_enchantments:sword_immortal 3
  /enchant @s lizi_enchantments:seismic_slam 3
  /enchant @s lizi_enchantments:parry 3
  ```

---

## 开发与构建

环境要求：**Java 21**、Gradle Wrapper（仓库内置）。

```bash
# 编译并打包模组 JAR（输出位于 build/libs/）
./gradlew build

# 启动开发环境客户端测试
./gradlew runClient

# 启动独立服务端验证无客户端依赖冲突
./gradlew runServer
```

---

## 贡献者 (Contributors)

- **JuGeLiZizzz** — 项目发起、玩法设计、游戏内实机测试与平衡性调优
- **Gemini** — 模组架构实现、代码编写与文档整理

---

## 开源协议

本项目基于 **[MIT License](LICENSE)** 开源协议发布。  
NeoForge ModDevGradle 模板骨架文件保留原有许可声明，详见 [TEMPLATE_LICENSE.txt](TEMPLATE_LICENSE.txt)。
