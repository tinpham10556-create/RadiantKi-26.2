package com.radiantki;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.*;

public class SkillManager {
    public static final String[] SKILL_NAMES = {
        "§bThức Tỉnh God Ki",
        "§bSóng Ki (Kamehameha)",
        "§bLướt Bay Ki Siêu Tốc",
        "§bQuả Cầu Kênh Khi (Spirit Bomb)"
    };

    private static final int[] COOLDOWNS = {200, 80, 40, 300};
    private static final DustParticleOptions CYAN_DUST = new DustParticleOptions(0x2EC5FF, 1.4f);
    private static final DustParticleOptions BRIGHT_BLUE = new DustParticleOptions(0xA8F0FF, 1.8f);

    private static final Map<UUID, Integer> SELECTED = new HashMap<>();
    private static final Map<UUID, Long> AWAKENED_UNTIL = new HashMap<>();
    private static final Map<String, Long> COOLDOWN_MAP = new HashMap<>();
    private static final List<ActiveTask> TASKS = new ArrayList<>();
    private static long tickCounter = 0;
    private static long vfxSeq = 0;

    public static int getSelectedSkill(ServerPlayer player) {
        return SELECTED.getOrDefault(player.getUUID(), 0);
    }

    public static int cycleSkill(ServerPlayer player) {
        int next = (getSelectedSkill(player) + 1) % SKILL_NAMES.length;
        SELECTED.put(player.getUUID(), next);
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 1.0f, 1.3f);
        return next;
    }

    public static void castSkill(ServerPlayer player, int skillId) {
        String key = player.getUUID() + ":" + skillId;
        long expire = COOLDOWN_MAP.getOrDefault(key, 0L);
        if (tickCounter < expire) {
            double left = (expire - tickCounter) / 20.0;
            player.sendSystemMessage(
                    Component.literal(String.format(Locale.ROOT, "§cĐang hồi chiêu: §e%.1fs", left)),
                    true
            );
            return;
        }
        COOLDOWN_MAP.put(key, tickCounter + COOLDOWNS[skillId]);

        switch (skillId) {
            case 0 -> startAwakening(player);
            case 1 -> startKiWave(player);
            case 2 -> startBurstFlight(player);
            case 3 -> startSpiritBomb(player);
            default -> startAwakening(player);
        }
    }

    private static String nextTag(String prefix) {
        return "rki_" + prefix + "_" + (++vfxSeq);
    }

    private static void runCmd(ServerLevel level, String cmd) {
        MinecraftServer server = level.getServer();
        CommandSourceStack src = server.createCommandSourceStack()
                .withSuppressedOutput()
                .withLevel(level);
        server.getCommands().performPrefixedCommand(src, cmd);
    }

    private static String fmt(double v) {
        return String.format(Locale.ROOT, "%.3f", v);
    }

    private static String quatY(double deg) {
        double rad = Math.toRadians(deg) * 0.5;
        return String.format(Locale.ROOT, "[0f,%.4ff,0f,%.4ff]", Math.sin(rad), Math.cos(rad));
    }

    private static String spawnVfx(ServerLevel level, String itemId, double x, double y, double z,
                                   float sx, float sy, float sz, double rotYDeg, String billboard, String prefix) {
        String tag = nextTag(prefix);
        String cmd = String.format(Locale.ROOT,
                "summon minecraft:item_display %s %s %s {Tags:[\"rki_vfx\",\"%s\"],"
                        + "item:{id:\"radiantki:%s\",count:1},billboard:\"%s\","
                        + "brightness:{block:15,sky:15},view_range:4.0f,"
                        + "transformation:{left_rotation:%s,right_rotation:[0f,0f,0f,1f],"
                        + "translation:[0f,0f,0f],scale:[%.3ff,%.3ff,%.3ff]}}",
                fmt(x), fmt(y), fmt(z), tag, itemId, billboard, quatY(rotYDeg), sx, sy, sz);
        runCmd(level, cmd);
        return tag;
    }

    private static void animVfx(ServerLevel level, String tag, float sx, float sy, float sz,
                                double rotYDeg, int interpTicks) {
        String cmd = String.format(Locale.ROOT,
                "execute as @e[type=minecraft:item_display,tag=%s,limit=1] run data merge entity @s "
                        + "{start_interpolation:0,interpolation_duration:%d,"
                        + "transformation:{left_rotation:%s,right_rotation:[0f,0f,0f,1f],"
                        + "translation:[0f,0f,0f],scale:[%.3ff,%.3ff,%.3ff]}}",
                tag, interpTicks, quatY(rotYDeg), sx, sy, sz);
        runCmd(level, cmd);
    }

    private static void moveVfx(ServerLevel level, String tag, double x, double y, double z) {
        runCmd(level, String.format(Locale.ROOT,
                "tp @e[type=minecraft:item_display,tag=%s,limit=1] %s %s %s",
                tag, fmt(x), fmt(y), fmt(z)));
    }

    private static void killVfx(ServerLevel level, String tag) {
        runCmd(level, "kill @e[type=minecraft:item_display,tag=" + tag + "]");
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
        player.push(0, 0.5, 0);
        player.hurtMarked = true;

        player.sendSystemMessage(Component.literal("§b§l✦ GOD KI AWAKENING ✦"), true);
        level.playSound(null, origin.x, origin.y, origin.z, SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 2.0f, 1.1f);
        level.playSound(null, origin.x, origin.y, origin.z, SoundEvents.ENDER_DRAGON_GROWL, SoundSource.PLAYERS, 1.2f, 1.3f);

        String craterTag = spawnVfx(level, "vfx_ground_crater", origin.x, origin.y + 0.08, origin.z,
                1.0f, 1.0f, 1.0f, 0, "fixed", "crater");
        String pillarTag = spawnVfx(level, "vfx_pillar_beam", origin.x, origin.y + 10.0, origin.z,
                0.8f, 10.0f, 0.8f, 0, "vertical", "pillar");
        String auraTag1 = spawnVfx(level, "vfx_aura_flame", origin.x, origin.y + 1.3, origin.z,
                2.6f, 3.0f, 2.6f, 0, "vertical", "aura");

        final List<String> waveTags = new ArrayList<>();
        final List<String> arcTags = new ArrayList<>();

        TASKS.add(new ActiveTask(player, 60, (t, p) -> {
            ServerLevel lvl = p.level();
            if (t == 1) {
                animVfx(lvl, craterTag, 8.5f, 1.0f, 8.5f, 90, 12);
                animVfx(lvl, pillarTag, 4.8f, 26.0f, 4.8f, 0, 10);
            } else if (t == 18) {
                animVfx(lvl, craterTag, 10.5f, 1.0f, 10.5f, 210, 18);
                animVfx(lvl, pillarTag, 5.6f, 28.0f, 5.6f, 0, 18);
            } else if (t == 40) {
                animVfx(lvl, craterTag, 0.2f, 1.0f, 0.2f, 360, 18);
                animVfx(lvl, pillarTag, 0.1f, 28.0f, 0.1f, 0, 16);
            }
            if (t % 2 == 0) {
                moveVfx(lvl, auraTag1, p.getX(), p.getY() + 1.4, p.getZ());
                float pulse = 2.6f + (float) Math.sin(t * 0.45) * 0.35f;
                animVfx(lvl, auraTag1, pulse, 3.1f + (float) Math.cos(t * 0.35) * 0.25f, pulse, 0, 2);
            }
            if (t == 2 || t == 16 || t == 32) {
                String wTag = spawnVfx(lvl, "vfx_shockwave_ring", origin.x, origin.y + 0.35 + (t * 0.03), origin.z,
                        1.0f, 1.0f, 1.0f, t * 20.0, "fixed", "ring");
                waveTags.add(wTag);
                animVfx(lvl, wTag, 15.0f, 1.0f, 15.0f, t * 20.0 + 180.0, 18);
            }
            if (t == 4 || t == 12 || t == 22 || t == 34) {
                for (int i = 0; i < 3; i++) {
                    double a = t * 0.4 + i * (Math.PI * 2.0 / 3.0);
                    double r = 3.2 + (i % 2) * 1.4;
                    String aTag = spawnVfx(lvl, "vfx_lightning_arc",
                            origin.x + Math.cos(a) * r, origin.y + 2.2 + i * 0.9, origin.z + Math.sin(a) * r,
                            3.0f, 4.5f, 3.0f, Math.toDegrees(a), "center", "arc");
                    arcTags.add(aTag);
                }
                damageAround(lvl, p, origin, 10.0, 10.0f, 1.6);
            }
            if (t == 10 || t == 20 || t == 30 || t == 42) {
                for (String aTag : arcTags) killVfx(lvl, aTag);
                arcTags.clear();
            }
            if (t % 3 == 0) {
                lvl.sendParticles(BRIGHT_BLUE, origin.x, origin.y + 1.5, origin.z, 3, 1.2, 1.5, 1.2, 0.03);
            }
            if (t == 59) {
                lvl.explode(p, origin.x, origin.y, origin.z, 2.2f, Level.ExplosionInteraction.NONE);
                damageAround(lvl, p, origin, 12.0, 16.0f, 2.0);
                killVfx(lvl, craterTag);
                killVfx(lvl, pillarTag);
                killVfx(lvl, auraTag1);
                for (String w : waveTags) killVfx(lvl, w);
                for (String a : arcTags) killVfx(lvl, a);
            }
        }));
    }

    private static void startKiWave(ServerPlayer player) {
        ServerLevel level = player.level();
        player.sendSystemMessage(Component.literal("§b§lKA... ME... HA... ME..."), true);
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 1.5f, 1.4f);

        Vec3 startHand = player.getEyePosition().add(player.getLookAngle().normalize().scale(1.6));
        String chargeTag = spawnVfx(level, "vfx_spirit_orb", startHand.x, startHand.y, startHand.z,
                0.4f, 0.4f, 0.4f, 0, "center", "kiorb");
        final List<String> waveTags = new ArrayList<>();

        TASKS.add(new ActiveTask(player, 44, (t, p) -> {
            ServerLevel lvl = p.level();
            Vec3 eye = p.getEyePosition();
            Vec3 dir = p.getLookAngle().normalize();
            Vec3 hand = eye.add(dir.scale(1.7));

            if (t < 16) {
                moveVfx(lvl, chargeTag, hand.x, hand.y, hand.z);
                float s = 0.5f + t * 0.14f;
                animVfx(lvl, chargeTag, s, s, s, t * 25.0, 2);
                lvl.sendParticles(CYAN_DUST, hand.x, hand.y, hand.z, 2, 0.25, 0.25, 0.25, 0.02);
            } else {
                if (t == 16) {
                    p.sendSystemMessage(Component.literal("§b§lHA!!!"), true);
                    lvl.playSound(null, eye.x, eye.y, eye.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 1.6f, 1.4f);
                    for (int i = 0; i < 4; i++) {
                        Vec3 pt = eye.add(dir.scale(3.0 + i * 5.0));
                        String rTag = spawnVfx(lvl, "vfx_shockwave_ring", pt.x, pt.y, pt.z,
                                1.2f, 1.2f, 1.2f, i * 35.0, "center", "kiring");
                        waveTags.add(rTag);
                        animVfx(lvl, rTag, 5.5f + i * 0.8f, 5.5f + i * 0.8f, 5.5f + i * 0.8f, i * 35.0 + 180.0, 14);
                    }
                }
                double dist = 2.5 + (t - 16) * 1.15;
                Vec3 tip = eye.add(dir.scale(dist));
                moveVfx(lvl, chargeTag, tip.x, tip.y, tip.z);
                animVfx(lvl, chargeTag, 3.8f, 3.8f, 3.8f, t * 35.0, 2);
                lvl.sendParticles(BRIGHT_BLUE, tip.x, tip.y, tip.z, 5, 0.4, 0.4, 0.4, 0.02);
                damageAround(lvl, p, tip, 3.4, 9.0f, 1.2);

                BlockPos bp = BlockPos.containing(tip);
                if (!lvl.getBlockState(bp).isAir() || t == 43) {
                    lvl.explode(p, tip.x, tip.y, tip.z, 2.5f, Level.ExplosionInteraction.TNT);
                    killVfx(lvl, chargeTag);
                    for (String rTag : waveTags) killVfx(lvl, rTag);
                    waveTags.clear();
                }
            }
        }));
    }

    private static void startBurstFlight(ServerPlayer player) {
        ServerLevel level = player.level();
        Vec3 dir = player.getLookAngle().normalize();
        player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 80, 0, false, false));
        player.push(dir.x * 2.4, Math.max(0.55, dir.y * 2.1 + 0.3), dir.z * 2.4);
        player.hurtMarked = true;
        player.sendSystemMessage(Component.literal("§b§l⚡ BURST FLIGHT ⚡"), true);
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.FIREWORK_ROCKET_LAUNCH, SoundSource.PLAYERS, 1.4f, 1.3f);

        String ringTag = spawnVfx(level, "vfx_shockwave_ring", player.getX(), player.getY() + 0.9, player.getZ(),
                1.0f, 1.0f, 1.0f, 0, "fixed", "flyring");
        animVfx(level, ringTag, 7.5f, 1.0f, 7.5f, 180, 12);
        String flameTag = spawnVfx(level, "vfx_aura_flame", player.getX(), player.getY() + 1.0, player.getZ(),
                2.2f, 2.6f, 2.2f, 0, "vertical", "flyaura");

        TASKS.add(new ActiveTask(player, 24, (t, p) -> {
            ServerLevel lvl = p.level();
            moveVfx(lvl, flameTag, p.getX(), p.getY() + 1.0, p.getZ());
            lvl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, p.getX(), p.getY() + 0.6, p.getZ(), 2, 0.25, 0.25, 0.25, 0.02);
            if (t == 23) {
                killVfx(lvl, ringTag);
                killVfx(lvl, flameTag);
            }
        }));
    }

    private static void startSpiritBomb(ServerPlayer player) {
        ServerLevel level = player.level();
        player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 160, 0, false, false));
        player.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 160, 3, false, false));
        player.push(0, 0.7, 0);
        player.hurtMarked = true;
        player.sendSystemMessage(Component.literal("§b§l✦ ĐANG TỤ QUẢ CẦU KÊNH KHI... ✦"), true);
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.ENDER_DRAGON_GROWL, SoundSource.PLAYERS, 1.5f, 0.7f);

        final Vec3[] orbPos = {player.position().add(0, 7.5, 0)};
        final Vec3[] dirHolder = {player.getLookAngle().normalize()};
        final boolean[] done = {false};

        String orbTag = spawnVfx(level, "vfx_spirit_orb", orbPos[0].x, orbPos[0].y, orbPos[0].z,
                1.2f, 1.2f, 1.2f, 0, "center", "sb");
        String arcTag1 = spawnVfx(level, "vfx_lightning_arc", orbPos[0].x + 2.5, orbPos[0].y, orbPos[0].z,
                2.8f, 2.8f, 2.8f, 0, "center", "sbarc");
        String arcTag2 = spawnVfx(level, "vfx_lightning_arc", orbPos[0].x - 2.5, orbPos[0].y, orbPos[0].z,
                2.8f, 2.8f, 2.8f, 180, "center", "sbarc");

        TASKS.add(new ActiveTask(player, 96, (t, p) -> {
            if (done[0]) return;
            ServerLevel lvl = p.level();
            if (t < 52) {
                orbPos[0] = p.position().add(0, 7.5, 0);
                moveVfx(lvl, orbTag, orbPos[0].x, orbPos[0].y, orbPos[0].z);
                float scale = 1.4f + (t / 52.0f) * 6.2f;
                if (t % 3 == 0) animVfx(lvl, orbTag, scale, scale, scale, t * 14.0, 3);
                double a = t * 0.25;
                double r = 1.8 + scale * 0.42;
                moveVfx(lvl, arcTag1, orbPos[0].x + Math.cos(a) * r, orbPos[0].y, orbPos[0].z + Math.sin(a) * r);
                moveVfx(lvl, arcTag2, orbPos[0].x - Math.cos(a) * r, orbPos[0].y, orbPos[0].z - Math.sin(a) * r);
                lvl.sendParticles(CYAN_DUST, orbPos[0].x, orbPos[0].y, orbPos[0].z, 4, scale * 0.4, scale * 0.4, scale * 0.4, 0.03);
            } else {
                if (t == 52) {
                    dirHolder[0] = p.getLookAngle().normalize();
                    p.sendSystemMessage(Component.literal("§b§l✦ RADIANT NOVA! ✦"), true);
                    lvl.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.WITHER_SPAWN, SoundSource.PLAYERS, 1.4f, 1.2f);
                    killVfx(lvl, arcTag1);
                    killVfx(lvl, arcTag2);
                }
                orbPos[0] = orbPos[0].add(dirHolder[0].scale(2.1));
                moveVfx(lvl, orbTag, orbPos[0].x, orbPos[0].y, orbPos[0].z);
                damageAround(lvl, p, orbPos[0], 5.8, 12.0f, 1.8);

                BlockPos bp = BlockPos.containing(orbPos[0]);
                if (!lvl.getBlockState(bp).isAir() || t == 95) {
                    Vec3 hit = orbPos[0];
                    lvl.explode(p, hit.x, hit.y, hit.z, 8.5f, Level.ExplosionInteraction.TNT);
                    spawnLightning(lvl, hit.x, hit.y, hit.z);
                    damageAround(lvl, p, hit, 18.0, 45.0f, 3.0);
                    killVfx(lvl, orbTag);

                    String ic = spawnVfx(lvl, "vfx_ground_crater", hit.x, hit.y + 0.2, hit.z, 2.0f, 1.0f, 2.0f, 0, "fixed", "impcr");
                    String ip = spawnVfx(lvl, "vfx_pillar_beam", hit.x, hit.y + 12.0, hit.z, 2.0f, 14.0f, 2.0f, 0, "vertical", "imppi");
                    String ir = spawnVfx(lvl, "vfx_shockwave_ring", hit.x, hit.y + 0.6, hit.z, 1.5f, 1.0f, 1.5f, 0, "fixed", "impri");
                    animVfx(lvl, ic, 16.0f, 1.0f, 16.0f, 180, 20);
                    animVfx(lvl, ip, 7.5f, 32.0f, 7.5f, 0, 18);
                    animVfx(lvl, ir, 22.0f, 1.0f, 22.0f, 180, 20);

                    TASKS.add(new ActiveTask(p, 40, (kt, kp) -> {
                        if (kt == 39) {
                            killVfx(kp.level(), ic);
                            killVfx(kp.level(), ip);
                            killVfx(kp.level(), ir);
                        }
                    }));
                    done[0] = true;
                }
            }
        }));
    }

    public static void onServerTick(MinecraftServer server) {
        tickCounter++;
        if (tickCounter % 4 == 0) {
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                long until = AWAKENED_UNTIL.getOrDefault(player.getUUID(), 0L);
                if (tickCounter < until) {
                    ServerLevel lvl = player.level();
                    lvl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, player.getX(), player.getY() + 0.9, player.getZ(), 2, 0.45, 0.65, 0.45, 0.03);
                    if (tickCounter % 12 == 0) {
                        lvl.sendParticles(CYAN_DUST, player.getX(), player.getY() + 1.1, player.getZ(), 2, 0.55, 0.7, 0.55, 0.02);
                    }
                }
            }
        }
        Iterator<ActiveTask> it = TASKS.iterator();
        while (it.hasNext()) {
            ActiveTask task = it.next();
            if (task.player.isRemoved() || task.tick >= task.maxTicks) {
                it.remove();
                continue;
            }
            task.runner.run(task.tick, task.player);
            task.tick++;
        }
    }

    private static void spawnLightning(ServerLevel level, double x, double y, double z) {
        BuiltInRegistries.ENTITY_TYPE.getOptional(Identifier.withDefaultNamespace("lightning_bolt"))
                .ifPresent(type -> {
                    Entity bolt = type.create(level, EntitySpawnReason.TRIGGERED);
                    if (bolt != null) {
                        bolt.setPos(x, y, z);
                        level.addFreshEntity(bolt);
                    }
                });
    }

    private static void damageAround(ServerLevel level, ServerPlayer owner, Vec3 center, double radius, float dmg, double knockback) {
        AABB box = new AABB(center.x - radius, center.y - radius, center.z - radius,
                            center.x + radius, center.y + radius, center.z + radius);
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, box, e -> e != owner)) {
            target.hurtServer(level, level.damageSources().magic(), dmg);
            Vec3 push = target.position().subtract(center).normalize().scale(knockback);
            target.push(push.x, Math.max(0.4, push.y), push.z);
            target.hurtMarked = true;
        }
    }

    @FunctionalInterface
    private interface TaskRunner {
        void run(int tick, ServerPlayer player);
    }

    private static class ActiveTask {
        final ServerPlayer player;
        final int maxTicks;
        final TaskRunner runner;
        int tick = 0;

        ActiveTask(ServerPlayer player, int maxTicks, TaskRunner runner) {
            this.player = player;
            this.maxTicks = maxTicks;
            this.runner = runner;
        }
    }
}
