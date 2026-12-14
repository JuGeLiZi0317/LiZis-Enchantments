# LiZi's Enchantments Series — Engineering & Design Baseline

本文档沉淀 `LiZi's Enchantments` 本体及后续所有独立附属模组（如 Battle Expansion 等）共同遵循的 **Minecraft 1.21.1 (NeoForge)** 工程架构基线，用于跨会话、跨仓库保持一致的代码质量与玩法平衡标准。

---

## 1. NeoForge 1.21.1 原生优先原则

能用 NeoForge 1.21.1 官方原生机制解决的，**严禁编写 Mixin** 或绕过管线：

- **数据驱动附魔定义**：所有附魔均定义为 `data/<mod_id>/enchantment/*.json`，不写死原版静态标签文件；通过本体 `LiziEnchantmentApi` 接入内存动态数据包 `DynamicTagPack`，支持配置修改 + `/reload` 热刷新。
- **物品数据读写（`DataComponents`）**：全面使用 `DataComponents.ENCHANTMENTS`、`DataComponents.STORED_ENCHANTMENTS`、`DataComponents.CUSTOM_DATA`、`DataComponents.ENTITY_DATA`，严禁使用旧版 `ItemStack#getOrCreateTag`。
- **伤害管线（`DamageContainer` & 事件分级）**：
  - 无敌帧穿透在 `LivingIncomingDamageEvent` 中仅按阈值压至原版基础窗口 `10`（严禁归零破坏火焰/中毒 DoT 间隔）；
  - 穿甲/增伤在 `LivingDamageEvent.Pre`（`NORMAL`）通过 `DamageContainer#getReduction(...)` 单次管线内结算，严禁二次递归调用 `entity.hurt()`；
  - 处决/斩杀在 `LivingDamageEvent.Pre`（`LOW`）通过抬高 `event.setNewDamage(...)` 结算，严禁直接调用 `target.kill()`，确保击杀归属、经验、抢夺与斩首正常触发。
- **实体附加状态（`AttachmentType`）**：跨 Tick 状态（如飞行轨迹、控场计时、埋地定身、石化锁态）均通过 NeoForge `AttachmentType` 挂载并设置短周期自动过期/超时清理；严禁滥用 `setNoAi(true)` 导致崩服残留永久僵直怪。
- **战利品修改（GLM）**：掉落物冶炼与钓鱼兜底通过 `LootModifier`（GLM）实现，保留原版时运/精准采集与配方兼容。
- **网络通信**：统一使用 `CustomPacketPayload` + `StreamCodec` 注册于 `RegisterPayloadHandlersEvent`，所有影响物品/耐久/位置/伤害的逻辑均在服务端执行权威校验。
- **蓄力武器**：附属模组优先通过 `LiziChargeableApi` 复用本体的蓄力 Mixin，无需引入额外 Mixin。

---

## 2. 宝藏附魔与互斥组约定

- **获取途径与宝藏联动**：
  - 每个附魔独立提供 `enabled`、`allowEnchantingTable`、`allowVillagerTrade`、`allowLootAndFishing` 开关；
  - 凡 `enabled == true && allowEnchantingTable == false` 的高阶/机制向附魔，均由 `DynamicTagPack` 自动写入 `#minecraft:treasure`，触发原版图书管理员双倍绿宝石定价。
- **互斥组规范**：
  - 多附魔同类主动技能（如三把主动飞剑技能 `blade_throw` / `sword_array` / `sword_immortal`）统一收敛至附魔标签 `#<mod_id>:exclusive_set/<group>`，各附魔 JSON 的 `exclusive_set` 指向同一标签；
  - 点对点精准互斥（如 `transposition` 分别互斥 `weightless` 与 `ricochet`，但保留后两者共存）须在相关附魔 JSON 中维护对称关系；
  - 附魔手册会自动从注册表读取 `exclusiveSet()` 并生成可点击跳转胶囊。
- **等级成长与上限平衡**：
  - 涉及高上限伤害钳制时，优先提供可配置的 `maxDamageBonusPerLevel`（默认随等级适度放宽，设为 `0.0` 即切回全局固定硬封顶），既防 I 级秒杀又避免高级附魔沦为“无效升级”。

---

## 3. 独立服务端安全隔离规范

- **包级物理隔离**：所有引用 `net.minecraft.client.*`、`com.mojang.blaze3d.*`、`org.lwjgl.*` 的代码必须严格位于 `@Mod(dist = Dist.CLIENT)` 入口类及 `.client.*` / `.api.client.*` 子包中，并标注 `@OnlyIn(Dist.CLIENT)`。
- **S2C 网络包解耦**：`CustomPacketPayload` 实现类本身必须位于通用包（服务端可加载），通过 `setClientHandler(...)` 回调在客户端初始化时注入渲染逻辑，防止专用服务端加载客户端字节码导致 `ClassNotFoundException`。
- **物品右键打开客户端界面**：通用 `Item#use(...)` 中同样采用静态回调注入（`if (level.isClientSide()) clientOpenHandler.accept(player)`），禁止在 `Item` 类直接引用 `Minecraft` 或 `Screen`。
- **可选第三方模组联动**：严禁对非必需模组建立硬编译依赖；统一使用 `ModList.get().isLoaded(...)` + 反射/Capability 桥接，并在独立配置（如 `*-compat.toml`）中提供总开关。

---

## 4. Boss 保护名单与性能安全机制

- **统一 Boss / 准 Boss 保护**：
  - 原版与 NeoForge 的 `#c:bosses` 标签默认不含监守者（`minecraft:warden`）与远古守卫者（`minecraft:elder_guardian`）；
  - 任何强控、处决、换位、缴械、打包抓捕类附魔，必须统一调用 `LiziCombatApi.isBossOrProtected(target)` 校验，自动共享本体配置 `general.globalBossLikeEntities` 与 `#c:bosses`；默认配置下均设置 `allowBosses = false`。
- **防刷物与内存泄漏红线**：
  - 多重射击次级弹道必须标记非主弹道，严禁复制生物/装备或重复消耗耐久；
  - 所有区域 BFS/DFS 搜索必须设硬半径与数量上限；所有服务端 `Map`/`List` 缓存必须监听 `ServerStoppingEvent` 彻底清理，客户端缓存在 `ClientPlayerNetworkEvent.LoggingOut` 与维度卸载时清理；
  - 所有自定义 OpenGL / Blaze3D 渲染块必须用 `try-finally` 完整恢复 `Blend`、`DepthTest`、`DepthMask` 等渲染状态。
