package com.lizi.enchantments;

import com.lizi.enchantments.api.client.LiziHandbookApi;
import com.lizi.enchantments.client.AntimatterCinematicController;
import com.lizi.enchantments.client.ClientSlimeBounceHandler;
import com.lizi.enchantments.client.animation.ClientPlayerAnimationManager;
import com.lizi.enchantments.client.gui.CreativeInscriptionScreen;
import com.lizi.enchantments.client.gui.LiziConfigHomeScreen;
import com.lizi.enchantments.client.gui.SurvivalInscriptionScreen;
import com.lizi.enchantments.client.gui.grimoire.CoreHandbookEntries;
import com.lizi.enchantments.client.gui.grimoire.GrimoireTooltipHotkeyHandler;
import com.lizi.enchantments.client.renderer.ArcaneInscriptionBlockEntityRenderer;
import com.lizi.enchantments.client.renderer.CapturedMobItemRenderer;
import com.lizi.enchantments.client.renderer.ImmortalPhantomBladeRenderer;
import com.lizi.enchantments.client.renderer.MekanismPelletVfxRenderer;
import com.lizi.enchantments.client.renderer.PhantomBladeRenderer;
import com.lizi.enchantments.client.renderer.SeismicRippleRenderer;
import com.lizi.enchantments.client.renderer.SwordArrayControllerRenderer;
import com.lizi.enchantments.client.renderer.ThrownBlockRenderer;
import com.lizi.enchantments.client.renderer.ThrownItemPayloadRenderer;
import com.lizi.enchantments.client.renderer.ThrownPickaxeRenderer;
import com.lizi.enchantments.client.renderer.ThrownSwordRenderer;
import com.lizi.enchantments.client.util.SwordTextureColorExtractor;
import com.lizi.enchantments.event.BladeThrowHandler;
import com.lizi.enchantments.item.EnchantmentGuideItem;
import com.lizi.enchantments.network.AntimatterEraseVfxPayload;
import com.lizi.enchantments.network.EarthWaveRipplePayload;
import com.lizi.enchantments.network.MekanismPelletVfxPayload;
import com.lizi.enchantments.network.PlayerAnimationPayload;
import com.lizi.enchantments.network.SeismicRipplePayload;
import com.lizi.enchantments.network.SlimeBouncePayload;
import com.lizi.enchantments.registry.ModBlockEntities;
import com.lizi.enchantments.registry.ModEntities;
import com.lizi.enchantments.registry.ModItems;
import com.lizi.enchantments.registry.ModMenus;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.entity.NoopRenderer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.common.NeoForge;

/**
 * 客户端初始化与实体/物品渲染器注册。
 */
@Mod(value = LiziEnchantments.MOD_ID, dist = Dist.CLIENT)
public final class LiziEnchantmentsClient {
    public LiziEnchantmentsClient(IEventBus modEventBus, ModContainer container) {
        container.registerExtensionPoint(IConfigScreenFactory.class, (modContainer, parent) -> new LiziConfigHomeScreen(parent));
        modEventBus.addListener(this::onClientSetup);
        modEventBus.addListener(this::registerClientReloadListeners);
        modEventBus.addListener(GrimoireTooltipHotkeyHandler::registerKeyMappings);
        modEventBus.addListener(this::registerMenuScreens);
        modEventBus.addListener(this::registerEntityRenderers);
        modEventBus.addListener(this::registerClientExtensions);
        modEventBus.addListener(this::registerAdditionalModels);
        SeismicRipplePayload.setClientHandler(SeismicRippleRenderer::triggerRipple);
        EarthWaveRipplePayload.setClientHandler(p ->
                SeismicRippleRenderer.triggerWaveRow(p.blocks(), p.dirX(), p.dirZ(), p.peakHeight()));
        SlimeBouncePayload.setClientHandler(ClientSlimeBounceHandler::onSlimeBouncePacket);
        MekanismPelletVfxPayload.setClientHandler(MekanismPelletVfxRenderer::spawnVfx);
        AntimatterEraseVfxPayload.setClientHandler(MekanismPelletVfxRenderer::spawnEraseVfx);
        PlayerAnimationPayload.setClientHandler(ClientPlayerAnimationManager::handlePayload);
        EnchantmentGuideItem.setClientOpenHandler(player -> LiziHandbookApi.openHandbook(null));
        EnchantmentGuideItem.setRegisteredEnchantmentCountSupplier(
                GrimoireTooltipHotkeyHandler::getRegisteredSeriesEnchantmentCount);
        EnchantmentGuideItem.setOpenKeyNameSupplier(GrimoireTooltipHotkeyHandler::getOpenKeyDisplayName);
        NeoForge.EVENT_BUS.addListener(this::onClientLoggingOut);
        NeoForge.EVENT_BUS.addListener(GrimoireTooltipHotkeyHandler::onClientTickPost);
        NeoForge.EVENT_BUS.addListener(GrimoireTooltipHotkeyHandler::onItemTooltip);
        NeoForge.EVENT_BUS.addListener(GrimoireTooltipHotkeyHandler::onScreenKeyPressedPre);
        NeoForge.EVENT_BUS.addListener(BladeThrowHandler::onRightClickEmptyClient);
        NeoForge.EVENT_BUS.addListener(SeismicRippleRenderer::onClientTickPost);
        NeoForge.EVENT_BUS.addListener(SeismicRippleRenderer::onRenderLevelStage);
        NeoForge.EVENT_BUS.addListener(SeismicRippleRenderer::onLevelUnload);
        NeoForge.EVENT_BUS.addListener(MekanismPelletVfxRenderer::onClientTickPost);
        NeoForge.EVENT_BUS.addListener(MekanismPelletVfxRenderer::onRenderLevelStage);
        NeoForge.EVENT_BUS.addListener(MekanismPelletVfxRenderer::onLevelUnload);
        NeoForge.EVENT_BUS.addListener(AntimatterCinematicController::onClientTickPost);
        NeoForge.EVENT_BUS.addListener(AntimatterCinematicController::onRenderGuiPre);
        NeoForge.EVENT_BUS.addListener(AntimatterCinematicController::onComputeCameraAngles);
        NeoForge.EVENT_BUS.addListener(AntimatterCinematicController::onComputeFov);
        NeoForge.EVENT_BUS.addListener(AntimatterCinematicController::onLevelUnload);
        NeoForge.EVENT_BUS.addListener(ClientSlimeBounceHandler::onClientTickPost);
        NeoForge.EVENT_BUS.addListener(ClientSlimeBounceHandler::onLevelUnload);
        NeoForge.EVENT_BUS.addListener(ClientPlayerAnimationManager::onLevelUnload);
    }

    private void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(CoreHandbookEntries::ensureRegistered);
    }

    private void registerClientReloadListeners(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener(ClientPlayerAnimationManager.INSTANCE);
    }

    private void registerMenuScreens(RegisterMenuScreensEvent event) {
        event.register(ModMenus.CREATIVE_INSCRIPTION_MENU.get(), CreativeInscriptionScreen::new);
        event.register(ModMenus.SURVIVAL_INSCRIPTION_MENU.get(), SurvivalInscriptionScreen::new);
    }

    private void registerEntityRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(
                ModBlockEntities.ARCANE_INSCRIPTION_TABLE.get(),
                ArcaneInscriptionBlockEntityRenderer::new
        );
        event.registerEntityRenderer(ModEntities.THROWN_SWORD.get(), ThrownSwordRenderer::new);
        event.registerEntityRenderer(ModEntities.THROWN_BLOCK.get(), ThrownBlockRenderer::new);
        event.registerEntityRenderer(ModEntities.THROWN_ITEM_PAYLOAD.get(), ThrownItemPayloadRenderer::new);
        event.registerEntityRenderer(ModEntities.SWORD_ARRAY_CONTROLLER.get(), SwordArrayControllerRenderer::new);
        event.registerEntityRenderer(ModEntities.PHANTOM_BLADE.get(), PhantomBladeRenderer::new);
        event.registerEntityRenderer(ModEntities.THROWN_PICKAXE.get(), ThrownPickaxeRenderer::new);
        event.registerEntityRenderer(ModEntities.IMMORTAL_SWORD_CONTROLLER.get(), NoopRenderer::new);
        event.registerEntityRenderer(ModEntities.IMMORTAL_PHANTOM_BLADE.get(), ImmortalPhantomBladeRenderer::new);
        event.registerEntityRenderer(ModEntities.GRAVITY_WELL.get(), NoopRenderer::new);
    }

    private void registerClientExtensions(RegisterClientExtensionsEvent event) {
        event.registerItem(new IClientItemExtensions() {
            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                return CapturedMobItemRenderer.getInstance();
            }
        }, ModItems.CAPTURED_MOB);
    }

    private void registerAdditionalModels(ModelEvent.RegisterAdditional event) {
        event.register(CapturedMobItemRenderer.FALLBACK_MODEL_ID);
    }

    private void onClientLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        CapturedMobItemRenderer.clearCache();
        SwordTextureColorExtractor.clearCache();
        SeismicRippleRenderer.clear();
        MekanismPelletVfxRenderer.clear();
        AntimatterCinematicController.clear();
        ClientSlimeBounceHandler.clear();
        ClientPlayerAnimationManager.clear();
    }
}
