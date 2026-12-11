package com.lizi.enchantments.client;

import com.lizi.enchantments.network.SlimeBouncePayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.event.level.LevelEvent;

/**
 * 「弹簧靴 (slime_bounce)」匠魂 2 同款客户端真实动量与空中滑翔接管处理器。
 * 1. 持续缓存玩家落地前数 Tick 的真实空中水平速度（防止联机延迟下地面摩擦提前吃掉水平动量）；
 * 2. 收到服务端 SlimeBouncePayload 后，基于客户端真实水平速度叠加 horizontalBoost 与 directionalKick 并立即弹起；
 * 3. 在空中滑翔期间抵消原版 0.91 空气阻力，并支持通过 WASD 轻微转向，实现顺滑连跳跑图手感。
 */
@OnlyIn(Dist.CLIENT)
public final class ClientSlimeBounceHandler {
    private static boolean momentumActive = false;
    private static double savedVx = 0.0D;
    private static double savedVz = 0.0D;
    private static double activeMaxHorizSpeed = 1.8D;
    private static boolean preserveAirMomentum = true;
    private static int graceTicks = 0;
    private static int groundedTicks = 0;

    // 记录落地前最近空中水平速度，抵抗网络往返造成的首帧地面摩擦衰减
    private static double lastAirVx = 0.0D;
    private static double lastAirVz = 0.0D;
    private static int airVelStaleTicks = 99;

    private ClientSlimeBounceHandler() {
    }

    public static void clear() {
        momentumActive = false;
        savedVx = 0.0D;
        savedVz = 0.0D;
        graceTicks = 0;
        groundedTicks = 0;
        lastAirVx = 0.0D;
        lastAirVz = 0.0D;
        airVelStaleTicks = 99;
    }

    public static void onLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel().isClientSide()) {
            clear();
        }
    }

    public static void onSlimeBouncePacket(SlimeBouncePayload payload) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || !player.isAlive() || player.isShiftKeyDown()) {
            return;
        }

        Vec3 curVel = player.getDeltaMovement();
        double vx = curVel.x;
        double vz = curVel.z;

        // 若刚刚落地导致客户端首帧摩擦衰减，取最近 4 Tick 内更大的空中水平速度
        if (airVelStaleTicks <= 4) {
            if (lastAirVx * lastAirVx + lastAirVz * lastAirVz > vx * vx + vz * vz) {
                vx = lastAirVx;
                vz = lastAirVz;
            }
        }

        // 读取玩家当前的 WASD 输入方向或疾跑朝向
        Vec3 inputDir = computeHorizontalInputDirection(player);
        boolean hasInputOrSprint = inputDir.lengthSqr() > 1.0E-4D || player.isSprinting();

        double curHorizSpeed = Math.hypot(vx, vz);
        if (curHorizSpeed < 0.08D && hasInputOrSprint) {
            Vec3 seedDir = inputDir.lengthSqr() > 1.0E-4D
                    ? inputDir
                    : horizontalForward(player.getYRot());
            vx = seedDir.x * 0.22D;
            vz = seedDir.z * 0.22D;
            curHorizSpeed = 0.22D;
        }

        // 应用水平倍率与推进力
        vx *= payload.horizontalBoost();
        vz *= payload.horizontalBoost();

        if (hasInputOrSprint && payload.directionalKick() > 0.0D) {
            Vec3 kickDir;
            if (inputDir.lengthSqr() > 1.0E-4D) {
                kickDir = inputDir;
            } else if (curHorizSpeed > 0.05D) {
                kickDir = new Vec3(vx / Math.hypot(vx, vz), 0.0D, vz / Math.hypot(vx, vz));
            } else {
                kickDir = horizontalForward(player.getYRot());
            }
            vx += kickDir.x * payload.directionalKick();
            vz += kickDir.z * payload.directionalKick();
        }

        double maxSpeed = Math.max(0.5D, payload.maxHorizontalSpeed());
        double finalHorizSpeed = Math.hypot(vx, vz);
        if (finalHorizSpeed > maxSpeed) {
            double scale = maxSpeed / finalHorizSpeed;
            vx *= scale;
            vz *= scale;
        }

        player.setDeltaMovement(vx, payload.bounceY(), vz);

        savedVx = vx;
        savedVz = vz;
        activeMaxHorizSpeed = maxSpeed;
        preserveAirMomentum = payload.preserveAirMomentum();
        graceTicks = 3;
        groundedTicks = 0;
        momentumActive = true;
    }

    public static void onClientTickPost(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null) {
            clear();
            return;
        }
        if (mc.isPaused()) {
            return;
        }

        Vec3 curVel = player.getDeltaMovement();
        if (!player.onGround()) {
            lastAirVx = curVel.x;
            lastAirVz = curVel.z;
            airVelStaleTicks = 0;
        } else {
            airVelStaleTicks = Math.min(99, airVelStaleTicks + 1);
        }

        if (!momentumActive) {
            return;
        }

        // 潜行、入水/岩浆、飞行、鞘翅、骑乘、爬梯或撞墙停下时立即退出动量保持
        if (!player.isAlive()
                || player.isShiftKeyDown()
                || player.isInWaterOrBubble()
                || player.isInLava()
                || player.isFallFlying()
                || player.getAbilities().flying
                || player.isPassenger()
                || player.onClimbable()) {
            deactivate();
            return;
        }

        if (graceTicks > 0) {
            graceTicks--;
            return;
        }

        if (player.onGround()) {
            groundedTicks++;
            // 允许 2 Tick 等待服务端下一次连跳包到达；若未再弹起则退出保持
            if (groundedTicks >= 2) {
                deactivate();
            }
            return;
        }

        groundedTicks = 0;
        if (!preserveAirMomentum) {
            return;
        }

        if (player.horizontalCollision) {
            deactivate();
            return;
        }

        // 匠魂 2 空中动量保持：抵消原版 0.91 空气阻力，同时保留 WASD 轻度空中转向手感
        double savedSpeed = Math.hypot(savedVx, savedVz);
        if (savedSpeed < 0.08D) {
            deactivate();
            return;
        }

        // 提取本 Tick 玩家通过 WASD 产生的空中转向增量（约 curVel - 0.91 * savedVel）
        double steerX = curVel.x - savedVx * 0.91D;
        double steerZ = curVel.z - savedVz * 0.91D;
        double steerLen = Math.hypot(steerX, steerZ);
        if (steerLen > 0.06D) {
            double clamp = 0.06D / steerLen;
            steerX *= clamp;
            steerZ *= clamp;
        }

        double newVx = savedVx + steerX;
        double newVz = savedVz + steerZ;
        double newSpeed = Math.hypot(newVx, newVz);
        double targetSpeed = Math.min(activeMaxHorizSpeed, Math.max(savedSpeed, Math.hypot(curVel.x, curVel.z)));
        if (newSpeed > 1.0E-4D) {
            double scale = Math.min(targetSpeed, newSpeed) / newSpeed;
            // 略微向原保存速率靠拢，防止纯转向凭空无限加速，同时允许反方向按 S 减速刹车
            if (newSpeed > savedSpeed) {
                scale = Math.min(activeMaxHorizSpeed, savedSpeed + 0.008D) / newSpeed;
            }
            newVx *= scale;
            newVz *= scale;
        }

        player.setDeltaMovement(newVx, curVel.y, newVz);
        savedVx = newVx;
        savedVz = newVz;
    }

    private static void deactivate() {
        momentumActive = false;
        graceTicks = 0;
        groundedTicks = 0;
    }

    private static Vec3 computeHorizontalInputDirection(LocalPlayer player) {
        if (player.input == null) {
            return Vec3.ZERO;
        }
        float forward = player.input.forwardImpulse;
        float strafe = player.input.leftImpulse;
        if (Math.abs(forward) < 1.0E-3F && Math.abs(strafe) < 1.0E-3F) {
            return Vec3.ZERO;
        }
        float yawRad = player.getYRot() * Mth.DEG_TO_RAD;
        double sin = Mth.sin(yawRad);
        double cos = Mth.cos(yawRad);
        double dx = strafe * cos - forward * sin;
        double dz = forward * cos + strafe * sin;
        double len = Math.hypot(dx, dz);
        return len > 1.0E-4D ? new Vec3(dx / len, 0.0D, dz / len) : Vec3.ZERO;
    }

    private static Vec3 horizontalForward(float yawDeg) {
        float yawRad = yawDeg * Mth.DEG_TO_RAD;
        return new Vec3(-Mth.sin(yawRad), 0.0D, Mth.cos(yawRad)).normalize();
    }
}
