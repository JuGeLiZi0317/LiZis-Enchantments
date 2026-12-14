package com.lizi.enchantments.client.animation;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.lizi.enchantments.LiziEnchantments;
import com.lizi.enchantments.client.animation.BedrockAnimationData.AnimationClip;
import com.lizi.enchantments.client.animation.BedrockAnimationData.BoneTrack;
import com.lizi.enchantments.client.animation.BedrockAnimationData.LoopMode;
import com.lizi.enchantments.network.PlayerAnimationPayload;
import java.io.Reader;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.Mth;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.neoforge.event.level.LevelEvent;
import org.joml.Vector3f;

/**
 * 客户端玩家骨骼动画资源加载与播放状态管理器（仅 {@code Dist.CLIENT}）。
 * <ul>
 *     <li>通过 {@code RegisterClientReloadListenersEvent} 注册，支持游戏中 {@code F3+T} 热重载；</li>
 *     <li>自动扫描全部已加载模组与资源包的 {@code assets/<namespace>/animations/*.animation.json}；</li>
 *     <li>按 {@code entityId} 维护平滑淡入、动作间 Cross-Fade、{@code play_once} 播完自动淡出与安全停止。</li>
 * </ul>
 */
@OnlyIn(Dist.CLIENT)
public final class ClientPlayerAnimationManager
        extends SimplePreparableReloadListener<Map<ResourceLocation, AnimationClip>> {
    public static final ClientPlayerAnimationManager INSTANCE = new ClientPlayerAnimationManager();

    private static final float AUTO_FADEOUT_SECONDS = 0.10F;
    private static final float DEG_TO_RAD = (float) (Math.PI / 180.0D);

    private volatile Map<ResourceLocation, AnimationClip> animations = Map.of();
    private final Map<Integer, ActivePlayback> activePlaybacks = new ConcurrentHashMap<>();

    private ClientPlayerAnimationManager() {
    }

    @Override
    protected Map<ResourceLocation, AnimationClip> prepare(ResourceManager resourceManager, ProfilerFiller profiler) {
        Map<ResourceLocation, AnimationClip> loaded = new HashMap<>();
        Map<ResourceLocation, Resource> resources = resourceManager.listResources(
                "animations",
                loc -> loc.getPath().endsWith(".animation.json")
        );

        for (Map.Entry<ResourceLocation, Resource> entry : resources.entrySet()) {
            ResourceLocation fileLoc = entry.getKey();
            try (Reader reader = entry.getValue().openAsReader()) {
                JsonElement parsed = JsonParser.parseReader(reader);
                if (parsed != null && parsed.isJsonObject()) {
                    BedrockAnimationData.parseAnimationFile(
                            fileLoc.getNamespace(), fileLoc, parsed.getAsJsonObject(), loaded
                    );
                }
            } catch (Exception ex) {
                LiziEnchantments.LOGGER.error("[LiziAnimation] Failed to parse animation file {}", fileLoc, ex);
            }
        }
        return loaded;
    }

    @Override
    protected void apply(
            Map<ResourceLocation, AnimationClip> prepared,
            ResourceManager resourceManager,
            ProfilerFiller profiler
    ) {
        this.animations = Map.copyOf(prepared);
        // 资源重载后重新绑定活跃播放中的动画引用（若已移除则清理）
        this.activePlaybacks.entrySet().removeIf(entry -> {
            ActivePlayback pb = entry.getValue();
            AnimationClip refreshed = this.animations.get(pb.currentClip.id());
            if (refreshed == null) {
                return true;
            }
            pb.currentClip = refreshed;
            if (pb.previousClip != null) {
                pb.previousClip = this.animations.get(pb.previousClip.id());
            }
            return false;
        });
        LiziEnchantments.LOGGER.info("[LiziAnimation] Loaded {} Bedrock 1.8.0 player animation(s) across all namespaces.",
                this.animations.size());
    }

    /**
     * 处理来自服务端的 {@link PlayerAnimationPayload} 网络同步包。
     */
    public static void handlePayload(PlayerAnimationPayload payload) {
        if (payload.stop()) {
            INSTANCE.stopForEntity(payload.entityId(), payload.animationId().orElse(null), payload.fadeSeconds());
        } else if (payload.animationId().isPresent()) {
            INSTANCE.playForEntity(payload.entityId(), payload.animationId().get(), payload.fadeSeconds());
        }
    }

    /**
     * 在客户端开始或切换指定实体的骨骼动画。
     */
    public void playForEntity(int entityId, ResourceLocation animationId, float fadeSeconds) {
        AnimationClip clip = this.animations.get(animationId);
        if (clip == null) {
            LiziEnchantments.LOGGER.warn("[LiziAnimation] Unknown animation ID '{}' (check assets/{}/animations/*.animation.json)",
                    animationId, animationId.getNamespace());
            return;
        }
        long nowNanos = System.nanoTime();
        float fade = Math.max(0.0F, fadeSeconds);
        ActivePlayback existing = this.activePlaybacks.get(entityId);

        if (existing != null) {
            existing.advance(nowNanos, isClientPaused());
            // 将旧动画冻结在当前时刻，作为 Cross-Fade 的起点平滑过渡至新动作
            existing.previousClip = existing.currentClip;
            existing.previousTimeSec = existing.clampedPlaybackTime(existing.currentClip, existing.currentTimeSec);
            existing.previousWeightScale = existing.computeGlobalWeight();
            existing.crossFadeDuration = fade;
            existing.crossFadeElapsed = 0.0F;

            existing.currentClip = clip;
            existing.currentTimeSec = 0.0F;
            existing.fadeInDuration = fade;
            existing.fadeInElapsed = fade > 1.0E-4F ? existing.previousWeightScale * fade : fade;
            existing.fadingOut = false;
            existing.fadeOutElapsed = 0.0F;
            existing.fadeOutDuration = AUTO_FADEOUT_SECONDS;
            existing.lastUpdateNanos = nowNanos;
        } else {
            ActivePlayback created = new ActivePlayback(clip, fade, nowNanos);
            this.activePlaybacks.put(entityId, created);
        }
    }

    /**
     * 在客户端淡出停止指定实体的骨骼动画（支持安全匹配 {@code expectedAnimationId}）。
     */
    public void stopForEntity(int entityId, @Nullable ResourceLocation expectedAnimationId, float fadeSeconds) {
        ActivePlayback existing = this.activePlaybacks.get(entityId);
        if (existing == null) {
            return;
        }
        if (expectedAnimationId != null && !expectedAnimationId.equals(existing.currentClip.id())) {
            // 安全停止：客户端已经切换到新动作，忽略过期的停止指令
            return;
        }
        long nowNanos = System.nanoTime();
        existing.advance(nowNanos, isClientPaused());
        float fade = Math.max(0.0F, fadeSeconds);
        if (fade <= 1.0E-4F) {
            this.activePlaybacks.remove(entityId);
            return;
        }
        if (!existing.fadingOut) {
            existing.fadingOut = true;
            existing.fadeOutDuration = fade;
            existing.fadeOutElapsed = 0.0F;
        } else {
            existing.fadeOutDuration = Math.min(existing.fadeOutDuration, fade);
        }
    }

    /**
     * 采样目标实体当前帧的完整混合骨骼姿态；若无活跃动画或已淡出完毕返回 {@code null}。
     */
    @Nullable
    public SampledPose samplePose(LivingEntity entity) {
        if (entity == null || this.activePlaybacks.isEmpty()) {
            return null;
        }
        int entityId = entity.getId();
        ActivePlayback playback = this.activePlaybacks.get(entityId);
        if (playback == null) {
            return null;
        }
        if (!entity.isAlive() || entity.isRemoved()) {
            this.activePlaybacks.remove(entityId, playback);
            return null;
        }

        long nowNanos = System.nanoTime();
        playback.advance(nowNanos, isClientPaused());

        float globalWeight = playback.computeGlobalWeight();
        if (playback.isFinished() || globalWeight <= 1.0E-4F) {
            this.activePlaybacks.remove(entityId, playback);
            return null;
        }

        // 若同一渲染帧内（Model + ItemInHandLayer）已采样过且时间戳相同，直接复用缓存减少 GC
        if (playback.cachedPose != null && playback.cachedNanos == nowNanos) {
            return playback.cachedPose;
        }

        SampledPose pose = playback.buildSampledPose(globalWeight);
        playback.cachedPose = pose;
        playback.cachedNanos = nowNanos;
        return pose;
    }

    public static void clear() {
        INSTANCE.activePlaybacks.clear();
    }

    public static void onLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel().isClientSide()) {
            clear();
        }
    }

    private static boolean isClientPaused() {
        Minecraft mc = Minecraft.getInstance();
        return mc != null && mc.isPaused();
    }

    /**
     * 单根骨骼在当前帧的采样结果（旋转单位：弧度；位移单位：Bedrock 像素，+Y 向上）。
     */
    public record BoneSample(
            float rotXRad,
            float rotYRad,
            float rotZRad,
            float posXPx,
            float posYPx,
            float posZPx,
            boolean hasRotation,
            boolean hasPosition
    ) {
        public static final BoneSample EMPTY = new BoneSample(0, 0, 0, 0, 0, 0, false, false);

        public boolean hasAny() {
            return this.hasRotation || this.hasPosition;
        }
    }

    /**
     * 当前帧全部骨骼的混合采样结果。
     */
    public record SampledPose(float globalWeight, Map<String, BoneSample> bones) {
        public BoneSample get(String canonicalBone) {
            return this.bones.getOrDefault(canonicalBone, BoneSample.EMPTY);
        }
    }

    private static final class ActivePlayback {
        AnimationClip currentClip;
        float currentTimeSec = 0.0F;

        @Nullable
        AnimationClip previousClip;
        float previousTimeSec = 0.0F;
        float previousWeightScale = 0.0F;
        float crossFadeDuration = 0.0F;
        float crossFadeElapsed = 0.0F;

        float fadeInDuration;
        float fadeInElapsed = 0.0F;

        boolean fadingOut = false;
        float fadeOutDuration = AUTO_FADEOUT_SECONDS;
        float fadeOutElapsed = 0.0F;

        long lastUpdateNanos;
        @Nullable
        SampledPose cachedPose;
        long cachedNanos = -1L;

        ActivePlayback(AnimationClip clip, float fadeInDuration, long startNanos) {
            this.currentClip = clip;
            this.fadeInDuration = Math.max(0.0F, fadeInDuration);
            this.lastUpdateNanos = startNanos;
        }

        void advance(long nowNanos, boolean paused) {
            long deltaNanos = nowNanos - this.lastUpdateNanos;
            this.lastUpdateNanos = nowNanos;
            if (paused || deltaNanos <= 0L) {
                return;
            }
            // 单帧上限 0.1s，防止切窗/卡顿时动画瞬间跳过整段
            float dt = Math.min(0.10F, deltaNanos / 1_000_000_000.0F);
            this.currentTimeSec += dt;

            if (this.fadeInDuration > 0.0F && this.fadeInElapsed < this.fadeInDuration) {
                this.fadeInElapsed = Math.min(this.fadeInDuration, this.fadeInElapsed + dt);
            }
            if (this.previousClip != null) {
                this.crossFadeElapsed += dt;
                if (this.crossFadeDuration <= 1.0E-4F || this.crossFadeElapsed >= this.crossFadeDuration) {
                    this.previousClip = null;
                }
            }

            // PLAY_ONCE 播完后自动平滑淡出至原版姿态
            if (!this.fadingOut
                    && this.currentClip.loopMode() == LoopMode.PLAY_ONCE
                    && this.currentTimeSec >= this.currentClip.lengthSec()) {
                this.fadingOut = true;
                this.fadeOutDuration = AUTO_FADEOUT_SECONDS;
                this.fadeOutElapsed = 0.0F;
            }

            if (this.fadingOut) {
                this.fadeOutElapsed += dt;
            }
        }

        boolean isFinished() {
            return this.fadingOut && (this.fadeOutDuration <= 1.0E-4F || this.fadeOutElapsed >= this.fadeOutDuration);
        }

        float computeGlobalWeight() {
            float wIn = this.fadeInDuration <= 1.0E-4F
                    ? 1.0F
                    : Mth.clamp(this.fadeInElapsed / this.fadeInDuration, 0.0F, 1.0F);
            float wOut = !this.fadingOut
                    ? 1.0F
                    : (this.fadeOutDuration <= 1.0E-4F
                    ? 0.0F
                    : Mth.clamp(1.0F - this.fadeOutElapsed / this.fadeOutDuration, 0.0F, 1.0F));
            return smoothstep(wIn) * smoothstep(wOut);
        }

        float clampedPlaybackTime(AnimationClip clip, float rawTime) {
            float len = clip.lengthSec();
            if (len <= 1.0E-5F) {
                return 0.0F;
            }
            return switch (clip.loopMode()) {
                case LOOP -> rawTime % len;
                case HOLD_ON_LAST_FRAME, PLAY_ONCE -> Mth.clamp(rawTime, 0.0F, len);
            };
        }

        SampledPose buildSampledPose(float globalWeight) {
            float curT = clampedPlaybackTime(this.currentClip, this.currentTimeSec);
            float blendT = (this.previousClip != null && this.crossFadeDuration > 1.0E-4F)
                    ? smoothstep(Mth.clamp(this.crossFadeElapsed / this.crossFadeDuration, 0.0F, 1.0F))
                    : 1.0F;

            Map<String, BoneSample> sampled = new HashMap<>(12);
            Vector3f curRot = new Vector3f();
            Vector3f curPos = new Vector3f();
            Vector3f prevRot = new Vector3f();
            Vector3f prevPos = new Vector3f();

            for (String boneName : BedrockAnimationData.SUPPORTED_BONES) {
                BoneTrack curTrack = this.currentClip.getBone(boneName);
                BoneTrack prevTrack = this.previousClip != null ? this.previousClip.getBone(boneName) : null;
                if (curTrack == null && prevTrack == null) {
                    continue;
                }

                boolean curHasRot = curTrack != null && curTrack.hasRotation();
                boolean curHasPos = curTrack != null && curTrack.hasPosition();
                boolean prevHasRot = prevTrack != null && prevTrack.hasRotation();
                boolean prevHasPos = prevTrack != null && prevTrack.hasPosition();

                if (curHasRot) {
                    curTrack.rotationDeg().sample(curT, curRot);
                } else {
                    curRot.zero();
                }
                if (curHasPos) {
                    curTrack.positionPx().sample(curT, curPos);
                } else {
                    curPos.zero();
                }

                if (blendT < 0.999F && prevTrack != null) {
                    if (prevHasRot) {
                        prevTrack.rotationDeg().sample(this.previousTimeSec, prevRot);
                    } else {
                        prevRot.zero();
                    }
                    if (prevHasPos) {
                        prevTrack.positionPx().sample(this.previousTimeSec, prevPos);
                    } else {
                        prevPos.zero();
                    }
                    curRot.set(
                            Mth.lerp(blendT, prevRot.x, curRot.x),
                            Mth.lerp(blendT, prevRot.y, curRot.y),
                            Mth.lerp(blendT, prevRot.z, curRot.z)
                    );
                    curPos.set(
                            Mth.lerp(blendT, prevPos.x, curPos.x),
                            Mth.lerp(blendT, prevPos.y, curPos.y),
                            Mth.lerp(blendT, prevPos.z, curPos.z)
                    );
                }

                sampled.put(boneName, new BoneSample(
                        curRot.x * DEG_TO_RAD,
                        curRot.y * DEG_TO_RAD,
                        curRot.z * DEG_TO_RAD,
                        curPos.x,
                        curPos.y,
                        curPos.z,
                        curHasRot || (blendT < 0.999F && prevHasRot),
                        curHasPos || (blendT < 0.999F && prevHasPos)
                ));
            }
            return new SampledPose(globalWeight, sampled);
        }

        private static float smoothstep(float x) {
            float t = Mth.clamp(x, 0.0F, 1.0F);
            return t * t * (3.0F - 2.0F * t);
        }
    }
}
