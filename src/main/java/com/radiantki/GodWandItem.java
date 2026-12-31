package com.radiantki;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
public class GodWandItem extends Item {
    private final boolean isSelectorWand;
    private final int fixedSkillId;
    public GodWandItem(Properties properties, boolean isSelectorWand, int fixedSkillId) {
        super(properties);
        this.isSelectorWand = isSelectorWand;
        this.fixedSkillId = fixedSkillId;
    }
    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (!level.isClientSide() && player instanceof ServerPlayer serverPlayer) {
            if (isSelectorWand) {
                if (player.isShiftKeyDown()) {
                    int next = SkillManager.cycleSkill(serverPlayer);
                    serverPlayer.sendSystemMessage(Component.literal("§b[Radiant Ki] §fChon: " + SkillManager.SKILL_NAMES[next]), true);
                } else {
                    SkillManager.castSkill(serverPlayer, SkillManager.getSelectedSkill(serverPlayer));
                }
            } else {
                SkillManager.castSkill(serverPlayer, fixedSkillId);
            }
        }
        return InteractionResult.SUCCESS;
    }
}
