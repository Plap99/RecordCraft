package com.radig.vinylcraft.client.mixin;

import com.radig.vinylcraft.client.render.VinylPlaybackHud;
import com.radig.vinylcraft.client.VinylCraftClient;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Hud.class)
public class HudMixin {

    @Inject(
            method = "extractRenderState",
            at = @At("TAIL")
    )
    private void vinylcraft$extractPlaybackHud(
            GuiGraphicsExtractor graphics,
            CallbackInfo callbackInfo) {

        VinylPlaybackHud.extractRenderState(graphics);
        VinylCraftClient.renderKeyConflictHud(graphics);
    }
}
