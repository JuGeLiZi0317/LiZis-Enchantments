package com.lizi.enchantments.registry;

import com.lizi.enchantments.LiziEnchantments;
import com.lizi.enchantments.attachment.ArrowFlightData;
import com.lizi.enchantments.attachment.BoogieAttachment;
import com.lizi.enchantments.attachment.BowlingMobAttachment;
import com.lizi.enchantments.attachment.BuryBonkAttachment;
import com.lizi.enchantments.attachment.DisarmedAttachment;
import com.lizi.enchantments.attachment.DiscordAttachment;
import com.lizi.enchantments.attachment.GrappleHookAttachment;
import com.lizi.enchantments.attachment.HomingProjectileAttachment;
import com.lizi.enchantments.attachment.LaunchedMobAttachment;
import com.lizi.enchantments.attachment.PetrifiedAttachment;
import java.util.function.Supplier;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/**
 * 实体数据附件注册表。
 */
public final class ModAttachments {
    public static final DeferredRegister<AttachmentType<?>> ATTACHMENT_TYPES =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, LiziEnchantments.MOD_ID);

    public static final Supplier<AttachmentType<ArrowFlightData>> ARROW_FLIGHT_DATA =
            ATTACHMENT_TYPES.register("arrow_flight_data", () ->
                    AttachmentType.builder(ArrowFlightData::new)
                            .serialize(ArrowFlightData.CODEC)
                            .build()
            );

    public static final Supplier<AttachmentType<LaunchedMobAttachment>> LAUNCHED_MOB_DATA =
            ATTACHMENT_TYPES.register("launched_mob_data", () ->
                    AttachmentType.builder(LaunchedMobAttachment::new)
                            .serialize(LaunchedMobAttachment.CODEC)
                            .build()
            );

    public static final Supplier<AttachmentType<HomingProjectileAttachment>> HOMING_PROJECTILE_DATA =
            ATTACHMENT_TYPES.register("homing_projectile_data", () ->
                    AttachmentType.builder(HomingProjectileAttachment::new)
                            .serialize(HomingProjectileAttachment.CODEC)
                            .build()
            );

    public static final Supplier<AttachmentType<DiscordAttachment>> DISCORD_DATA =
            ATTACHMENT_TYPES.register("discord_data", () ->
                    AttachmentType.builder(DiscordAttachment::new)
                            .serialize(DiscordAttachment.CODEC)
                            .build()
            );

    public static final Supplier<AttachmentType<BowlingMobAttachment>> BOWLING_MOB_DATA =
            ATTACHMENT_TYPES.register("bowling_mob_data", () ->
                    AttachmentType.builder(BowlingMobAttachment::new)
                            .build()
            );

    public static final Supplier<AttachmentType<GrappleHookAttachment>> GRAPPLE_HOOK_DATA =
            ATTACHMENT_TYPES.register("grapple_hook_data", () ->
                    AttachmentType.builder(GrappleHookAttachment::new)
                            .build()
            );

    public static final Supplier<AttachmentType<BuryBonkAttachment>> BURY_BONK_DATA =
            ATTACHMENT_TYPES.register("bury_bonk_data", () ->
                    AttachmentType.builder(BuryBonkAttachment::new)
                            .serialize(BuryBonkAttachment.CODEC)
                            .build()
            );

    public static final Supplier<AttachmentType<BoogieAttachment>> BOOGIE_DATA =
            ATTACHMENT_TYPES.register("boogie_data", () ->
                    AttachmentType.builder(BoogieAttachment::new)
                            .serialize(BoogieAttachment.CODEC)
                            .build()
            );

    public static final Supplier<AttachmentType<DisarmedAttachment>> DISARMED_DATA =
            ATTACHMENT_TYPES.register("disarmed_data", () ->
                    AttachmentType.builder(DisarmedAttachment::new)
                            .serialize(DisarmedAttachment.CODEC)
                            .build()
            );

    public static final Supplier<AttachmentType<PetrifiedAttachment>> PETRIFIED_DATA =
            ATTACHMENT_TYPES.register("petrified_data", () ->
                    AttachmentType.builder(PetrifiedAttachment::new)
                            .build()
            );

    private ModAttachments() {
    }
}
