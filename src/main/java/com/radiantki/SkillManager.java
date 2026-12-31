package com.radiantki;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import java.util.*;
public class SkillManager {
    public static final String[] SKILL_NAMES = { "§bThuc Tinh God Ki", "§bSong Ki (Kamehameha)", "§bLuot Bay Ki Sieu Toc", "§bQua Cau Kenh Khi (Spirit Bomb)" };
    private static final int[] COOLDOWNS = {200, 80, 40, 300};
    private static final DustParticleOptions CYAN_DUST = new DustParticleOptions(0x2EC5FF, 2.2f);
    private static final DustParticleOptions BRIGHT_BLUE = new DustParticleOptions(0xA8F0FF, 3.0f);
    private static final Map<UUID, Integer> SELECTED = new HashMap<>();
    private static final Map<UUID, Long> AWAKENED_UNTIL = new HashMap<>();
    private static final Map<String, Long> COOLDOWN_MAP = new HashMap<>();
    private static final List<ActiveTask> TASKS = new ArrayList<>();
    private static long tickCounter = 0;
    public static int getSelectedSkill(ServerPlayer player) { return SELECTED.getOrDefault(player.getUUID(), 0); }
    public static int cycleSkill(ServerPlayer player) {
        int next = (getSelectedSkill(player) + 1) % SKILL_NAMES.length;
        SELECTED.put(player.getUUID(), next);
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 1.0f, 1.3f);
        return next;
    }
    public static void castSkill(ServerPlayer player, int skillId) {
        String key = player.getUUID() + ":" + skillId;
        long expire = COOLDOWN_MAP.getOrDefault(key, 0L);
        if (tickCounter < expire) {
            player.sendSystemMessage(Component.literal(String.format("§cCooldown: §e%.1fs", (expire - tickCounter) / 20.0)), true);
            return;
        }
        COOLDOWN_MAP.put(key, tickCounter + COOLDOWNS[skillId]);
        switch (skillId) { case 0 -> startAwakening(player); case 1 -> startKiWave(player); case 2 -> startBurstFlight(player); case 3 -> startSpiritBomb(player); default -> startAwakening(player); }
    }
    private static void startAwakening(ServerPlayer player) {
        ServerLevel level = player.level();
        Vec3 origin = player.position();
        AWAKENED_UNTIL.put(player.getUUID(), tickCounter + 1200);
        player.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 1200, 2, false, false));
        player.addEffect(new MobEffectInstance(MobEffects.STRENGTH, 1200, 2, false, false));
        player.addEffect(new MobEffectInstance(MobEffects.SPEED, 1200, 2, false, false));
        player.addEffect(new MobEffectInstance(MobEffects.JUMP_BOOST, 1200, 2, false, false));
        player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 200, 2, false, false));
        player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 120, 0, false, false));
        player.push(0, 0.55, 0); player.hurtMarked = true;
        player.sendSystemMessage(Component.literal("§b§l✦ GOD KI AWAKENING ✦"), true);
        level.playSound(null, origin.x, origin.y, origin.z, SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 2.0f, 1.1f);
        level.playSound(null, origin.x, origin.y, origin.z, SoundEvents.ENDER_DRAGON_GROWL, SoundSource.PLAYERS, 1.2f, 1.3f);
        TASKS.add(new ActiveTask(player, 44, (t, p) -> {
            ServerLevel lvl = p.level();
            for (double h = 0; h <= 40; h += 2.5) {
                lvl.sendParticles(BRIGHT_BLUE, origin.x, origin.y + h, origin.z, 3, 0.7, 0.5, 0.7, 0.01);
                lvl.sendParticles(CYAN_DUST, origin.x, origin.y + h, origin.z, 4, 1.5, 0.5, 1.5, 0.02);
            }
            if (t % 7 == 0) {
                double r = 3.0 + (t / 7.0) * 2.5;
                for (int i = 0; i < 24; i++) {
                    double a = (i / 24.0) * Math.PI * 2.0;
                    lvl.sendParticles(CYAN_DUST, origin.x + Math.cos(a) * r, origin.y + 0.5, origin.z + Math.sin(a) * r, 2, 0.2, 0.1, 0.2, 0.01);
                }
            }
            if (t == 6 || t == 18 || t == 30) {
                for (int i = 0; i < 4; i++) { double a = t * 0.3 + i * (Math.PI / 2.0); spawnLightning(lvl, origin.x + Math.cos(a) * 6.0, origin.y, origin.z + Math.sin(a) * 6.0); }
                damageAround(lvl, p, origin, 10.0, 10.0f, 1.6);
            }
            if (t == 43) { lvl.explode(p, origin.x, origin.y, origin.z, 2.5f, Level.ExplosionInteraction.NONE); damageAround(lvl, p, origin, 12.0, 16.0f, 2.2); }
        }));
    }
    private static void startKiWave(ServerPlayer player) {
        player.sendSystemMessage(Component.literal("§b§lKA... ME... HA... ME..."), true);
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 1.5f, 1.4f);
        TASKS.add(new ActiveTask(player, 46, (t, p) -> {
            ServerLevel lvl = p.level();
            Vec3 eye = p.getEyePosition(); Vec3 dir = p.getLookAngle().normalize(); Vec3 hand = eye.add(dir.scale(1.6));
            if (t < 16) {
                lvl.sendParticles(BRIGHT_BLUE, hand.x, hand.y, hand.z, 5, 0.25, 0.25, 0.25, 0.02);
                double ang = t * 0.85;
                lvl.sendParticles(CYAN_DUST, hand.x + Math.cos(ang) * 1.4, hand.y + Math.sin(ang) * 0.7, hand.z + Math.sin(ang) * 1.4, 2, 0.1, 0.1, 0.1, 0.01);
            } else {
                if (t == 16) { p.sendSystemMessage(Component.literal("§b§lHA!!!"), true); lvl.playSound(null, eye.x, eye.y, eye.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 1.6f, 1.4f); }
                for (double d = 1.5; d <= 30.0; d += 1.5) {
                    Vec3 pt = eye.add(dir.scale(d));
                    lvl.sendParticles(BRIGHT_BLUE, pt.x, pt.y, pt.z, 3, 0.22, 0.22, 0.22, 0.01);
                    lvl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, pt.x, pt.y, pt.z, 2, 0.35, 0.35, 0.35, 0.02);
                    damageAround(lvl, p, pt, 2.8, 7.0f, 1.1);
                    if (!lvl.getBlockState(BlockPos.containing(pt)).isAir()) { lvl.explode(p, pt.x, pt.y, pt.z, 2.3f, Level.ExplosionInteraction.TNT); break; }
                }
            }
        }));
    }
    private static void startBurstFlight(ServerPlayer player) {
        Vec3 dir = player.getLookAngle().normalize();
        player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 80, 0, false, false));
        player.push(dir.x * 2.4, Math.max(0.55, dir.y * 2.1 + 0.3), dir.z * 2.4); player.hurtMarked = true;
        player.sendSystemMessage(Component.literal("§b§l⚡ BURST FLIGHT ⚡"), true);
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.FIREWORK_ROCKET_LAUNCH, SoundSource.PLAYERS, 1.4f, 1.3f);
        TASKS.add(new ActiveTask(player, 22, (t, p) -> {
            ServerLevel lvl = p.level();
            lvl.sendParticles(BRIGHT_BLUE, p.getX(), p.getY() + 0.9, p.getZ(), 4, 0.35, 0.35, 0.35, 0.01);
            lvl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, p.getX(), p.getY() + 0.6, p.getZ(), 4, 0.3, 0.3, 0.3, 0.02);
        }));
    }
    private static void startSpiritBomb(ServerPlayer player) {
        player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 160, 0, false, false));
        player.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 160, 3, false, false));
        player.push(0, 0.7, 0); player.hurtMarked = true;
        player.sendSystemMessage(Component.literal("§b§l✦ SPIRIT BOMB... ✦"), true);
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.ENDER_DRAGON_GROWL, SoundSource.PLAYERS, 1.5f, 0.7f);
        final Vec3[] orbPos = {player.position().add(0, 7.5, 0)};
        final Vec3[] dirHolder = {player.getLookAngle().normalize()};
        final boolean[] done = {false};
        TASKS.add(new ActiveTask(player, 95, (t, p) -> {
            if (done[0]) return;
            ServerLevel lvl = p.level();
            if (t < 55) {
                orbPos[0] = p.position().add(0, 7.5, 0);
                lvl.sendParticles(BRIGHT_BLUE, orbPos[0].x, orbPos[0].y, orbPos[0].z, 12, 1.4, 1.4, 1.4, 0.02);
                lvl.sendParticles(CYAN_DUST, orbPos[0].x, orbPos[0].y, orbPos[0].z, 16, 2.2, 2.2, 2.2, 0.04);
                for (int i = 0; i < 8; i++) {
                    double a = Math.random() * Math.PI * 2.0; double r = 5.0 + (55 - t) * 0.25;
                    lvl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, orbPos[0].x + Math.cos(a) * r, orbPos[0].y + (Math.random() - 0.35) * 8.0, orbPos[0].z + Math.sin(a) * r, 1, 0, 0, 0, 0.01);
                }
            } else {
                if (t == 55) { dirHolder[0] = p.getLookAngle().normalize(); p.sendSystemMessage(Component.literal("§b§l✦ RADIANT NOVA! ✦"), true); lvl.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.WITHER_SPAWN, SoundSource.PLAYERS, 1.4f, 1.2f); }
                orbPos[0] = orbPos[0].add(dirHolder[0].scale(2.1));
                lvl.sendParticles(BRIGHT_BLUE, orbPos[0].x, orbPos[0].y, orbPos[0].z, 18, 2.0, 2.0, 2.0, 0.03);
                damageAround(lvl, p, orbPos[0], 5.5, 12.0f, 1.8);
                if (!lvl.getBlockState(BlockPos.containing(orbPos[0])).isAir() || t == 94) {
                    lvl.explode(p, orbPos[0].x, orbPos[0].y, orbPos[0].z, 8.5f, Level.ExplosionInteraction.TNT);
                    spawnLightning(lvl, orbPos[0].x, orbPos[0].y, orbPos[0].z);
                    damageAround(lvl, p, orbPos[0], 18.0, 45.0f, 3.0);
                    done[0] = true;
                }
            }
        }));
    }
    public static void onServerTick(MinecraftServer server) {
        tickCounter++;
        if (tickCounter % 3 == 0) {
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                if (tickCounter < AWAKENED_UNTIL.getOrDefault(player.getUUID(), 0L)) {
                    ServerLevel lvl = player.level();
                    lvl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, player.getX(), player.getY() + 0.9, player.getZ(), 3, 0.45, 0.65, 0.45, 0.03);
                    if (tickCounter % 9 == 0) lvl.sendParticles(CYAN_DUST, player.getX(), player.getY() + 1.1, player.getZ(), 3, 0.55, 0.7, 0.55, 0.02);
                }
            }
        }
        Iterator<ActiveTask> it = TASKS.iterator();
        while (it.hasNext()) {
            ActiveTask task = it.next();
            if (task.player.isRemoved() || task.tick >= task.maxTicks) { it.remove(); continue; }
            task.runner.run(task.tick, task.player);
            task.tick++;
        }
    }
    private static void spawnLightning(ServerLevel level, double x, double y, double z) {
        BuiltInRegistries.ENTITY_TYPE.getOptional(Identifier.withDefaultNamespace("lightning_bolt")).ifPresent(type -> {
            net.minecraft.world.entity.Entity e = type.create(level, EntitySpawnReason.TRIGGERED);
            if (e != null) { e.setPos(x, y, z); level.addFreshEntity(e); }
        });
    }
    private static void damageAround(ServerLevel level, ServerPlayer owner, Vec3 center, double radius, float dmg, double knockback) {
        AABB box = new AABB(center.x - radius, center.y - radius, center.z - radius, center.x + radius, center.y + radius, center.z + radius);
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, box, e -> e != owner)) {
            target.hurtServer(level, level.damageSources().magic(), dmg);
            Vec3 push = target.position().subtract(center).normalize().scale(knockback);
            target.push(push.x, Math.max(0.4, push.y), push.z); target.hurtMarked = true;
        }
    }
    @FunctionalInterface private interface TaskRunner { void run(int tick, ServerPlayer player); }
    private static class ActiveTask {
        final ServerPlayer player; final int maxTicks; final TaskRunner runner; int tick = 0;
        ActiveTask(ServerPlayer player, int maxTicks, TaskRunner runner) { this.player = player; this.maxTicks = maxTicks; this.runner = runner; }
    }
}
