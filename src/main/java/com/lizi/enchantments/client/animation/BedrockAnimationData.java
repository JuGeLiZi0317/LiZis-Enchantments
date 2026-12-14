package com.lizi.enchantments.client.animation;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.lizi.enchantments.LiziEnchantments;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import org.joml.Vector3f;

/**
 * Bedrock 1.8.0 玩家骨骼动画数据模型、标准缓动函数与宽容 JSON 解析器（仅客户端）。
 * <p>
 * 支持骨骼：{@code controller}、{@code body}、{@code head}、{@code right_arm}、{@code left_arm}、
 * {@code right_leg}、{@code left_leg}、{@code right_item}、{@code left_item}。
 */
@OnlyIn(Dist.CLIENT)
public final class BedrockAnimationData {
    public static final String BONE_CONTROLLER = "controller";
    public static final String BONE_BODY = "body";
    public static final String BONE_HEAD = "head";
    public static final String BONE_RIGHT_ARM = "right_arm";
    public static final String BONE_LEFT_ARM = "left_arm";
    public static final String BONE_RIGHT_LEG = "right_leg";
    public static final String BONE_LEFT_LEG = "left_leg";
    public static final String BONE_RIGHT_ITEM = "right_item";
    public static final String BONE_LEFT_ITEM = "left_item";

    public static final Set<String> SUPPORTED_BONES = Set.of(
            BONE_CONTROLLER,
            BONE_BODY,
            BONE_HEAD,
            BONE_RIGHT_ARM,
            BONE_LEFT_ARM,
            BONE_RIGHT_LEG,
            BONE_LEFT_LEG,
            BONE_RIGHT_ITEM,
            BONE_LEFT_ITEM
    );

    private BedrockAnimationData() {
    }

    /** 动画循环模式。 */
    public enum LoopMode {
        PLAY_ONCE,
        LOOP,
        HOLD_ON_LAST_FRAME
    }

    /** 标准缓动曲线枚举（未知名称安全回退 LINEAR）。 */
    public enum EasingType {
        LINEAR,
        EASE_IN_QUAD,
        EASE_OUT_QUAD,
        EASE_IN_OUT_QUAD,
        EASE_IN_CUBIC,
        EASE_OUT_CUBIC,
        EASE_IN_OUT_CUBIC,
        EASE_IN_QUART,
        EASE_OUT_QUART,
        EASE_IN_OUT_QUART,
        EASE_IN_BACK,
        EASE_OUT_BACK,
        EASE_IN_OUT_BACK;

        private static final float BACK_C1 = 1.70158F;
        private static final float BACK_C2 = BACK_C1 * 1.525F;
        private static final float BACK_C3 = BACK_C1 + 1.0F;

        public float apply(float rawT) {
            float t = Mth.clamp(rawT, 0.0F, 1.0F);
            return switch (this) {
                case LINEAR -> t;
                case EASE_IN_QUAD -> t * t;
                case EASE_OUT_QUAD -> 1.0F - (1.0F - t) * (1.0F - t);
                case EASE_IN_OUT_QUAD -> t < 0.5F
                        ? 2.0F * t * t
                        : 1.0F - (float) Math.pow(-2.0F * t + 2.0F, 2.0D) * 0.5F;
                case EASE_IN_CUBIC -> t * t * t;
                case EASE_OUT_CUBIC -> {
                    float inv = 1.0F - t;
                    yield 1.0F - inv * inv * inv;
                }
                case EASE_IN_OUT_CUBIC -> t < 0.5F
                        ? 4.0F * t * t * t
                        : 1.0F - (float) Math.pow(-2.0F * t + 2.0F, 3.0D) * 0.5F;
                case EASE_IN_QUART -> t * t * t * t;
                case EASE_OUT_QUART -> {
                    float inv = 1.0F - t;
                    yield 1.0F - inv * inv * inv * inv;
                }
                case EASE_IN_OUT_QUART -> t < 0.5F
                        ? 8.0F * t * t * t * t
                        : 1.0F - (float) Math.pow(-2.0F * t + 2.0F, 4.0D) * 0.5F;
                case EASE_IN_BACK -> BACK_C3 * t * t * t - BACK_C1 * t * t;
                case EASE_OUT_BACK -> {
                    float u = t - 1.0F;
                    yield 1.0F + BACK_C3 * u * u * u + BACK_C1 * u * u;
                }
                case EASE_IN_OUT_BACK -> t < 0.5F
                        ? ((float) Math.pow(2.0F * t, 2.0D) * ((BACK_C2 + 1.0F) * 2.0F * t - BACK_C2)) * 0.5F
                        : ((float) Math.pow(2.0F * t - 2.0F, 2.0D) * ((BACK_C2 + 1.0F) * (t * 2.0F - 2.0F) + BACK_C2) + 2.0F) * 0.5F;
            };
        }

        public static EasingType parse(@Nullable String rawName) {
            if (rawName == null || rawName.isBlank()) {
                return LINEAR;
            }
            String norm = rawName.trim().toLowerCase(Locale.ROOT).replace("_", "").replace("-", "");
            return switch (norm) {
                case "easeinquad" -> EASE_IN_QUAD;
                case "easeoutquad" -> EASE_OUT_QUAD;
                case "easeinoutquad" -> EASE_IN_OUT_QUAD;
                case "easeincubic" -> EASE_IN_CUBIC;
                case "easeoutcubic" -> EASE_OUT_CUBIC;
                case "easeinoutcubic" -> EASE_IN_OUT_CUBIC;
                case "easeinquart" -> EASE_IN_QUART;
                case "easeoutquart" -> EASE_OUT_QUART;
                case "easeinoutquart" -> EASE_IN_OUT_QUART;
                case "easeinback" -> EASE_IN_BACK;
                case "easeoutback" -> EASE_OUT_BACK;
                case "easeinoutback" -> EASE_IN_OUT_BACK;
                default -> LINEAR;
            };
        }
    }

    /** 单个关键帧（数值单位：旋转为度，位移为 Bedrock 像素）。 */
    public record Keyframe(float timeSec, float x, float y, float z, EasingType easing) {
    }

    /** 单通道关键帧轨道（按时间升序排列）。 */
    public record Channel(List<Keyframe> keyframes) {
        public boolean isEmpty() {
            return this.keyframes.isEmpty();
        }

        public float maxTime() {
            return this.keyframes.isEmpty() ? 0.0F : this.keyframes.get(this.keyframes.size() - 1).timeSec();
        }

        public Vector3f sample(float timeSec, Vector3f out) {
            int size = this.keyframes.size();
            if (size == 0) {
                return out.set(0.0F, 0.0F, 0.0F);
            }
            Keyframe first = this.keyframes.get(0);
            if (size == 1 || timeSec <= first.timeSec()) {
                return out.set(first.x(), first.y(), first.z());
            }
            Keyframe last = this.keyframes.get(size - 1);
            if (timeSec >= last.timeSec()) {
                return out.set(last.x(), last.y(), last.z());
            }
            for (int i = 0; i < size - 1; i++) {
                Keyframe k0 = this.keyframes.get(i);
                Keyframe k1 = this.keyframes.get(i + 1);
                if (timeSec <= k1.timeSec()) {
                    float span = k1.timeSec() - k0.timeSec();
                    if (span <= 1.0E-6F) {
                        return out.set(k1.x(), k1.y(), k1.z());
                    }
                    // 同时兼容在终点或起点关键帧声明 easing 的 Blockbench 导出习惯
                    EasingType easing = k1.easing() != EasingType.LINEAR ? k1.easing() : k0.easing();
                    float t = easing.apply((timeSec - k0.timeSec()) / span);
                    return out.set(
                            Mth.lerp(t, k0.x(), k1.x()),
                            Mth.lerp(t, k0.y(), k1.y()),
                            Mth.lerp(t, k0.z(), k1.z())
                    );
                }
            }
            return out.set(last.x(), last.y(), last.z());
        }
    }

    /** 单根骨骼的旋转（度）与位移（Bedrock 像素）轨道。 */
    public record BoneTrack(@Nullable Channel rotationDeg, @Nullable Channel positionPx) {
        public boolean hasRotation() {
            return this.rotationDeg != null && !this.rotationDeg.isEmpty();
        }

        public boolean hasPosition() {
            return this.positionPx != null && !this.positionPx.isEmpty();
        }
    }

    /** 完整动画片段。 */
    public record AnimationClip(
            ResourceLocation id,
            float lengthSec,
            LoopMode loopMode,
            Map<String, BoneTrack> bones
    ) {
        @Nullable
        public BoneTrack getBone(String canonicalName) {
            return this.bones.get(canonicalName);
        }
    }

    /**
     * 解析单个 Bedrock 1.8.0 {@code *.animation.json} 文件，将其 {@code animations} 下的所有动画
     * 以 {@code <namespace>:<animation_key>} 注册到输出映射中。
     */
    public static void parseAnimationFile(
            String namespace,
            ResourceLocation sourceFile,
            JsonObject root,
            Map<ResourceLocation, AnimationClip> out
    ) {
        JsonObject animationsObj = root.has("animations") && root.get("animations").isJsonObject()
                ? root.getAsJsonObject("animations")
                : null;
        if (animationsObj == null) {
            return;
        }

        for (Map.Entry<String, JsonElement> animEntry : animationsObj.entrySet()) {
            if (!animEntry.getValue().isJsonObject()) {
                continue;
            }
            String rawKey = animEntry.getKey();
            ResourceLocation animId = buildAnimationId(namespace, rawKey);
            if (animId == null) {
                LiziEnchantments.LOGGER.warn("[LiziAnimation] Skipped invalid animation key '{}' in {}", rawKey, sourceFile);
                continue;
            }

            JsonObject animJson = animEntry.getValue().getAsJsonObject();
            LoopMode loopMode = parseLoopMode(animJson.get("loop"));
            float declaredLength = animJson.has("animation_length") && animJson.get("animation_length").isJsonPrimitive()
                    ? Math.max(0.0F, parseFloatSafe(animJson.get("animation_length"), 0.0F))
                    : -1.0F;

            Map<String, BoneTrack> bones = new HashMap<>();
            float inferredMaxTime = 0.0F;

            if (animJson.has("bones") && animJson.get("bones").isJsonObject()) {
                JsonObject bonesObj = animJson.getAsJsonObject("bones");
                for (Map.Entry<String, JsonElement> boneEntry : bonesObj.entrySet()) {
                    if (!boneEntry.getValue().isJsonObject()) {
                        continue;
                    }
                    String canonical = normalizeBoneName(boneEntry.getKey());
                    if (canonical == null) {
                        continue;
                    }
                    JsonObject boneJson = boneEntry.getValue().getAsJsonObject();
                    Channel rot = parseChannel(boneJson.get("rotation"));
                    Channel pos = parseChannel(boneJson.get("position"));
                    if ((rot != null && !rot.isEmpty()) || (pos != null && !pos.isEmpty())) {
                        bones.put(canonical, new BoneTrack(rot, pos));
                        if (rot != null) {
                            inferredMaxTime = Math.max(inferredMaxTime, rot.maxTime());
                        }
                        if (pos != null) {
                            inferredMaxTime = Math.max(inferredMaxTime, pos.maxTime());
                        }
                    }
                }
            }

            float finalLength = declaredLength >= 0.0F ? declaredLength : inferredMaxTime;
            out.put(animId, new AnimationClip(animId, finalLength, loopMode, Map.copyOf(bones)));
        }
    }

    @Nullable
    private static ResourceLocation buildAnimationId(String namespace, String rawKey) {
        if (rawKey == null || rawKey.isBlank()) {
            return null;
        }
        String cleaned = rawKey.trim().toLowerCase(Locale.ROOT);
        if (cleaned.contains(":")) {
            return ResourceLocation.tryParse(cleaned);
        }
        return ResourceLocation.tryParse(namespace + ":" + cleaned);
    }

    @Nullable
    public static String normalizeBoneName(String rawName) {
        if (rawName == null || rawName.isBlank()) {
            return null;
        }
        String lower = rawName.trim().toLowerCase(Locale.ROOT);
        if (SUPPORTED_BONES.contains(lower)) {
            return lower;
        }
        // 兼容常见驼峰写法（如 rightArm / rightItem）
        String compact = lower.replace("_", "").replace("-", "");
        return switch (compact) {
            case "controller", "root" -> BONE_CONTROLLER;
            case "body", "torso" -> BONE_BODY;
            case "head" -> BONE_HEAD;
            case "rightarm" -> BONE_RIGHT_ARM;
            case "leftarm" -> BONE_LEFT_ARM;
            case "rightleg" -> BONE_RIGHT_LEG;
            case "leftleg" -> BONE_LEFT_LEG;
            case "rightitem" -> BONE_RIGHT_ITEM;
            case "leftitem" -> BONE_LEFT_ITEM;
            default -> null;
        };
    }

    private static LoopMode parseLoopMode(@Nullable JsonElement el) {
        if (el == null || !el.isJsonPrimitive()) {
            return LoopMode.PLAY_ONCE;
        }
        JsonPrimitive prim = el.getAsJsonPrimitive();
        if (prim.isBoolean()) {
            return prim.getAsBoolean() ? LoopMode.LOOP : LoopMode.PLAY_ONCE;
        }
        if (prim.isString()) {
            String s = prim.getAsString().trim().toLowerCase(Locale.ROOT);
            if ("hold_on_last_frame".equals(s)) {
                return LoopMode.HOLD_ON_LAST_FRAME;
            }
            if ("true".equals(s) || "loop".equals(s)) {
                return LoopMode.LOOP;
            }
        }
        return LoopMode.PLAY_ONCE;
    }

    /**
     * 兼容三种 Bedrock 1.8.0 关键帧格式：
     * 1. 裸数组 {@code [x, y, z]}；
     * 2. 无时间戳静态姿势对象 {@code { "vector": [x, y, z] }}；
     * 3. 时间戳映射对象 {@code { "0.0": { "vector": [...], "easing": "..." }, "0.25": [...] }}。
     */
    @Nullable
    private static Channel parseChannel(@Nullable JsonElement el) {
        if (el == null || el.isJsonNull()) {
            return null;
        }
        // 格式 3：裸数组 [x, y, z]
        if (el.isJsonArray()) {
            float[] vec = parseVec3Array(el.getAsJsonArray());
            return vec != null ? new Channel(List.of(new Keyframe(0.0F, vec[0], vec[1], vec[2], EasingType.LINEAR))) : null;
        }
        if (!el.isJsonObject()) {
            return null;
        }
        JsonObject obj = el.getAsJsonObject();

        // 格式 2：无时间戳静态姿势对象 { "vector": [x, y, z], "easing": ... }
        if (obj.has("vector") || obj.has("post") || obj.has("pre")) {
            Keyframe kf = parseSingleKeyframeObject(0.0F, obj);
            return kf != null ? new Channel(List.of(kf)) : null;
        }

        // 格式 1：时间戳映射表 { "0.0": ..., "0.2": ... }
        List<Keyframe> frames = new ArrayList<>();
        for (Map.Entry<String, JsonElement> entry : obj.entrySet()) {
            float time;
            try {
                time = Float.parseFloat(entry.getKey().trim());
            } catch (NumberFormatException ignored) {
                continue;
            }
            JsonElement val = entry.getValue();
            if (val.isJsonArray()) {
                float[] vec = parseVec3Array(val.getAsJsonArray());
                if (vec != null) {
                    frames.add(new Keyframe(Math.max(0.0F, time), vec[0], vec[1], vec[2], EasingType.LINEAR));
                }
            } else if (val.isJsonObject()) {
                Keyframe kf = parseSingleKeyframeObject(Math.max(0.0F, time), val.getAsJsonObject());
                if (kf != null) {
                    frames.add(kf);
                }
            }
        }
        if (frames.isEmpty()) {
            return null;
        }
        frames.sort(Comparator.comparingDouble(Keyframe::timeSec));
        return new Channel(List.copyOf(frames));
    }

    @Nullable
    private static Keyframe parseSingleKeyframeObject(float timeSec, JsonObject obj) {
        JsonElement vecEl = obj.has("vector") ? obj.get("vector")
                : (obj.has("post") ? obj.get("post") : obj.get("pre"));
        if (vecEl == null || !vecEl.isJsonArray()) {
            return null;
        }
        float[] vec = parseVec3Array(vecEl.getAsJsonArray());
        if (vec == null) {
            return null;
        }
        String easingName = obj.has("easing") && obj.get("easing").isJsonPrimitive()
                ? obj.get("easing").getAsString()
                : null;
        return new Keyframe(timeSec, vec[0], vec[1], vec[2], EasingType.parse(easingName));
    }

    @Nullable
    private static float[] parseVec3Array(JsonArray arr) {
        if (arr.size() < 3) {
            return null;
        }
        float x = parseFloatSafe(arr.get(0), 0.0F);
        float y = parseFloatSafe(arr.get(1), 0.0F);
        float z = parseFloatSafe(arr.get(2), 0.0F);
        return new float[]{x, y, z};
    }

    private static float parseFloatSafe(@Nullable JsonElement el, float fallback) {
        if (el == null || !el.isJsonPrimitive()) {
            return fallback;
        }
        JsonPrimitive prim = el.getAsJsonPrimitive();
        if (prim.isNumber()) {
            return prim.getAsFloat();
        }
        if (prim.isString()) {
            try {
                return Float.parseFloat(prim.getAsString().trim());
            } catch (NumberFormatException ignored) {
                return fallback;
            }
        }
        return fallback;
    }
}
