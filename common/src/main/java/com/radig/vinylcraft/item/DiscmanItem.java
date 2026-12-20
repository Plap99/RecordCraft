package com.radig.vinylcraft.item;

import com.radig.vinylcraft.player.DiscmanEquipment;
import com.radig.vinylcraft.player.CreativeBecoyaEquipment;
import com.radig.vinylcraft.recorder.DiscmanClientBridge;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;

/** Reproductor portátil de Becoya's Module. */
public final class DiscmanItem extends Item {
    public DiscmanItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (player.getAbilities().instabuild) {
            if (DiscmanEquipment.hasDiscman(player)) {
                if (level.isClientSide()) DiscmanClientBridge.open();
            } else if (!level.isClientSide()) {
                CreativeBecoyaEquipment.equip(player, hand, CreativeBecoyaEquipment.Slot.DISCMAN);
            }
            return InteractionResult.SUCCESS;
        }
        if (!level.isClientSide()) {
            player.sendOverlayMessage(Component.translatable("message.recordcraft.equip_discman"));
        }
        return InteractionResult.SUCCESS;
    }
}