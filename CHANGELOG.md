# Changelog

## v1.0.3 (2026-12-14)

### 新增
- **内置轻量 Bedrock `1.8.0` 玩家骨骼动画引擎（零外部依赖）与 `LiziAnimationApi`**
  - 无需 GeckoLib 或 playerAnimator，内置客户端 Bedrock `1.8.0` 动画解析、Cross-Fade 动作平滑过渡、热重载（`F3+T`）与网络同步管线。
  - 还原 Blockbench 父子骨骼层级（`controller -> body -> head / right_arm / left_arm`）、双腿平滑覆写、外层皮肤同步、左手主手镜像，以及 `right_item` / `left_item` 手持物品虚拟骨骼。
  - 对外暴露服务端安全公共接口 `com.lizi.enchantments.api.LiziAnimationApi`（`playAnimation` / `stopAnimation`），支持附属模组通过 `assets/<mod_id>/animations/*.animation.json` 跨命名空间共用同一套玩家动画引擎。
- **「剑仙诀 (`sword_immortal`)」与「剑阵 (`sword_array`)」专属玩家动作**
  - 彻底替换这两个附魔原有的原版三叉戟举起动画，实装 5 套专属骨骼动作：
    - 剑仙诀：`animation.sword_immortal_charge`（立剑掐诀蓄势）、`animation.sword_immortal_release`（剑诀开阵绽放）；
    - 剑阵：`animation.sword_array_charge`（引剑蓄锋）、`animation.sword_array_release`（疾剑布阵敕令）、`animation.sword_array_recall`（潜行空手召回）。
  - 补全切快捷栏、丢弃物品、玩家死亡及退出时的动画安全打断与模型姿态归位机制。

## v1.0.2 (2026-12-14)

### 新增
- **非破坏性公共 API 层与本地 Maven 发布（`com.lizi.enchantments:lizi_enchantments`）**
  - **通用 / 服务端安全 API（`com.lizi.enchantments.api`）**：`LiziEnchantmentApi`（动态标签与掉落途径接入）、`LiziChargeableApi`（蓄力武器 Mixin 扩展点）、`LiziCombatApi`（Boss 保护名单、友伤过滤、安全传送与寻踪转向）、`LiziEffectApi`（地面震荡涟漪网络发包）。
  - **客户端扩展 API（`com.lizi.enchantments.api.client`）**：`LiziHandbookApi` 与 `LiziGuiRenderApi`，支持附属模组零冲突注册附魔手册专题与词条。
  - 新增 `docs/API_CONTRACT.md` 与 `docs/DESIGN_BASELINE.md`，配置 `withSourcesJar()` 与 `publishToMavenLocal`。

### 改进
- **《栗子的附魔手册》UI 架构升级与视觉对比度修复**
  - 升级为「**顶部模组专题 (`HandbookModule`) + 左侧装备分类 (`HandbookCategory`) + 右侧可滚动详情与拓展卡片 (`DetailSection`)**」三层布局，支持多专题 `<` / `>` 横向翻页与实时交集筛选，并为万象投射挂载分类弹药说明卡片。
  - 修复二次背景遮罩覆盖与着色状态未复位导致的文字/图标发暗问题，统一高对比三阶文字色阶。

## v1.0.1 (2026-12-13)

### 新增
- **《栗子的附魔手册》（`lizi_enchantments:enchantment_guide`）**
  - **魔导书物品与合成**：可在创造栏「工具与实用物品」获取，也支持使用 `书 + 青金石` 无序合成；采用自定义 2D 星辉矢量微光渲染管线与展开动效。
  - **微型实时演武场与动态数值推演**：
    - 为剑仙诀、剑阵、弹跳箭、奇点漩涡、寻踪箭、天降震荡、翻江倒海、万象投射/反物质、木头人、弹簧靴、完美弹反、移形换影、投掷之刃、镐击打造了纯代码实时矢量演武动画，其余附魔也配有主题色星辉法阵呼吸展示，并在右侧轮播适用装备。
    - **动态数值推演**：点击右页 `I / II / III...` 等级按钮，实时读取当前配置文件（`config/lizi_enchantments-common.toml`）计算对应等级的飞剑数量、范围、概率、无敌帧缩减与伤害上限等真实参数。
  - **双页交互与「万象弹药图鉴」专题页**：
    - 顶部外置分类书签 + `★弹药` 独立专题页（自动检测是否加载 Mekanism 联动并展示钚球 / 钋球 / 反物质球特性）；
    - 实时搜索 + **「主手」** 一键过滤（手持任意装备打开手册，即可快速筛选该装备可用的全部附魔）；
    - 实时获取途径状态条（附魔台 / 村民 / 宝箱钓鱼）、右上角 `⚙配置` 一键直达该附魔配置页，底部自动读取注册表互斥组并支持点击胶囊直接跳转。
  - **背包悬停 `[H]` 一键直达**：在背包、附魔台或铁砧中鼠标悬停任意本模组附魔书或附魔装备按 `H`，直接弹出魔导书并精准跳到对应词条。

### 改进
- **开放 `万象投射 (payload_shot)` 与 `天降震荡 (seismic_slam)` 可配置随等级放宽的伤害上限**
  - `payload_shot` 新增：`velocityBonusPerLevel`（默认 `0.20`）、`damageBonusPerLevel`（默认 `0.25`）、`maxDamageBonusPerLevel`（默认 `0.25`，`I / II / III` 级对应方块上限 `20 / 25 / 30`、物品上限 `30 / 37.5 / 45`；设为 `0.0` 即恢复全等级固定封顶）。
  - `seismic_slam` 新增：`maxDamageBonusPerLevel`（默认 `0.25`，`I / II / III` 级对应上限 `30 / 37.5 / 45`；设为 `0.0` 即恢复固定封顶）。

## v1.0.0

- 首个正式版本发布：包含 27 个数据驱动附魔、动态标签数据包、万象投射全物品扩展、可选通用机械（Mekanism）核素球联动与三配置文件游戏内配置中心。
