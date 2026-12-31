package com.radiantki;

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
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import java.util.*;

public class SkillManager {
    public static final String[] SKILL_NAMES = {
        "§bThuc Tinh God Ki (3D Pillar)",
        "§bSong Ki 3D (Kamehameha)",
        "§bLuot Bay Ki 3D (Burst Flight)",
        "§bQua Cau Kenh Khi 3D (World Sphere)"
    };
    private static final int[] COOLDOWNS = {200, 80, 40, 280};
    private static final DustParticleOptions CYAN_DUST = new DustParticleOptions(0x2EC5FF, 2.4f);
    private static final DustParticleOptions BRIGHT_BLUE = new DustParticleOptions(0xB8F4FF, 3.2f);
    private static final Map<UUID, Integer> SELECTED = new HashMap<>();
    private static final Map<UUID, Long> AWAKENED_UNTIL = new HashMap<>();
    private static final Map<String, Long> COOLDOWN_MAP = new HashMap<>();
    private static final List<ActiveTask> TASKS = new ArrayList<>();
    private static long tickCounter = 0;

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
            player.sendSystemMessage(Component.literal(String.format("§cCooldown: §e%.1fs", (expire - tickCounter) / 20.0)), true);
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

    private static void cmd(MinecraftServer server, String command) {
        try {
            server.getCommands().performPrefixedCommand(
                server.createCommandSourceStack().withSuppressedOutput(),
                command
            );
        } catch (Exception ignored) {}
    }

    private static String f(double v) {
        return String.format(Locale.US, "%.2f", v);
    }

    private static void summonBlockDisplay(MinecraftServer server, double x, double y, double z,
            String blockName, String tag, double tx, double ty, double tz, double sx, double sy, double sz) {
        String nbt = String.format(Locale.US,
            "{block_state:{Name:\"minecraft:%s\"},Tags:[\"rki_vfx\",\"%s\"],brightness:{block:15,sky:15},view_range:6.0f," +
            "transformation:{left_rotation:[0f,0f,0f,1f],right_rotation:[0f,0f,0f,1f]," +
            "translation:[%.2ff,%.2ff,%.2ff],scale:[%.2ff,%.2ff,%.2ff]}}",
            blockName, tag, tx, ty, tz, sx, sy, sz
        );
        cmd(server, "execute in minecraft:overworld run summon minecraft:block_display "
            + f(x) + " " + f(y) + " " + f(z) + " " + nbt);
    }

    private static void summonBlockDisplayAt(ServerPlayer player, double x, double y, double z,
            String blockName, String tag, double tx, double ty, double tz, double sx, double sy, double sz) {
        String dim = player.level().dimension().identifier().toString();
        String nbt = String.format(Locale.US,
            "{block_state:{Name:\"minecraft:%s\"},Tags:[\"rki_vfx\",\"%s\"],brightness:{block:15,sky:15},view_range:6.0f," +
            "transformation:{left_rotation:[0f,0f,0f,1f],right_rotation:[0f,0f,0f,1f]," +
            "translation:[%.2ff,%.2ff,%.2ff],scale:[%.2ff,%.2ff,%.2ff]}}",
            blockName, tag, tx, ty, tz, sx, sy, sz
        );
        cmd(player.level().getServer(), "execute in " + dim + " run summon minecraft:block_display "
            + f(x) + " " + f(y) + " " + f(z) + " " + nbt);
    }

    private static void killTag(MinecraftServer server, String tag) {
        cmd(server, "kill @e[type=minecraft:block_display,tag=" + tag + "]");
    }

    private static void scaleTag(MinecraftServer server, String tag, double tx, double ty, double tz,
            double sx, double sy, double sz, int interpTicks) {
        String data = String.format(Locale.US,
            "{start_interpolation:0,interpolation_duration:%d," +
            "transformation:{left_rotation:[0f,0f,0f,1f],right_rotation:[0f,0f,0f,1f]," +
            "translation:[%.2ff,%.2ff,%.2ff],scale:[%.2ff,%.2ff,%.2ff]}}",
            interpTicks, tx, ty, tz, sx, sy, sz
        );
        cmd(server, "execute as @e[type=minecraft:block_display,tag=" + tag + "] run data merge entity @s " + data);
    }

    private static void spawnRing3D(ServerPlayer player, Vec3 center, double radius, String tag, String blockName) {
        int segs = 16;
        for (int i = 0; i < segs; i++) {
            double a = (i / (double) segs) * Math.PI * 2.0;
            double px = center.x + Math.cos(a) * radius;
            double pz = center.z + Math.sin(a) * radius;
            summonBlockDisplayAt(player, px, center.y, pz, blockName, tag, -0.9, -0.18, -0.9, 1.8, 0.36, 1.8);
        }
    }

    // =========================================================
    // Skill 0: 3D God Ki Awakening Pillar + Rings + Floating Debris
    // =========================================================
    private static void startAwakening(ServerPlayer player) {
        ServerLevel level = player.level();
        MinecraftServer server = level.getServer();
        Vec3 origin = player.position();
        String tag = "rki_aw_" + tickCounter;
        String ringTag = "rki_awr_" + tickCounter;

        AWAKENED_UNTIL.put(player.getUUID(), tickCounter + 1200);
        player.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 1200, 2, false, false));
        player.addEffect(new MobEffectInstance(MobEffects.STRENGTH, 1200, 2, false, false));
        player.addEffect(new MobEffectInstance(MobEffects.SPEED, 1200, 2, false, false));
        player.addEffect(new MobEffectInstance(MobEffects.JUMP_BOOST, 1200, 2, false, false));
        player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 200, 2, false, false));
        player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 120, 0, false, false));
        player.push(0, 0.65, 0);
        player.hurtMarked = true;

        player.sendSystemMessage(Component.literal("§b§l✦ GOD KI AWAKENING ✦"), true);
        level.playSound(null, origin.x, origin.y, origin.z, SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 2.2f, 1.05f);
        level.playSound(null, origin.x, origin.y, origin.z, SoundEvents.ENDER_DRAGON_GROWL, SoundSource.PLAYERS, 1.4f, 1.25f);

        // Solid glowing 3D pillar core + translucent outer sheath
        summonBlockDisplayAt(player, origin.x, origin.y, origin.z, "sea_lantern", tag, -1.6, 0, -1.6, 3.2, 62.0, 3.2);
        summonBlockDisplayAt(player, origin.x, origin.y, origin.z, "light_blue_stained_glass", tag, -3.1, 0, -3.1, 6.2, 62.0, 6.2);
        summonBlockDisplayAt(player, origin.x, origin.y, origin.z, "cyan_stained_glass", tag, -4.4, 0, -4.4, 8.8, 62.0, 8.8);

        // 3D ground glowing energy base
        summonBlockDisplayAt(player, origin.x, origin.y + 0.05, origin.z, "light_blue_stained_glass", tag, -7.5, 0, -7.5, 15.0, 0.25, 15.0);

        // Levitating 3D debris blocks orbiting pillar
        for (int i = 0; i < 10; i++) {
            double a = (i / 10.0) * Math.PI * 2.0;
            double r = 5.5 + (i % 3) * 2.2;
            double y = origin.y + 1.5 + (i % 4) * 2.2;
            String blk = (i % 2 == 0) ? "grass_block" : "cobblestone";
            summonBlockDisplayAt(player, origin.x + Math.cos(a) * r, y, origin.z + Math.sin(a) * r,
                blk, tag, -0.5, -0.5, -0.5, 1.0, 1.0, 1.0);
        }

        TASKS.add(new ActiveTask(player, 55, (t, p) -> {
            ServerLevel lvl = p.level();
            if (t == 1 || t == 14 || t == 27) {
                killTag(server, ringTag);
                double rad = 4.5 + (t / 13.0) * 5.0;
                spawnRing3D(p, origin.add(0, 0.6 + t * 0.28, 0), rad, ringTag, "sea_lantern");
                spawnRing3D(p, origin.add(0, 6.0 + t * 0.35, 0), rad * 0.85, ringTag, "light_blue_stained_glass");
            }
            if (t == 8 || t == 20 || t == 34) {
                for (int i = 0; i < 4; i++) {
                    double a = t * 0.35 + i * (Math.PI / 2.0);
                    spawnLightning(lvl, origin.x + Math.cos(a) * 7.5, origin.y, origin.z + Math.sin(a) * 7.5);
                }
                damageAround(lvl, p, origin, 12.0, 12.0f, 1.8);
            }
            if (t % 2 == 0) {
                lvl.sendParticles(BRIGHT_BLUE, origin.x, origin.y + 1.5, origin.z, 6, 3.2, 1.2, 3.2, 0.04);
            }
            if (t == 54) {
                killTag(server, tag);
                killTag(server, ringTag);
                lvl.explode(p, origin.x, origin.y, origin.z, 3.0f, Level.ExplosionInteraction.NONE);
                damageAround(lvl, p, origin, 14.0, 18.0f, 2.4);
            }
        }));
    }

    // =========================================================
    // Skill 1: 3D Ki Wave (Solid Glowing Kamehameha Beam)
    // =========================================================
    private static void startKiWave(ServerPlayer player) {
        MinecraftServer server = player.level().getServer();
        String tag = "rki_kw_" + tickCounter;
        player.sendSystemMessage(Component.literal("§b§lKA... ME... HA... ME..."), true);
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 1.6f, 1.4f);

        TASKS.add(new ActiveTask(player, 48, (t, p) -> {
            ServerLevel lvl = p.level();
            Vec3 eye = p.getEyePosition();
            Vec3 dir = p.getLookAngle().normalize();
            Vec3 hand = eye.add(dir.scale(1.8));

            if (t < 15) {
                if (t == 0) {
                    summonBlockDisplayAt(p, hand.x, hand.y, hand.z, "sea_lantern", tag, -0.35, -0.35, -0.35, 0.7, 0.7, 0.7);
                    summonBlockDisplayAt(p, hand.x, hand.y, hand.z, "light_blue_stained_glass", tag, -0.65, -0.65, -0.65, 1.3, 1.3, 1.3);
                } else if (t == 6) {
                    scaleTag(server, tag, -0.9, -0.9, -0.9, 1.8, 1.8, 1.8, 8);
                }
                lvl.sendParticles(BRIGHT_BLUE, hand.x, hand.y, hand.z, 5, 0.35, 0.35, 0.35, 0.03);
            } else if (t == 15) {
                killTag(server, tag);
                p.sendSystemMessage(Component.literal("§b§lHA!!!"), true);
                lvl.playSound(null, eye.x, eye.y, eye.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 1.8f, 1.25f);
                // Solid segmented 3D laser beam stretching 30 blocks ahead
                for (double d = 1.8; d <= 30.0; d += 2.2) {
                    Vec3 pt = eye.add(dir.scale(d));
                    summonBlockDisplayAt(p, pt.x, pt.y, pt.z, "sea_lantern", tag, -0.65, -0.65, -0.65, 1.3, 1.3, 1.3);
                    summonBlockDisplayAt(p, pt.x, pt.y, pt.z, "light_blue_stained_glass", tag, -1.25, -1.25, -1.25, 2.5, 2.5, 2.5);
                    damageAround(lvl, p, pt, 3.2, 10.0f, 1.4);
                    BlockPos bp = BlockPos.containing(pt);
                    if (!lvl.getBlockState(bp).isAir()) {
                        lvl.explode(p, pt.x, pt.y, pt.z, 3.0f, Level.ExplosionInteraction.TNT);
                        break;
                    }
                }
            } else if (t == 47) {
                killTag(server, tag);
            }
        }));
    }

    // =========================================================
    // Skill 2: 3D Burst Flight + Glowing Energy Contrail Tube
    // =========================================================
    private static void startBurstFlight(ServerPlayer player) {
        MinecraftServer server = player.level().getServer();
        String tag = "rki_fl_" + tickCounter;
        Vec3 dir = player.getLookAngle().normalize();
        player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 90, 0, false, false));
        player.push(dir.x * 2.6, Math.max(0.65, dir.y * 2.2 + 0.35), dir.z * 2.6);
        player.hurtMarked = true;
        player.sendSystemMessage(Component.literal("§b§l⚡ BURST FLIGHT ⚡"), true);
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.FIREWORK_ROCKET_LAUNCH, SoundSource.PLAYERS, 1.5f, 1.25f);

        TASKS.add(new ActiveTask(player, 26, (t, p) -> {
            if (t < 20) {
                summonBlockDisplayAt(p, p.getX(), p.getY() + 0.8, p.getZ(), "light_blue_stained_glass", tag, -0.55, -0.55, -0.55, 1.1, 1.1, 1.1);
                summonBlockDisplayAt(p, p.getX(), p.getY() + 0.8, p.getZ(), "sea_lantern", tag, -0.28, -0.28, -0.28, 0.56, 0.56, 0.56);
            }
            if (t == 25) {
                killTag(server, tag);
            }
        }));
    }

    // =========================================================
    // Skill 3: 3D World Sphere (Spirit Bomb) + Dome + Huge Crater
    // =========================================================
    private static void startSpiritBomb(ServerPlayer player) {
        MinecraftServer server = player.level().getServer();
        String coreTag = "rki_sb_c_" + tickCounter;
        String shellTag = "rki_sb_s_" + tickCounter;
        String domeTag = "rki_sb_d_" + tickCounter;

        player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 180, 0, false, false));
        player.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 180, 3, false, false));
        player.push(0, 0.8, 0);
        player.hurtMarked = true;
        player.sendSystemMessage(Component.literal("§b§l✦ WORLD SPHERE — ĐANG TỤ NĂNG LƯỢNG ✦"), true);
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.ENDER_DRAGON_GROWL, SoundSource.PLAYERS, 1.8f, 0.65f);

        final Vec3[] orbPos = { player.position().add(0, 10.0, 0) };
        final Vec3[] dirHolder = { player.getLookAngle().normalize() };
        final boolean[] exploded = { false };

        summonBlockDisplayAt(player, orbPos[0].x, orbPos[0].y, orbPos[0].z, "sea_lantern", coreTag, -1.0, -1.0, -1.0, 2.0, 2.0, 2.0);
        summonBlockDisplayAt(player, orbPos[0].x, orbPos[0].y, orbPos[0].z, "light_blue_stained_glass", shellTag, -1.6, -1.6, -1.6, 3.2, 3.2, 3.2);

        TASKS.add(new ActiveTask(player, 115, (t, p) -> {
            ServerLevel lvl = p.level();
            if (!exploded[0]) {
                if (t < 50) {
                    double r = 2.0 + (t / 50.0) * 6.5;
                    if (t % 10 == 0) {
                        scaleTag(server, coreTag, -r * 0.5, -r * 0.5, -r * 0.5, r, r, r, 10);
                        scaleTag(server, shellTag, -r * 0.72, -r * 0.72, -r * 0.72, r * 1.44, r * 1.44, r * 1.44, 10);
                    }
                    // Converging bright sparks into the giant sphere
                    for (int i = 0; i < 6; i++) {
                        double a = Math.random() * Math.PI * 2.0;
                        double dist = 8.0 + (50 - t) * 0.35;
                        lvl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME,
                            orbPos[0].x + Math.cos(a) * dist,
                            orbPos[0].y + (Math.random() - 0.4) * 10.0,
                            orbPos[0].z + Math.sin(a) * dist, 1, 0, 0, 0, 0.02);
                    }
                } else {
                    if (t == 50) {
                        dirHolder[0] = p.getLookAngle().normalize();
                        p.sendSystemMessage(Component.literal("§b§l✦ RADIANT NOVA! ✦"), true);
                        lvl.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.WITHER_SPAWN, SoundSource.PLAYERS, 1.8f, 1.0f);
                    }
                    orbPos[0] = orbPos[0].add(dirHolder[0].scale(2.0));
                    String move = String.format(Locale.US, "tp @e[type=minecraft:block_display,tag=%s] %.2f %.2f %.2f", coreTag, orbPos[0].x, orbPos[0].y, orbPos[0].z);
                    cmd(server, move);
                    String move2 = String.format(Locale.US, "tp @e[type=minecraft:block_display,tag=%s] %.2f %.2f %.2f", shellTag, orbPos[0].x, orbPos[0].y, orbPos[0].z);
                    cmd(server, move2);
                    damageAround(lvl, p, orbPos[0], 7.0, 14.0f, 2.0);

                    if (!lvl.getBlockState(BlockPos.containing(orbPos[0])).isAir() || t >= 86) {
                        exploded[0] = true;
                        killTag(server, coreTag);
                        killTag(server, shellTag);

                        // Giant expanding 3D explosion dome + huge spherical crater
                        summonBlockDisplayAt(p, orbPos[0].x, orbPos[0].y, orbPos[0].z, "light_blue_stained_glass", domeTag, -2.5, -2.5, -2.5, 5.0, 5.0, 5.0);
                        scaleTag(server, domeTag, -14.0, -14.0, -14.0, 28.0, 28.0, 28.0, 18);
                        spawnLightning(lvl, orbPos[0].x, orbPos[0].y, orbPos[0].z);
                        lvl.playSound(null, orbPos[0].x, orbPos[0].y, orbPos[0].z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 3.0f, 0.55f);
                        carveSphereCrater(lvl, orbPos[0], 12);
                        damageAround(lvl, p, orbPos[0], 22.0, 55.0f, 3.5);
                    }
                }
            } else if (t == 114) {
                killTag(server, domeTag);
            }
        }));
    }

    private static void carveSphereCrater(ServerLevel level, Vec3 center, int radius) {
        BlockPos c = BlockPos.containing(center);
        int r2 = radius * radius;
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dy = -radius; dy <= radius; dy++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    if (dx * dx + dy * dy + dz * dz <= r2) {
                        BlockPos pos = c.offset(dx, dy, dz);
                        if (!level.getBlockState(pos).isAir() && !level.getBlockState(pos).is(Blocks.BEDROCK)) {
                            level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
                        }
                    }
                }
            }
        }
    }

    // Persistent 3D Blue God Ki Flame Aura around player
    public static void onServerTick(MinecraftServer server) {
        tickCounter++;
        if (tickCounter % 6 == 0) {
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                long until = AWAKENED_UNTIL.getOrDefault(player.getUUID(), 0L);
                if (tickCounter < until) {
                    String aTag = "rki_aura_" + player.getId() + "_" + tickCounter;
                    summonBlockDisplayAt(player, player.getX(), player.getY() + 0.1, player.getZ(),
                        "light_blue_stained_glass", aTag, -0.68, 0.0, -0.68, 1.36, 2.25, 1.36);
                    scaleTag(server, aTag, -0.9, 0.2, -0.9, 1.8, 2.7, 1.8, 6);
                    final String cleanTag = aTag;
                    TASKS.add(new ActiveTask(player, 7, (t, p) -> {
                        if (t == 6) killTag(server, cleanTag);
                    }));
                    player.level().sendParticles(ParticleTypes.SOUL_FIRE_FLAME, player.getX(), player.getY() + 1.0, player.getZ(), 3, 0.45, 0.65, 0.45, 0.03);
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
        BuiltInRegistries.ENTITY_TYPE.getOptional(Identifier.withDefaultNamespace("lightning_bolt")).ifPresent(type -> {
            Entity e = type.create(level, EntitySpawnReason.TRIGGERED);
            if (e != null) { e.setPos(x, y, z); level.addFreshEntity(e); }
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
    private interface TaskRunner { void run(int tick, ServerPlayer player); }

    private static class ActiveTask {
        final ServerPlayer player; final int maxTicks; final TaskRunner runner; int tick = 0;
        ActiveTask(ServerPlayer player, int maxTicks, TaskRunner runner) {
            this.player = player; this.maxTicks = maxTicks; this.runner = runner;
        }
    }
}
