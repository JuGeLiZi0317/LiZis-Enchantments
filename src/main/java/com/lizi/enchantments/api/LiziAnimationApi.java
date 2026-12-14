package com.lizi.enchantments.api;

import com.lizi.enchantments.network.PlayerAnimationPayload;
import java.util.Objects;
import java.util.Optional;
import javax.annotation.Nullable;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * 栗子的附魔轻量 Bedrock 1.8.0 玩家骨骼动画公共 API（双端/服务端安全）。
 * <p>
 * 零外部依赖（无需 GeckoLib 或 playerAnimator），且严格不引用任何客户端渲染类。
 * 附属模组只需将标准 Bedrock {@code 1.8.0} 动画文件放置于
 * {@code assets/<mod_id>/animations/*.animation.json}，即可在服务端直接调用本类静态方法，
 * 以 {@code <mod_id>:<animation_key>} 驱动目标玩家及其周围观察者客户端同步播放或淡出停止骨骼动画。
 */
public final class LiziAnimationApi {
    /** 默认播放淡入 / 动作交叉过渡时长（秒）。 */
    public static final float DEFAULT_PLAY_FADE_SECONDS = 0.08F;
    /** 默认停止淡出时长（秒）。 */
    public static final float DEFAULT_STOP_FADE_SECONDS = 0.10F;

    private LiziAnimationApi() {
    }

    /**
     * 为指定服务端玩家播放骨骼动画（使用默认淡入/交叉过渡时长 {@code 0.08F} 秒），
     * 并自动同步至玩家自身及所有正在追踪该玩家的客户端。
     *
     * @param player      目标服务端玩家，不得为 {@code null}
     * @param animationId 动画注册键（格式 {@code <namespace>:<animation_key>}，例如 {@code lizi_battle_expansion:iaido_flash_charge}）
     */
    public static void playAnimation(ServerPlayer player, ResourceLocation animationId) {
        playAnimation(player, animationId, DEFAULT_PLAY_FADE_SECONDS);
    }

    /**
     * 为指定服务端玩家播放骨骼动画，并指定平滑淡入 / 动作交叉过渡时长。
     *
     * @param player      目标服务端玩家，不得为 {@code null}
     * @param animationId 动画注册键（格式 {@code <namespace>:<animation_key>}），不得为 {@code null}
     * @param fadeSeconds 淡入或与上一个动画的 Cross-Fade 过渡时长（秒；{@code 0.0F} 表示立即切换，负值将被钳制为 {@code 0.0F}）
     */
    public static void playAnimation(ServerPlayer player, ResourceLocation animationId, float fadeSeconds) {
        Objects.requireNonNull(player, "player must not be null");
        Objects.requireNonNull(animationId, "animationId must not be null");
        float clampedFade = Math.max(0.0F, fadeSeconds);
        PlayerAnimationPayload payload = new PlayerAnimationPayload(
                player.getId(),
                false,
                Optional.of(animationId),
                clampedFade
        );
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player, payload);
    }

    /**
     * 停止指定服务端玩家当前正在播放的任意骨骼动画（使用默认淡出时长 {@code 0.10F} 秒）。
     *
     * @param player 目标服务端玩家，不得为 {@code null}
     */
    public static void stopAnimation(ServerPlayer player) {
        stopAnimation(player, null, DEFAULT_STOP_FADE_SECONDS);
    }

    /**
     * 安全停止指定服务端玩家的骨骼动画（默认淡出时长 {@code 0.10F} 秒）：
     * 当 {@code expectedAnimationId} 非空时，客户端仅在当前播放的动画 ID 与其完全匹配时才执行停止，
     * 避免延迟到来的停止指令误打断刚刚切换的新动作。
     *
     * @param player              目标服务端玩家，不得为 {@code null}
     * @param expectedAnimationId 期望停止的动画 ID；传入 {@code null} 时无条件停止当前动画
     */
    public static void stopAnimation(ServerPlayer player, @Nullable ResourceLocation expectedAnimationId) {
        stopAnimation(player, expectedAnimationId, DEFAULT_STOP_FADE_SECONDS);
    }

    /**
     * 安全停止指定服务端玩家的骨骼动画，并自定义淡出时长。
     *
     * @param player              目标服务端玩家，不得为 {@code null}
     * @param expectedAnimationId 期望停止的动画 ID；传入 {@code null} 时无条件停止当前动画
     * @param fadeSeconds         平滑淡出至原版姿态的时长（秒；{@code 0.0F} 表示立刻停止）
     */
    public static void stopAnimation(
            ServerPlayer player,
            @Nullable ResourceLocation expectedAnimationId,
            float fadeSeconds
    ) {
        Objects.requireNonNull(player, "player must not be null");
        float clampedFade = Math.max(0.0F, fadeSeconds);
        PlayerAnimationPayload payload = new PlayerAnimationPayload(
                player.getId(),
                true,
                Optional.ofNullable(expectedAnimationId),
                clampedFade
        );
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player, payload);
    }
}
