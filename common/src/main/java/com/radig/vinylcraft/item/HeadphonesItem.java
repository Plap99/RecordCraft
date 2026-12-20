package com.radig.vinylcraft.item;

import com.radig.vinylcraft.player.CreativeBecoyaEquipment;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.item.Item;

/** Audífonos independientes de Becoya's Module. */
public final class HeadphonesItem extends Item {

    private final String colorName;
    private final int colorRgb;

    public HeadphonesItem(Properties properties, String colorName, int colorRgb) {
        super(properties);
        this.colorName = colorName;
        this.colorRgb = colorRgb;
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (!player.getAbilities().instabuild) return super.use(level, player, hand);
        if (!level.isClientSide()) {
            CreativeBecoyaEquipment.equip(player, hand, CreativeBecoyaEquipment.Slot.HEADPHONES);
        }
        return InteractionResult.SUCCESS;
    }

    public String colorName() {
        return colorName;
    }

    public int colorRgb() {
        return colorRgb;
    }
}
