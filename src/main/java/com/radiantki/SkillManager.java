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
    private static final DustParticleOptions CYAN_DUST = new DustParticleOptions(0x2EC5FF, 1.5f);
    private static final DustParticleOptions BRIGHT_BLUE = new DustParticleOptions(0xC2F5FF, 2.0f);

    private static final Map<UUID, Integer> SELECTED = new HashMap<>();
    private static final Map<UUID, Long> AWAKENED_UNTIL = new HashMap<>();
    private static final Map<UUID, String> AURA_TAG = new HashMap<>();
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

    private static String quatFromZ(Vec3 d) {
        double dot = d.z;
        if (dot > 0.9999) return "[0f,0f,0f,1f]";
        if (dot < -0.9999) return "[0f,1f,0f,0f]";
        double qx = -d.y;
        double qy = d.x;
        double qw = 1.0 + dot;
        double len = Math.sqrt(qx * qx + qy * qy + qw * qw);
        return String.format(Locale.ROOT, "[%.4ff,%.4ff,0f,%.4ff]", qx / len, qy / len, qw / len);
    }

    private static String spawnVfxQuat(ServerLevel level, String itemId, double x, double y, double z,
                                       float sx, float sy, float sz, String quat, String prefix) {
        String tag = nextTag(prefix);
        String cmd = String.format(Locale.ROOT,
                "summon minecraft:item_display %s %s %s {Tags:[\"rki_vfx\",\"%s\"],"
                        + "item:{id:\"radiantki:%s\",count:1},billboard:\"fixed\","
                        + "brightness:{block:15,sky:15},view_range:6.0f,"
                        + "transformation:{left_rotation:%s,right_rotation:[0f,0f,0f,1f],"
                        + "translation:[0f,0f,0f],scale:[%.3ff,%.3ff,%.3ff]}}",
                fmt(x), fmt(y), fmt(z), tag, itemId, quat, sx, sy, sz);
        runCmd(level, cmd);
        return tag;
    }

    private static String spawnVfx(ServerLevel level, String itemId, double x, double y, double z,
                                   float sx, float sy, float sz, double rotYDeg, String prefix) {
        return spawnVfxQuat(level, itemId, x, y, z, sx, sy, sz, quatY(rotYDeg), prefix);
    }

    private static void animVfxQuat(ServerLevel level, String tag, float sx, float sy, float sz,
                                    String quat, int interpTicks) {
        String cmd = String.format(Locale.ROOT,
                "execute as @e[type=minecraft:item_display,tag=%s,limit=1] run data merge entity @s "
                        + "{start_interpolation:0,interpolation_duration:%d,"
                        + "transformation:{left_rotation:%s,right_rotation:[0f,0f,0f,1f],"
                        + "translation:[0f,0f,0f],scale:[%.3ff,%.3ff,%.3ff]}}",
                tag, interpTicks, quat, sx, sy, sz);
        runCmd(level, cmd);
    }

    private static void animVfx(ServerLevel level, String tag, float sx, float sy, float sz,
                                double rotYDeg, int interpTicks) {
        animVfxQuat(level, tag, sx, sy, sz, quatY(rotYDeg), interpTicks);
    }

    private static void moveVfx(ServerLevel level, String tag, double x, double y, double z) {
        runCmd(level, String.format(Locale.ROOT,
                "tp @e[type=minecraft:item_display,tag=%s,limit=1] %s %s %s",
                tag, fmt(x), fmt(y), fmt(z)));
    }

    private static void killVfx(ServerLevel level, String tag) {
        if (tag != null) runCmd(level, "kill @e[type=minecraft:item_display,tag=" + tag + "]");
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

        String oldAura = AURA_TAG.remove(player.getUUID());
        if (oldAura != null) killVfx(level, oldAura);
        String newAura = spawnVfx(level, "vfx_aura_flame", player.getX(), player.getY() + 1.0, player.getZ(),
                2.0f, 2.7f, 2.0f, 0, "paura");
        AURA_TAG.put(player.getUUID(), newAura);

        player.sendSystemMessage(Component.literal("§b§l✦ GOD KI AWAKENING ✦"), true);
        level.playSound(null, origin.x, origin.y, origin.z, SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 2.0f, 1.1f);
        level.playSound(null, origin.x, origin.y, origin.z, SoundEvents.ENDER_DRAGON_GROWL, SoundSource.PLAYERS, 1.2f, 1.3f);

        String craterTag = spawnVfx(level, "vfx_ground_crater", origin.x, origin.y + 0.08, origin.z,
                1.5f, 1.0f, 1.5f, 0, "crater");
        String pillarTag = spawnVfx(level, "vfx_pillar_beam", origin.x, origin.y + 15.0, origin.z,
                1.2f, 34.0f, 1.2f, 0, "pillar");
        String ringLow = spawnVfx(level, "vfx_shockwave_ring", origin.x, origin.y + 2.2, origin.z,
                2.5f, 1.0f, 2.5f, 0, "rlow");
        String ringMid = spawnVfx(level, "vfx_shockwave_ring", origin.x, origin.y + 9.0, origin.z,
                3.0f, 1.0f, 3.0f, 45, "rmid");
        String ringTop = spawnVfx(level, "vfx_shockwave_ring", origin.x, origin.y + 16.5, origin.z,
                2.8f, 1.0f, 2.8f, 90, "rtop");

        final List<String> arcTags = new ArrayList<>();

        TASKS.add(new ActiveTask(player, 70, (t, p) -> {
            ServerLevel lvl = p.level();
            if (t == 1) {
                animVfx(lvl, craterTag, 14.0f, 1.0f, 14.0f, 60, 10);
                animVfx(lvl, pillarTag, 6.4f, 40.0f, 6.4f, 45, 8);
                animVfx(lvl, ringLow, 11.5f, 1.0f, 11.5f, 120, 12);
                animVfx(lvl, ringMid, 13.0f, 1.0f, 13.0f, 180, 14);
                animVfx(lvl, ringTop, 10.5f, 1.0f, 10.5f, 220, 16);
            } else if (t == 22) {
                animVfx(lvl, craterTag, 17.5f, 1.0f, 17.5f, 180, 20);
                animVfx(lvl, pillarTag, 7.2f, 42.0f, 7.2f, 135, 20);
                animVfx(lvl, ringLow, 15.0f, 1.0f, 15.0f, 260, 20);
                animVfx(lvl, ringMid, 16.5f, 1.0f, 16.5f, 320, 20);
                animVfx(lvl, ringTop, 13.5f, 1.0f, 13.5f, 360, 20);
            } else if (t == 50) {
                animVfx(lvl, craterTag, 0.2f, 1.0f, 0.2f, 300, 18);
                animVfx(lvl, pillarTag, 0.1f, 42.0f, 0.1f, 240, 18);
                animVfx(lvl, ringLow, 0.2f, 1.0f, 0.2f, 360, 16);
                animVfx(lvl, ringMid, 0.2f, 1.0f, 0.2f, 360, 16);
                animVfx(lvl, ringTop, 0.2f, 1.0f, 0.2f, 360, 16);
            }
            if (t == 4 || t == 16 || t == 30 || t == 44) {
                for (int i = 0; i < 4; i++) {
                    double a = t * 0.35 + i * (Math.PI / 2.0);
                    double r = 5.5 + (i % 2) * 1.8;
                    arcTags.add(spawnVfx(lvl, "vfx_lightning_arc",
                            origin.x + Math.cos(a) * r, origin.y + 3.0, origin.z + Math.sin(a) * r,
                            3.6f, 6.2f, 3.6f, Math.toDegrees(a), "arc"));
                }
                damageAround(lvl, p, origin, 11.0, 10.0f, 1.7);
            }
            if (t == 12 || t == 26 || t == 38 || t == 52) {
                for (String a : arcTags) killVfx(lvl, a);
                arcTags.clear();
            }
            if (t % 3 == 0) {
                lvl.sendParticles(BRIGHT_BLUE, origin.x, origin.y + 2.0, origin.z, 5, 2.2, 3.0, 2.2, 0.04);
            }
            if (t == 69) {
                lvl.explode(p, origin.x, origin.y, origin.z, 2.4f, Level.ExplosionInteraction.NONE);
                damageAround(lvl, p, origin, 13.0, 16.0f, 2.2);
                killVfx(lvl, craterTag);
                killVfx(lvl, pillarTag);
                killVfx(lvl, ringLow);
                killVfx(lvl, ringMid);
                killVfx(lvl, ringTop);
                for (String a : arcTags) killVfx(lvl, a);
            }
        }));
    }

    private static void startKiWave(ServerPlayer player) {
        ServerLevel level = player.level();
        player.sendSystemMessage(Component.literal("§b§lKA... ME... HA... ME..."), true);
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 1.5f, 1.4f);

        Vec3 startHand = player.getEyePosition().add(player.getLookAngle().normalize().scale(1.4));
        String chargeTag = spawnVfx(level, "vfx_spirit_orb", startHand.x, startHand.y, startHand.z,
                0.35f, 0.35f, 0.35f, 0, "kiorb");
        final String[] beamTag = {null};
        final String[] muzzleRing = {null};
        final String[] midRing = {null};

        TASKS.add(new ActiveTask(player, 48, (t, p) -> {
            ServerLevel lvl = p.level();
            Vec3 eye = p.getEyePosition();
            Vec3 dir = p.getLookAngle().normalize();
            Vec3 hand = eye.add(dir.scale(1.4));
            String q = quatFromZ(dir);

            if (t < 15) {
                moveVfx(lvl, chargeTag, hand.x, hand.y, hand.z);
                float s = 0.4f + t * 0.12f;
                animVfx(lvl, chargeTag, s, s, s, t * 22.0, 2);
                lvl.sendParticles(CYAN_DUST, hand.x, hand.y, hand.z, 3, 0.25, 0.25, 0.25, 0.02);
            } else {
                double beamLen = 34.0;
                Vec3 hitPos = hand.add(dir.scale(beamLen));
                for (double d = 1.0; d <= 34.0; d += 1.0) {
                    Vec3 pt = hand.add(dir.scale(d));
                    if (!lvl.getBlockState(BlockPos.containing(pt)).isAir()) {
                        beamLen = d;
                        hitPos = pt;
                        break;
                    }
                }
                if (t == 15) {
                    p.sendSystemMessage(Component.literal("§b§lHA!!!"), true);
                    lvl.playSound(null, eye.x, eye.y, eye.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 1.8f, 1.35f);
                    beamTag[0] = spawnVfxQuat(lvl, "vfx_kame_beam", hand.x, hand.y, hand.z,
                            2.1f, 2.1f, (float) beamLen, q, "kbeam");
                    muzzleRing[0] = spawnVfxQuat(lvl, "vfx_shockwave_ring",
                            hand.x + dir.x * 1.4, hand.y + dir.y * 1.4, hand.z + dir.z * 1.4,
                            3.2f, 1.0f, 3.2f, quatFromZ(new Vec3(0, 1, 0)), "kmuzzle");
                    midRing[0] = spawnVfxQuat(lvl, "vfx_shockwave_ring",
                            hand.x + dir.x * 5.0, hand.y + dir.y * 5.0, hand.z + dir.z * 5.0,
                            4.0f, 1.0f, 4.0f, q, "kmid");
                } else if (beamTag[0] != null) {
                    moveVfx(lvl, beamTag[0], hand.x, hand.y, hand.z);
                    float thickness = 2.0f + (float) Math.sin(t * 0.9) * 0.35f;
                    animVfxQuat(lvl, beamTag[0], thickness, thickness, (float) beamLen, q, 1);
                    moveVfx(lvl, chargeTag, hand.x, hand.y, hand.z);
                    animVfx(lvl, chargeTag, 2.6f + (float) Math.sin(t * 0.7) * 0.3f, 2.6f, 2.6f, t * 25.0, 1);
                }
                if (t % 3 == 0) {
                    for (double d = 2.0; d <= beamLen; d += 2.5) {
                        damageAround(lvl, p, hand.add(dir.scale(d)), 2.8, 7.0f, 0.9);
                    }
                    lvl.sendParticles(BRIGHT_BLUE, hitPos.x, hitPos.y, hitPos.z, 8, 0.8, 0.8, 0.8, 0.04);
                }
                if (t == 28 || t == 42) {
                    lvl.explode(p, hitPos.x, hitPos.y, hitPos.z, 2.6f, Level.ExplosionInteraction.TNT);
                }
                if (t == 47) {
                    killVfx(lvl, beamTag[0]);
                    killVfx(lvl, chargeTag);
                    killVfx(lvl, muzzleRing[0]);
                    killVfx(lvl, midRing[0]);
                }
            }
        }));
    }

    private static void startBurstFlight(ServerPlayer player) {
        ServerLevel level = player.level();
        Vec3 dir = player.getLookAngle().normalize();
        player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 80, 0, false, false));
        player.push(dir.x * 2.5, Math.max(0.6, dir.y * 2.2 + 0.3), dir.z * 2.5);
        player.hurtMarked = true;
        player.sendSystemMessage(Component.literal("§b§l⚡ BURST FLIGHT ⚡"), true);
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.FIREWORK_ROCKET_LAUNCH, SoundSource.PLAYERS, 1.5f, 1.3f);

        String ringTag = spawnVfx(level, "vfx_shockwave_ring", player.getX(), player.getY() + 0.8, player.getZ(),
                1.0f, 1.0f, 1.0f, 0, "flyring");
        animVfx(level, ringTag, 7.0f, 1.0f, 7.0f, 180, 10);
        String trailTag = spawnVfxQuat(level, "vfx_flight_trail", player.getX(), player.getY() + 0.9, player.getZ(),
                1.3f, 1.3f, 12.0f, quatFromZ(dir.scale(-1.0)), "ftrail");

        TASKS.add(new ActiveTask(player, 26, (t, p) -> {
            ServerLevel lvl = p.level();
            Vec3 vel = p.getDeltaMovement();
            Vec3 back = vel.lengthSqr() > 0.01 ? vel.normalize().scale(-1.0) : p.getLookAngle().normalize().scale(-1.0);
            moveVfx(lvl, trailTag, p.getX(), p.getY() + 0.9, p.getZ());
            animVfxQuat(lvl, trailTag, 1.3f, 1.3f, 11.0f, quatFromZ(back), 2);
            lvl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, p.getX(), p.getY() + 0.7, p.getZ(), 3, 0.25, 0.25, 0.25, 0.02);
            if (t == 25) {
                killVfx(lvl, ringTag);
                killVfx(lvl, trailTag);
            }
        }));
    }

    private static void startSpiritBomb(ServerPlayer player) {
        ServerLevel level = player.level();
        player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 170, 0, false, false));
        player.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 170, 3, false, false));
        player.push(0, 0.8, 0);
        player.hurtMarked = true;
        player.sendSystemMessage(Component.literal("§b§l✦ ĐANG TỤ QUẢ CẦU KÊNH KHI... ✦"), true);
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.ENDER_DRAGON_GROWL, SoundSource.PLAYERS, 1.5f, 0.7f);

        final Vec3[] orbPos = {player.position().add(0, 9.5, 0)};
        final Vec3[] dirHolder = {player.getLookAngle().normalize()};
        final boolean[] done = {false};

        String orbTag = spawnVfx(level, "vfx_spirit_orb", orbPos[0].x, orbPos[0].y, orbPos[0].z,
                1.6f, 1.6f, 1.6f, 0, "sb");

        TASKS.add(new ActiveTask(player, 100, (t, p) -> {
            if (done[0]) return;
            ServerLevel lvl = p.level();
            if (t < 56) {
                orbPos[0] = p.position().add(0, 9.5, 0);
                moveVfx(lvl, orbTag, orbPos[0].x, orbPos[0].y, orbPos[0].z);
                float scale = 1.6f + (t / 56.0f) * 9.5f;
                if (t % 3 == 0) animVfx(lvl, orbTag, scale, scale, scale, t * 12.0, 3);
                for (int i = 0; i < 6; i++) {
                    double a = Math.random() * Math.PI * 2.0;
                    double r = 7.0 + Math.random() * 14.0;
                    double y = p.getY() + Math.random() * 6.0;
                    lvl.sendParticles(BRIGHT_BLUE, p.getX() + Math.cos(a) * r, y, p.getZ() + Math.sin(a) * r, 1, 0, 0.4, 0, 0.05);
                }
            } else {
                if (t == 56) {
                    dirHolder[0] = p.getLookAngle().normalize();
                    p.sendSystemMessage(Component.literal("§b§l✦ RADIANT NOVA! ✦"), true);
                    lvl.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.WITHER_SPAWN, SoundSource.PLAYERS, 1.6f, 1.15f);
                }
                orbPos[0] = orbPos[0].add(dirHolder[0].scale(2.2));
                moveVfx(lvl, orbTag, orbPos[0].x, orbPos[0].y, orbPos[0].z);
                damageAround(lvl, p, orbPos[0], 6.5, 14.0f, 2.0);
                BlockPos bp = BlockPos.containing(orbPos[0]);
                if (!lvl.getBlockState(bp).isAir() || t == 99) {
                    Vec3 hit = orbPos[0];
                    lvl.explode(p, hit.x, hit.y, hit.z, 9.5f, Level.ExplosionInteraction.TNT);
                    spawnLightning(lvl, hit.x, hit.y, hit.z);
                    damageAround(lvl, p, hit, 20.0, 48.0f, 3.2);
                    killVfx(lvl, orbTag);

                    String ic = spawnVfx(lvl, "vfx_ground_crater", hit.x, hit.y + 0.2, hit.z, 2.5f, 1.0f, 2.5f, 0, "impcr");
                    String ip = spawnVfx(lvl, "vfx_pillar_beam", hit.x, hit.y + 18.0, hit.z, 2.8f, 36.0f, 2.8f, 0, "imppi");
                    String ir = spawnVfx(lvl, "vfx_shockwave_ring", hit.x, hit.y + 0.8, hit.z, 2.0f, 1.0f, 2.0f, 0, "impri");
                    animVfx(lvl, ic, 22.0f, 1.0f, 22.0f, 180, 20);
                    animVfx(lvl, ip, 9.5f, 44.0f, 9.5f, 90, 18);
                    animVfx(lvl, ir, 28.0f, 1.0f, 28.0f, 180, 22);

                    TASKS.add(new ActiveTask(p, 44, (kt, kp) -> {
                        if (kt == 43) {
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
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            UUID uid = player.getUUID();
            long until = AWAKENED_UNTIL.getOrDefault(uid, 0L);
            String aura = AURA_TAG.get(uid);
            if (tickCounter < until) {
                if (aura != null && tickCounter % 2 == 0) {
                    moveVfx(player.level(), aura, player.getX(), player.getY() + 1.1, player.getZ());
                    if (tickCounter % 6 == 0) {
                        float p = 2.0f + (float) Math.sin(tickCounter * 0.4) * 0.25f;
                        animVfx(player.level(), aura, p, 2.8f + (float) Math.cos(tickCounter * 0.35) * 0.2f, p, (tickCounter * 6) % 360, 4);
                    }
                }
                if (tickCounter % 5 == 0) {
                    player.level().sendParticles(ParticleTypes.SOUL_FIRE_FLAME, player.getX(), player.getY() + 0.85, player.getZ(), 2, 0.45, 0.65, 0.45, 0.03);
                }
            } else if (aura != null) {
                killVfx(player.level(), aura);
                AURA_TAG.remove(uid);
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
