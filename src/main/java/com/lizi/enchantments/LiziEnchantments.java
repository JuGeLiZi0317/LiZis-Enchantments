package com.lizi.enchantments;

import com.lizi.enchantments.config.LiziClientConfig;
import com.lizi.enchantments.config.LiziCompatConfig;
import com.lizi.enchantments.config.LiziEnchantmentsConfig;
import com.lizi.enchantments.event.ArrowEnchantmentHandler;
import com.lizi.enchantments.event.BeheadingHandler;
import com.lizi.enchantments.event.BladeThrowHandler;
import com.lizi.enchantments.event.BoogieHandler;
import com.lizi.enchantments.event.BuryBonkHandler;
import com.lizi.enchantments.event.CombatEnchantmentHandler;
import com.lizi.enchantments.event.DisarmHandler;
import com.lizi.enchantments.event.DiscordHandler;
import com.lizi.enchantments.event.EarthWaveHandler;
import com.lizi.enchantments.event.GrapplingHandler;
import com.lizi.enchantments.event.GravityWellHandler;
import com.lizi.enchantments.event.HomeRunHandler;
import com.lizi.enchantments.event.InscriptionTradeHandler;
import com.lizi.enchantments.event.LavaWalkerHandler;
import com.lizi.enchantments.event.MedusaGazeHandler;
import com.lizi.enchantments.event.ParryHandler;
import com.lizi.enchantments.event.PayloadShotHandler;
import com.lizi.enchantments.event.RapidBreachHandler;
import com.lizi.enchantments.event.RicochetHandler;
import com.lizi.enchantments.event.SeismicSlamHandler;
import com.lizi.enchantments.event.SlimeBounceHandler;
import com.lizi.enchantments.event.TranspositionHandler;
import com.lizi.enchantments.network.AntimatterEraseVfxPayload;
import com.lizi.enchantments.network.CreativeInscriptionActionPayload;
import com.lizi.enchantments.network.EarthWaveRipplePayload;
import com.lizi.enchantments.network.GrimoireCreativeActionPayload;
import com.lizi.enchantments.network.MekanismPelletVfxPayload;
import com.lizi.enchantments.network.PlayerAnimationPayload;
import com.lizi.enchantments.network.RecallSwordArrayPayload;
import com.lizi.enchantments.network.SeismicRipplePayload;
import com.lizi.enchantments.network.SlimeBouncePayload;
import com.lizi.enchantments.network.SurvivalInscriptionActionPayload;
import com.lizi.enchantments.network.SwitchInscriptionModePayload;
import com.lizi.enchantments.pack.DynamicTagPack;
import com.lizi.enchantments.payload.MekanismPayloadBehaviors;
import com.lizi.enchantments.registry.ModAttachments;
import com.lizi.enchantments.registry.ModBlockEntities;
import com.lizi.enchantments.registry.ModBlocks;
import com.lizi.enchantments.registry.ModEntities;
import com.lizi.enchantments.registry.ModItems;
import com.lizi.enchantments.registry.ModLootModifiers;
import com.lizi.enchantments.registry.ModMenus;
import com.lizi.enchantments.registry.ModRecipes;
import com.mojang.logging.LogUtils;
import net.minecraft.world.item.CreativeModeTabs;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import org.slf4j.Logger;

/**
 * LiZi's Enchantments (栗子的附魔) 主模组类。
 */
@Mod(LiziEnchantments.MOD_ID)
public final class LiziEnchantments {
    public static final String MOD_ID = "lizi_enchantments";
    public static final Logger LOGGER = LogUtils.getLogger();

    public LiziEnchantments(IEventBus modEventBus, ModContainer modContainer) {
        // 注册本体、独立联动与客户端舒适度配置文件（确保在世界加载数据包之前完成读取）
        modContainer.registerConfig(ModConfig.Type.COMMON, LiziEnchantmentsConfig.SPEC);
        modContainer.registerConfig(ModConfig.Type.COMMON, LiziCompatConfig.SPEC, "lizi_enchantments-compat.toml");
        modContainer.registerConfig(ModConfig.Type.CLIENT, LiziClientConfig.SPEC);

        // 注册 Mod 总线注册表与动态数据包事件
        ModBlocks.BLOCKS.register(modEventBus);
        ModBlockEntities.BLOCK_ENTITY_TYPES.register(modEventBus);
        ModItems.ITEMS.register(modEventBus);
        ModMenus.MENUS.register(modEventBus);
        ModRecipes.RECIPE_TYPES.register(modEventBus);
        ModRecipes.RECIPE_SERIALIZERS.register(modEventBus);
        ModAttachments.ATTACHMENT_TYPES.register(modEventBus);
        ModEntities.ENTITY_TYPES.register(modEventBus);
        ModLootModifiers.LOOT_MODIFIER_SERIALIZERS.register(modEventBus);
        modEventBus.addListener(DynamicTagPack::onAddPackFinders);
        modEventBus.addListener(this::registerPayloads);
        modEventBus.addListener(this::onBuildCreativeTab);

        // 注册游戏运行时事件处理器
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, PayloadShotHandler::onEntityJoinLevel);
        NeoForge.EVENT_BUS.addListener(PayloadShotHandler::onEntityInteract);
        NeoForge.EVENT_BUS.addListener(PayloadShotHandler::onGetProjectile);
        NeoForge.EVENT_BUS.addListener(PayloadShotHandler::onEntityTickPost);
        NeoForge.EVENT_BUS.addListener(PayloadShotHandler::onExplosionDetonate);
        NeoForge.EVENT_BUS.addListener(PayloadShotHandler::onServerStopping);
        NeoForge.EVENT_BUS.addListener(MekanismPayloadBehaviors::onServerTickPost);
        NeoForge.EVENT_BUS.addListener(MekanismPayloadBehaviors::onServerStopping);

        NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, RapidBreachHandler::onLivingIncomingDamage);
        NeoForge.EVENT_BUS.addListener(LavaWalkerHandler::onLivingIncomingDamage);
        NeoForge.EVENT_BUS.addListener(LavaWalkerHandler::onEntityTickPost);
        NeoForge.EVENT_BUS.addListener(LavaWalkerHandler::onEntityLeaveLevel);
        NeoForge.EVENT_BUS.addListener(LavaWalkerHandler::onServerStopping);

        NeoForge.EVENT_BUS.addListener(BeheadingHandler::onLivingDrops);
        NeoForge.EVENT_BUS.addListener(EventPriority.NORMAL, CombatEnchantmentHandler::onArmorPiercingPre);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOW, CombatEnchantmentHandler::onExecutionPre);

        NeoForge.EVENT_BUS.addListener(ArrowEnchantmentHandler::onEntityJoinLevel);
        NeoForge.EVENT_BUS.addListener(ArrowEnchantmentHandler::onProjectileImpact);
        NeoForge.EVENT_BUS.addListener(ArrowEnchantmentHandler::onEntityTickPost);
        NeoForge.EVENT_BUS.addListener(BladeThrowHandler::onRightClickItem);
        NeoForge.EVENT_BUS.addListener(BladeThrowHandler::onRightClickBlockRecall);
        NeoForge.EVENT_BUS.addListener(BladeThrowHandler::onUseItemStop);
        NeoForge.EVENT_BUS.addListener(BladeThrowHandler::onPlayerTickPost);
        NeoForge.EVENT_BUS.addListener(BladeThrowHandler::onPlayerLoggedOut);
        NeoForge.EVENT_BUS.addListener(BladeThrowHandler::onServerStopping);

        NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, ParryHandler::onProjectileImpact);
        NeoForge.EVENT_BUS.addListener(ParryHandler::onLivingShieldBlock);
        NeoForge.EVENT_BUS.addListener(ParryHandler::onServerStopping);

        NeoForge.EVENT_BUS.addListener(TranspositionHandler::onLivingDamagePost);
        NeoForge.EVENT_BUS.addListener(TranspositionHandler::onServerStopping);

        NeoForge.EVENT_BUS.addListener(SeismicSlamHandler::onLivingFall);
        NeoForge.EVENT_BUS.addListener(SeismicSlamHandler::onServerStopping);

        NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, DiscordHandler::onLivingDamagePre);
        NeoForge.EVENT_BUS.addListener(DiscordHandler::onLivingDamagePost);
        NeoForge.EVENT_BUS.addListener(DiscordHandler::onLivingChangeTarget);
        NeoForge.EVENT_BUS.addListener(DiscordHandler::onEntityTickPost);

        NeoForge.EVENT_BUS.addListener(HomeRunHandler::onLivingDamagePost);
        NeoForge.EVENT_BUS.addListener(HomeRunHandler::onEntityTickPost);
        NeoForge.EVENT_BUS.addListener(HomeRunHandler::onServerStopping);

        NeoForge.EVENT_BUS.addListener(GrapplingHandler::onEntityJoinLevel);
        NeoForge.EVENT_BUS.addListener(GrapplingHandler::onProjectileImpact);
        NeoForge.EVENT_BUS.addListener(GrapplingHandler::onEntityTickPost);
        NeoForge.EVENT_BUS.addListener(GrapplingHandler::onRightClickItem);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOW, GrapplingHandler::onLivingFall);
        NeoForge.EVENT_BUS.addListener(GrapplingHandler::onServerStopping);

        NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, RicochetHandler::onProjectileImpact);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOW, GravityWellHandler::onProjectileImpact);
        NeoForge.EVENT_BUS.addListener(GravityWellHandler::onServerStopping);
        NeoForge.EVENT_BUS.addListener(SlimeBounceHandler::onLivingFall);

        NeoForge.EVENT_BUS.addListener(BuryBonkHandler::onLivingDamagePost);
        NeoForge.EVENT_BUS.addListener(BuryBonkHandler::onLivingIncomingDamage);
        NeoForge.EVENT_BUS.addListener(BuryBonkHandler::onEntityTickPost);
        NeoForge.EVENT_BUS.addListener(BuryBonkHandler::onServerStopping);

        NeoForge.EVENT_BUS.addListener(EarthWaveHandler::onRightClickBlock);
        NeoForge.EVENT_BUS.addListener(EarthWaveHandler::onRightClickItem);
        NeoForge.EVENT_BUS.addListener(EarthWaveHandler::onServerTickPost);
        NeoForge.EVENT_BUS.addListener(EarthWaveHandler::onServerStopping);

        NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, BoogieHandler::onLivingDamagePre);
        NeoForge.EVENT_BUS.addListener(BoogieHandler::onLivingDamagePost);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, BoogieHandler::onLivingChangeTarget);
        NeoForge.EVENT_BUS.addListener(BoogieHandler::onEntityTickPost);

        NeoForge.EVENT_BUS.addListener(DisarmHandler::onLivingDamagePost);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, DisarmHandler::onRightClickItem);
        NeoForge.EVENT_BUS.addListener(DisarmHandler::onEntityTickPost);

        NeoForge.EVENT_BUS.addListener(MedusaGazeHandler::onPlayerTickPost);
        NeoForge.EVENT_BUS.addListener(MedusaGazeHandler::onEntityTickPost);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, MedusaGazeHandler::onLivingChangeTarget);
        NeoForge.EVENT_BUS.addListener(MedusaGazeHandler::onLivingIncomingDamage);
        NeoForge.EVENT_BUS.addListener(MedusaGazeHandler::onServerStopping);
        NeoForge.EVENT_BUS.addListener(InscriptionTradeHandler::onVillagerTrades);
    }

    private void onBuildCreativeTab(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) {
            event.accept(ModItems.ENCHANTMENT_GUIDE.get());
        }
        if (event.getTabKey() == CreativeModeTabs.FUNCTIONAL_BLOCKS) {
            event.accept(ModItems.ARCANE_INSCRIPTION_TABLE.get());
        }
        if (event.getTabKey() == CreativeModeTabs.INGREDIENTS) {
            event.accept(ModItems.COMMON_SCROLL.get());
            event.accept(ModItems.TREASURE_SCROLL.get());
        }
    }

    private void registerPayloads(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("1");
        registrar.playToServer(
                RecallSwordArrayPayload.TYPE,
                RecallSwordArrayPayload.STREAM_CODEC,
                RecallSwordArrayPayload::handleOnServer
        );
        registrar.playToServer(
                GrimoireCreativeActionPayload.TYPE,
                GrimoireCreativeActionPayload.STREAM_CODEC,
                GrimoireCreativeActionPayload::handleOnServer
        );
        registrar.playToServer(
                SwitchInscriptionModePayload.TYPE,
                SwitchInscriptionModePayload.STREAM_CODEC,
                SwitchInscriptionModePayload::handleOnServer
        );
        registrar.playToServer(
                CreativeInscriptionActionPayload.TYPE,
                CreativeInscriptionActionPayload.STREAM_CODEC,
                CreativeInscriptionActionPayload::handleOnServer
        );
        registrar.playToServer(
                SurvivalInscriptionActionPayload.TYPE,
                SurvivalInscriptionActionPayload.STREAM_CODEC,
                SurvivalInscriptionActionPayload::handleOnServer
        );
        registrar.playToClient(
                SeismicRipplePayload.TYPE,
                SeismicRipplePayload.STREAM_CODEC,
                SeismicRipplePayload::handleOnClient
        );
        registrar.playToClient(
                SlimeBouncePayload.TYPE,
                SlimeBouncePayload.STREAM_CODEC,
                SlimeBouncePayload::handleOnClient
        );
        registrar.playToClient(
                EarthWaveRipplePayload.TYPE,
                EarthWaveRipplePayload.STREAM_CODEC,
                EarthWaveRipplePayload::handleOnClient
        );
        registrar.playToClient(
                MekanismPelletVfxPayload.TYPE,
                MekanismPelletVfxPayload.STREAM_CODEC,
                MekanismPelletVfxPayload::handleOnClient
        );
        registrar.playToClient(
                AntimatterEraseVfxPayload.TYPE,
                AntimatterEraseVfxPayload.STREAM_CODEC,
                AntimatterEraseVfxPayload::handleOnClient
        );
        registrar.playToClient(
                PlayerAnimationPayload.TYPE,
                PlayerAnimationPayload.STREAM_CODEC,
                PlayerAnimationPayload::handleOnClient
        );
    }
}
