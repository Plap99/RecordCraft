package com.radig.vinylcraft.player;

import com.radig.vinylcraft.item.DiscmanData;
import com.radig.vinylcraft.item.HeadphonesItem;
import com.radig.vinylcraft.item.ModItems;
import com.radig.vinylcraft.item.VinylData;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** Server-side creative shortcuts for the same equipment slots used in survival. */
public final class CreativeBecoyaEquipment {
    public enum Slot { HEADPHONES, DISCMAN, VINYL }

    private CreativeBecoyaEquipment() {}

    public static boolean equip(Player player, InteractionHand hand, Slot slot) {
        if (!player.getAbilities().instabuild || player.level().isClientSide()) return false;
        if (!(player instanceof DiscmanEquipmentHolder holder)) return false;
        var equipment = holder.vinylcraft$getDiscmanEquipment();
        ItemStack held = player.getItemInHand(hand);
        int index = switch (slot) {
            case HEADPHONES -> DiscmanEquipmentHolder.HEADPHONES_SLOT;
            case DISCMAN -> DiscmanEquipmentHolder.DISCMAN_SLOT;
            case VINYL -> DiscmanEquipmentHolder.VINYL_SLOT;
        };
        boolean valid = switch (slot) {
            case HEADPHONES -> held.getItem() instanceof HeadphonesItem;
            case DISCMAN -> DiscmanData.isDiscman(held);
            case VINYL -> DiscmanEquipment.hasDiscman(player)
                    && held.is(ModItems.BLANK_VINYL) && VinylData.hasAlbum(held);
        };
        if (!valid || !equipment.getItem(index).isEmpty()) return false;
        equipment.setItem(index, held.copyWithCount(1));
        equipment.setChanged();
        player.inventoryMenu.broadcastFullState();
        if (player.containerMenu != player.inventoryMenu) player.containerMenu.broadcastFullState();
        return true;
    }
}