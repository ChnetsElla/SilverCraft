package com.silvercraft.silvercraft;

import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 管理摄魂镜产生的临时亡灵随从（自 1.21.11 移植到 26.3 映射）。
 *
 * 每名玩家最多拥有五只随从；LinkedHashMap 保留摄魂先后顺序，因此加入第六只时
 * 能准确释放最早的一只。摄魂数据通过数据附件持久化在实体存档上，退出重进后
 * 随从关系不丢失；到期时间使用世界 game_time，跨会话继续倒计时。
 */
public final class SoulCapturingHandler {
    public static final int DURATION_TICKS = 3 * 60 * 20;
    public static final int MAX_FOLLOWERS = 5;

    /** 摄魂附件：主人 UUID + 到期 gameTime，随实体存档持久化 */
    public static final AttachmentType<CaptureData> CAPTURE_ATTACHMENT =
            AttachmentRegistry.createPersistent(SilverCraft.id("soul_capture"), CaptureData.CODEC);

    private static final double FOLLOW_START_DISTANCE_SQUARED = 16.0;
    /** 原版驯服宠物在主人约 12 格外开始尝试传送。 */
    private static final double TELEPORT_DISTANCE_SQUARED = 12.0 * 12.0;
    /** 玩家死亡后，必须亲自回到随从 12 格内才恢复跟随。 */
    private static final double RESUME_AFTER_DEATH_DISTANCE_SQUARED = 12.0 * 12.0;
    private static final int TELEPORT_ATTEMPTS = 10;
    private static final int RECENT_ATTACK_TICKS = 5 * 20;

    /** 运行时索引（附件的内存镜像）：ownerId -> (mobId -> Capture) */
    private static final Map<UUID, LinkedHashMap<UUID, Capture>> CAPTURES_BY_OWNER = new LinkedHashMap<>();
    private static final Map<UUID, UUID> OWNER_BY_MOB = new LinkedHashMap<>();

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(SoulCapturingHandler::tick);
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (entity instanceof ServerPlayer owner) {
                LinkedHashMap<UUID, Capture> captures = CAPTURES_BY_OWNER.get(owner.getUUID());
                if (captures != null) {
                    pauseFollowersAfterOwnerDeath(owner.level().getServer(), captures);
                }
            }
        });
        // 实体从存档载入（退出重进/区块加载）时，把附件里的摄魂关系恢复进内存索引
        ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
            if (entity instanceof Mob mob) {
                restoreCaptureFromAttachment(mob);
            }
        });
    }

    /** 实体载入时：若带摄魂附件，则重建 owner↔mob 索引 */
    private static void restoreCaptureFromAttachment(Mob mob) {
        CaptureData data = mob.getAttached(CAPTURE_ATTACHMENT);
        if (data == null) {
            return;
        }
        UUID ownerId = data.ownerId();
        UUID mobId = mob.getUUID();

        LinkedHashMap<UUID, Capture> captures = CAPTURES_BY_OWNER.computeIfAbsent(ownerId, ignored -> new LinkedHashMap<>());
        captures.put(mobId, new Capture(data.expiresAtGameTime(), false));
        OWNER_BY_MOB.put(mobId, ownerId);
    }

    public static void capture(ServerPlayer owner, Mob mob) {
        MinecraftServer server = owner.level().getServer();
        long now = owner.level().getGameTime();
        UUID ownerId = owner.getUUID();
        UUID mobId = mob.getUUID();

        removeExpired(server, now);

        UUID previousOwnerId = OWNER_BY_MOB.get(mobId);
        if (previousOwnerId != null && !previousOwnerId.equals(ownerId)) {
            removeCapture(previousOwnerId, mobId, server, false);
        }

        LinkedHashMap<UUID, Capture> captures = CAPTURES_BY_OWNER.computeIfAbsent(ownerId, ignored -> new LinkedHashMap<>());

        // 已是自己随从的亡灵再次点击：不刷新时间，直接忽略
        if (captures.containsKey(mobId)) {
            sendOverlay(owner, Component.translatable("message.silvercraft.soul_mirror.already_captured", mob.getDisplayName()));
            return;
        }

        if (captures.size() >= MAX_FOLLOWERS) {
            UUID oldestMobId = captures.keySet().iterator().next();
            removeCapture(ownerId, oldestMobId, server, true);
            captures = CAPTURES_BY_OWNER.computeIfAbsent(ownerId, ignored -> new LinkedHashMap<>());
        }

        long expiresAt = now + DURATION_TICKS;
        // 持久化到实体附件：退出重进后 ENTITY_LOAD 会据此恢复摄魂关系
        mob.setAttached(CAPTURE_ATTACHMENT, new CaptureData(ownerId, expiresAt));

        captures.put(mobId, new Capture(expiresAt, false));
        OWNER_BY_MOB.put(mobId, ownerId);
        mob.setTarget(null);
        mob.getNavigation().stop();

        // 摄魂成功：一批魂火从亡灵位置飞向摄魂镜持有者
        spawnSoulWisps(owner, mob);

        sendOverlay(owner, Component.translatable(
                "message.silvercraft.soul_mirror.captured",
                mob.getDisplayName(),
                captures.size(),
                MAX_FOLLOWERS));
    }

    /**
     * 摄魂特效：从亡灵身体中心向玩家方向发射魂火粒子。
     * 用 sendParticles 的 count=0 + (dx,dy,dz)=速度 模式定向飞行；
     * 粒子自身 20 tick（1 秒）生命周期，速度即"亡灵→玩家"方向，
     * 客户端 SoulWispParticle 内部按 7 帧动画 + 尺寸呼吸渲染。
     */
    private static void spawnSoulWisps(ServerPlayer owner, Mob mob) {
        ServerLevel level = (ServerLevel) mob.level();
        double startX = mob.getX();
        double startY = mob.getY() + mob.getBbHeight() * 0.6;
        double startZ = mob.getZ();
        double targetX = owner.getX();
        double targetY = owner.getY() + 1.0;
        double targetZ = owner.getZ();

        double dx = targetX - startX;
        double dy = targetY - startY;
        double dz = targetZ - startZ;
        double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (dist < 0.001) {
            return;
        }
        // 20 tick 寿命下飞完全程的单 tick 速度（粒子内部 friction=0.96 会略慢，
        // 故乘 1.2 补偿，保证终点大致落在玩家周围）
        double speed = dist / 20.0 * 1.2;
        dx = dx / dist * speed;
        dy = dy / dist * speed;
        dz = dz / dist * speed;

        // count=0：所有粒子都从发射点出发，携带 (dx,dy,dz) 作为初速度
        level.sendParticles(
                ModParticles.SOUL_WISP,
                startX, startY, startZ,
                0, dx, dy, dz, 1.0);
        // 分几批错开起点与速度，视觉上像"灵魂被一缕缕抽出"
        level.sendParticles(
                ModParticles.SOUL_WISP,
                startX, startY + 0.3, startZ,
                0, dx * 0.9, dy * 0.9, dz * 0.9, 1.0);
        level.sendParticles(
                ModParticles.SOUL_WISP,
                startX, startY - 0.3, startZ,
                0, dx * 1.05, dy * 1.05, dz * 1.05, 1.0);
        level.sendParticles(
                ModParticles.SOUL_WISP,
                startX, startY, startZ + 0.2,
                0, dx * 1.1, dy * 1.1, dz * 1.1, 1.0);
    }

    /**
     * 由 Mob#setTarget 的 Mixin 调用，防止随从重新把玩家或同主人的随从当成敌人。
     */
    public static boolean shouldBlockCapturedTarget(Mob mob, LivingEntity target) {
        if (target == null) {
            return false;
        }

        UUID ownerId = OWNER_BY_MOB.get(mob.getUUID());
        if (ownerId == null) {
            return false;
        }

        if (target instanceof Player) {
            return true;
        }

        return ownerId.equals(OWNER_BY_MOB.get(target.getUUID()));
    }

    private static void tick(MinecraftServer server) {
        long now = server.overworld().getGameTime();
        removeExpired(server, now);

        for (Map.Entry<UUID, LinkedHashMap<UUID, Capture>> ownerEntry : CAPTURES_BY_OWNER.entrySet()) {
            ServerPlayer owner = server.getPlayerList().getPlayer(ownerEntry.getKey());
            if (owner == null) {
                continue;
            }
            if (!owner.isAlive()) {
                pauseFollowersAfterOwnerDeath(server, ownerEntry.getValue());
                continue;
            }

            LivingEntity attacker = getRecentAttacker(owner);
            for (Map.Entry<UUID, Capture> captureEntry : ownerEntry.getValue().entrySet()) {
                Entity entity = getEntityAnyDimension(server, captureEntry.getKey());
                if (!(entity instanceof Mob mob) || !mob.isAlive()) {
                    continue;
                }

                Capture capture = captureEntry.getValue();
                if (capture.waitingForOwnerReturn()) {
                    if (owner.level() != mob.level()
                            || mob.distanceToSqr(owner) > RESUME_AFTER_DEATH_DISTANCE_SQUARED) {
                        stopFollower(mob);
                        continue;
                    }
                    captureEntry.setValue(capture.resumeFollowing());
                }

                maintainFollower(owner, mob, attacker);
            }
        }
    }

    /** 26.3 中按 UUID 跨维度查实体的途径 */
    private static Entity getEntityAnyDimension(MinecraftServer server, UUID uuid) {
        for (ServerLevel level : server.getAllLevels()) {
            Entity entity = level.getEntity(uuid);
            if (entity != null) {
                return entity;
            }
        }
        return null;
    }

    private static LivingEntity getRecentAttacker(ServerPlayer owner) {
        LivingEntity attacker = owner.getLastHurtByMob();
        if (attacker == null || !attacker.isAlive() || attacker instanceof Player) {
            return null;
        }
        if (owner.tickCount - owner.getLastHurtByMobTimestamp() > RECENT_ATTACK_TICKS) {
            return null;
        }
        if (OWNER_BY_MOB.containsKey(attacker.getUUID())) {
            return null;
        }
        return attacker;
    }

    /**
     * 主人死亡时立刻冻结所有随从的跟随状态。复活不会自动解除；只有主人亲自回到
     * 每只随从附近，该随从才会重新跟随，避免它们被出生点处的主人远程召回。
     */
    private static void pauseFollowersAfterOwnerDeath(
            MinecraftServer server,
            LinkedHashMap<UUID, Capture> captures) {
        for (Map.Entry<UUID, Capture> captureEntry : captures.entrySet()) {
            captureEntry.setValue(captureEntry.getValue().pauseUntilOwnerReturns());
            Entity entity = getEntityAnyDimension(server, captureEntry.getKey());
            if (entity instanceof Mob mob && mob.isAlive()) {
                stopFollower(mob);
            }
        }
    }

    private static void stopFollower(Mob mob) {
        mob.setTarget(null);
        mob.getNavigation().stop();
    }

    private static void maintainFollower(ServerPlayer owner, Mob mob, LivingEntity attacker) {
        LivingEntity currentTarget = mob.getTarget();
        if (currentTarget instanceof Player
                || currentTarget != null && owner.getUUID().equals(OWNER_BY_MOB.get(currentTarget.getUUID()))) {
            mob.setTarget(null);
            currentTarget = null;
        }

        if (attacker != null
                && attacker.level() == mob.level()
                && mob.canAttack(attacker)) {
            mob.setTarget(attacker);
            currentTarget = attacker;
        } else if (currentTarget != null) {
            // 摄魂期间不让亡灵继续原本的狩猎目标；它只负责保护主人。
            mob.setTarget(null);
            currentTarget = null;
        }

        if (currentTarget != null && currentTarget.isAlive()) {
            return;
        }

        if (owner.level() != mob.level()) {
            return;
        }

        double distanceSquared = mob.distanceToSqr(owner);
        if (distanceSquared > TELEPORT_DISTANCE_SQUARED) {
            tryTeleportNearOwner(owner, mob);
        } else if (distanceSquared > FOLLOW_START_DISTANCE_SQUARED && mob.tickCount % 10 == 0) {
            mob.getNavigation().moveTo(owner, 1.15);
        } else if (distanceSquared <= 4.0) {
            mob.getNavigation().stop();
        }
    }

    /**
     * 仿照原版驯服宠物：在主人周围随机尝试十个落点，只有路径类型可走、脚下有支撑、
     * 身体碰撞箱完全空闲时才传送。找不到安全位置就留在原地，下个 tick 再试。
     */
    private static boolean tryTeleportNearOwner(ServerPlayer owner, Mob mob) {
        net.minecraft.util.RandomSource random = mob.getRandom();
        for (int attempt = 0; attempt < TELEPORT_ATTEMPTS; attempt++) {
            int offsetX = random.nextInt(7) - 3;
            int offsetY = random.nextInt(3) - 1;
            int offsetZ = random.nextInt(7) - 3;
            if (Math.abs(offsetX) < 2 && Math.abs(offsetZ) < 2) {
                continue;
            }

            net.minecraft.core.BlockPos destination = new net.minecraft.core.BlockPos(
                    owner.getBlockX() + offsetX,
                    owner.getBlockY() + offsetY,
                    owner.getBlockZ() + offsetZ);
            if (!canTeleportTo(mob, destination)) {
                continue;
            }

            mob.teleportTo(destination.getX() + 0.5, destination.getY(), destination.getZ() + 0.5);
            mob.getNavigation().stop();
            return true;
        }
        return false;
    }

    private static boolean canTeleportTo(Mob mob, net.minecraft.core.BlockPos destination) {
        if (!mob.level().isLoaded(destination)) {
            return false;
        }
        // 26.3：脚下与头顶两格都没有碰撞箱即可作为落点（原版宠物传送同款思路）
        var below = mob.level().getBlockState(destination);
        var body = mob.level().getBlockState(destination.above());
        if (!below.getCollisionShape(mob.level(), destination).isEmpty()
                || !body.getCollisionShape(mob.level(), destination.above()).isEmpty()) {
            return false;
        }

        double targetX = destination.getX() + 0.5;
        double targetY = destination.getY();
        double targetZ = destination.getZ() + 0.5;
        AABB destinationBox = mob.getBoundingBox().move(
                targetX - mob.getX(),
                targetY - mob.getY(),
                targetZ - mob.getZ());
        return mob.level().noCollision(mob, destinationBox);
    }

    private static void removeExpired(MinecraftServer server, long now) {
        Iterator<Map.Entry<UUID, LinkedHashMap<UUID, Capture>>> ownerIterator =
                CAPTURES_BY_OWNER.entrySet().iterator();

        while (ownerIterator.hasNext()) {
            Map.Entry<UUID, LinkedHashMap<UUID, Capture>> ownerEntry = ownerIterator.next();
            Iterator<Map.Entry<UUID, Capture>> captureIterator = ownerEntry.getValue().entrySet().iterator();

            while (captureIterator.hasNext()) {
                Map.Entry<UUID, Capture> captureEntry = captureIterator.next();
                Entity entity = getEntityAnyDimension(server, captureEntry.getKey());
                boolean dead = entity != null && !entity.isAlive();
                if (captureEntry.getValue().expiresAtTick() <= now || dead) {
                    captureIterator.remove();
                    OWNER_BY_MOB.remove(captureEntry.getKey());
                    releaseEntity(entity);
                    if (entity instanceof Mob mob) {
                        mob.removeAttached(CAPTURE_ATTACHMENT);
                    }
                }
            }

            if (ownerEntry.getValue().isEmpty()) {
                ownerIterator.remove();
            }
        }
    }

    private static void removeCapture(
            UUID ownerId,
            UUID mobId,
            MinecraftServer server,
            boolean notifyOwner) {
        LinkedHashMap<UUID, Capture> captures = CAPTURES_BY_OWNER.get(ownerId);
        if (captures == null || captures.remove(mobId) == null) {
            return;
        }

        OWNER_BY_MOB.remove(mobId);
        Entity entity = getEntityAnyDimension(server, mobId);
        if (entity instanceof Mob mob) {
            mob.removeAttached(CAPTURE_ATTACHMENT);
        }
        releaseEntity(entity);

        if (captures.isEmpty()) {
            CAPTURES_BY_OWNER.remove(ownerId);
        }

        if (notifyOwner) {
            ServerPlayer owner = server.getPlayerList().getPlayer(ownerId);
            if (owner != null) {
                Component mobName = entity == null
                        ? Component.translatable("message.silvercraft.soul_mirror.unknown_soul")
                        : entity.getDisplayName();
                sendOverlay(owner, Component.translatable("message.silvercraft.soul_mirror.oldest_released", mobName));
            }
        }
    }

    private static void releaseEntity(Entity entity) {
        if (entity instanceof Mob mob) {
            if (mob.getTarget() instanceof Player) {
                mob.setTarget(null);
            }
            mob.getNavigation().stop();
        }
    }

    private static void sendOverlay(ServerPlayer player, Component message) {
        player.sendSystemMessage(message, true);
    }

    /** 摄魂运行时状态（内存索引值；持久化部分见 CaptureData） */
    private record Capture(long expiresAtTick, boolean waitingForOwnerReturn) {
        private Capture pauseUntilOwnerReturns() {
            return waitingForOwnerReturn ? this : new Capture(expiresAtTick, true);
        }

        private Capture resumeFollowing() {
            return waitingForOwnerReturn ? new Capture(expiresAtTick, false) : this;
        }
    }
}
