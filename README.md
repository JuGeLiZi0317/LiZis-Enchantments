# LiZi's Enchantments（栗子的附魔）

[![Minecraft](https://img.shields.io/badge/Minecraft-1.21.1-62B47A?style=flat-square)](https://www.minecraft.net/)
[![NeoForge](https://img.shields.io/badge/NeoForge-21.1.244-orange?style=flat-square)](https://neoforged.net/)
[![Java](https://img.shields.io/badge/Java-21-blue?style=flat-square)](https://adoptium.net/)
[![License](https://img.shields.io/badge/License-MIT-yellow?style=flat-square)](LICENSE)

面向 **Minecraft 1.21.1 (NeoForge)** 的独立数据驱动附魔模组，包含 **27 个**兼顾实战强度、物理连招与沙盒整活趣味的原创附魔，具备**动态内存标签数据包**、**热重载配置**、**宝藏分级双倍村民定价**以及**完整独立服务端联机安全性**。

---

## 核心特性

- **1.21.1 原生数据驱动与动态获取控制 (`DynamicTagPack`)**
  - 全部附魔定义位于 `data/lizi_enchantments/enchantment/*.json`，不写死原版静态标签文件。
  - 通过内存动态数据包在世界加载或 `/reload` 时，依据 `config/lizi_enchantments-common.toml` 自动生成：
    - `#minecraft:in_enchanting_table`
    - `#minecraft:tradeable`
    - `#minecraft:on_random_loot`
    - `#minecraft:treasure`（所有已启用且移出附魔台的宝藏附魔自动同步至原版宝藏标签，触发图书管理员双倍定价）
  - 额外提供 `allowFishingOnly` 钓鱼宝藏兜底 GLM，支持“箱子不出、仅钓鱼可获取”的精细配置。
- **精细分附魔配置与全局准 Boss 保护**
  - 每个附魔均拥有独立总开关 `enabled`、获取途径开关与专属数值平衡参数，支持游戏内配置界面或改完 TOML 后 `/reload` 即时生效。
  - 提供全局准 Boss 名单 `general.globalBossLikeEntities`（默认包含 `minecraft:warden` 与 `minecraft:elder_guardian`），与 `#c:bosses` 合并判定，防止默认设置下秒杀或无伤硬控高阶生物。
- **完全适配多人联机与独立服务端**
  - 物理动量、方块涟漪动效、剑气拖影、3D 生物捕获物品模型等渲染与客户端逻辑均严格隔离于 `Dist.CLIENT`，并通过 1.21.1 `CustomPacketPayload` + `StreamCodec` 进行服务端权威同步。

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
| **万象投射** | Payload Shot (`payload_shot`) | I | 弓 / 弩 | 宝藏级 | 潜行右键将怪物抓捕为 3D 预览生物物品 `captured_mob`，置于副手配合弓/弩发射生物或方块（TNT/铁砧/岩浆块/冰块/蜘蛛网等）；方块命中实体有伤害上限并在撞击后碎裂消耗 |
| **离间计** | Discord (`discord`) | III | 弓 / 弩 | 附魔台 | 大幅降低箭矢自身伤害，挑唆命中怪物与最近同行互相锁仇内讧，击败当前对手后自动续接下一只 |
| **强制蹦迪** | Boogie (`boogie`) | III | 弓 / 弩 | 附魔台 | 大幅降低箭矢伤害，迫使命中怪物伴随彩色音符粒子与五声音阶节拍原地旋转蹦跳，完全无法锁敌并立刻打断苦力怕自爆 |

### 3. 近战与飞剑武学（7 个）

| 中文名 | 英文名 / 注册 ID | 最高等级 | 适用装备 | 获取分级 | 核心机制与互斥 |
| :--- | :--- | :---: | :--- | :---: | :--- |
| **投掷之刃** | Blade Throw (`blade_throw`) | III | 剑 | 附魔台 | 长按右键蓄力掷出旋转飞剑，命中触发锋利/火焰附加等剑身附魔与耐久结算并自动飞回；与 `剑阵`、`剑仙诀` 互斥 |
| **剑阵** | Sword Array (`sword_array`) | III | 剑 | 宝藏级 | 长按右键脱手部署远程剑阵并分裂多把带剑纹理主题色拖影的虚影穿梭斩敌，结束时触发两段式「万剑归一」螺旋合剑飞回；潜行空手右键可主动召回；与 `投掷之刃`、`剑仙诀` 互斥 |
| **剑仙诀** | Sword Immortal (`sword_immortal`) | III | 剑 | 宝藏级 | 长按右键在玩家后脑勺后方凝聚随身竖直扇形剑阵（原剑保留手中不扣除），飞剑依次出鞘弧线穿刺并按次扣除原剑耐久，结束后依次归位再消散；与 `投掷之刃`、`剑阵` 互斥 |
| **斩首** | Beheading (`beheading`) | III | 剑 / 斧 | 附魔台 | 击杀生物或玩家时有几率掉落对应头颅（支持玩家皮肤头颅与配置表扩展模组生物头颅），受抢夺加成 |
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

## 配置与调试

- **配置文件**：`config/lizi_enchantments-common.toml`（也可在游戏主界面/暂停菜单的 **Mods -> LiZi's Enchantments -> Config** 图形化调整）。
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
