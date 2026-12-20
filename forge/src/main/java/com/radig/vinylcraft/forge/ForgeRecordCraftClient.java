package com.radig.vinylcraft.forge;

import com.mojang.blaze3d.platform.InputConstants;
import com.radig.vinylcraft.VinylCraft;
import com.radig.vinylcraft.block.entity.ModBlockEntities;
import com.radig.vinylcraft.client.config.VinylHudConfig;
import com.radig.vinylcraft.client.config.VinylHudSettingsScreen;
import com.radig.vinylcraft.client.library.MusicLibraryConfig;
import com.radig.vinylcraft.client.library.MusicLibraryScreen;
import com.radig.vinylcraft.client.music.RecordedAlbumStore;
import com.radig.vinylcraft.client.render.AlbumFrameBlockEntityRenderer;
import com.radig.vinylcraft.client.render.VinylPlayerBlockEntityRenderer;
import com.radig.vinylcraft.client.render.VinylPlayerButtonModel;
import com.radig.vinylcraft.client.render.VinylPlayerTonearmModel;
import com.radig.vinylcraft.client.render.VinylRecorderBlockEntityRenderer;
import com.radig.vinylcraft.client.render.VinylRecorderTonearmModel;
import com.radig.vinylcraft.client.render.becoya.BecoyaAccessoriesLayer;
import com.radig.vinylcraft.client.render.becoya.BecoyaAccessoryModel;
import com.radig.vinylcraft.client.sound.DiscmanSoundManager;
import com.radig.vinylcraft.client.sound.VinylPlayerSoundManager;
import com.radig.vinylcraft.item.HeadphonesItem;
import com.radig.vinylcraft.item.ModItems;
import com.radig.vinylcraft.item.VinylData;
import com.radig.vinylcraft.music.AlbumData;
import com.radig.vinylcraft.music.ModAlbums;
import com.radig.vinylcraft.platform.RecordCraftClientNetworking;
import com.radig.vinylcraft.recorder.VinylRecorderClientBridge;
import com.radig.vinylcraft.sound.VinylPlayerAudioBridge;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.core.Registry;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.event.TickEvent;

public final class ForgeRecordCraftClient {
    private static final KeyMapping.Category CATEGORY = KeyMapping.Category.register(VinylCraft.id("vinylcraft"));
    private static final KeyMapping OPEN_HUD = new KeyMapping(
            "key.vinylcraft.open_hud_settings", InputConstants.KEY_F6, CATEGORY);
    private static final KeyMapping OPEN_LIBRARY = new KeyMapping(
            "key.vinylcraft.open_library", InputConstants.KEY_F7, CATEGORY);

    private ForgeRecordCraftClient() {
    }

    public static void initialize() {
        com.radig.vinylcraft.recorder.DiscmanClientBridge.setOpenScreen(() -> {
            var client = net.minecraft.client.Minecraft.getInstance();
            if (client.gui.screen() == null) {
                client.gui.setScreen(new com.radig.vinylcraft.client.discman.DiscmanScreen());
            }
        });
        RecordCraftClientNetworking.install(ForgeRecordCraftNetworking::sendToServer);
        RecordedAlbumStore.load();
        MusicLibraryConfig.load();
        VinylHudConfig.load();

        VinylRecorderClientBridge.setOpenScreenHandler(pos -> {
            Minecraft client = Minecraft.getInstance();
            if (client.gui.screen() == null)
                client.gui.setScreen(new com.radig.vinylcraft.client.recorder.VinylRecorderScreen(pos));
        });
        VinylRecorderClientBridge.setOpenAlbumInfoHandler(pos -> {
            Minecraft client = Minecraft.getInstance();
            if (client.gui.screen() == null)
                client.gui.setScreen(new com.radig.vinylcraft.client.recorder.VinylAlbumInfoScreen(pos));
        });
        VinylRecorderClientBridge.setCloneAlbumHandler(RecordedAlbumStore::cloneAlbumAsIndependent);
        VinylPlayerAudioBridge.setClientTicker(VinylPlayerSoundManager::tickPlayer);

        RegisterKeyMappingsEvent.BUS.addListener(event -> {
            event.register(OPEN_HUD);
            event.register(OPEN_LIBRARY);
        });
        TickEvent.ClientTickEvent.Post.BUS.addListener(event -> {
            Minecraft client = Minecraft.getInstance();
            while (OPEN_HUD.consumeClick()) {
                if (client.gui.screen() == null) client.gui.setScreen(new VinylHudSettingsScreen());
            }
            while (OPEN_LIBRARY.consumeClick()) {
                if (client.gui.screen() == null) client.gui.setScreen(new MusicLibraryScreen());
            }
            DiscmanSoundManager.tick(client);
        });
        ItemTooltipEvent.BUS.addListener(event -> appendVinylTooltip(event));
        EntityRenderersEvent.RegisterLayerDefinitions.BUS.addListener(event -> {
            event.registerLayerDefinition(VinylPlayerBlockEntityRenderer.TONEARM_LAYER, VinylPlayerTonearmModel::createLayer);
            event.registerLayerDefinition(VinylPlayerBlockEntityRenderer.BUTTON_LAYER, VinylPlayerButtonModel::createLayer);
            event.registerLayerDefinition(VinylRecorderBlockEntityRenderer.TONEARM_LAYER, VinylRecorderTonearmModel::createLayer);
            event.registerLayerDefinition(BecoyaAccessoriesLayer.DISCMAN_LAYER, BecoyaAccessoryModel::createDiscmanLayer);
            event.registerLayerDefinition(BecoyaAccessoriesLayer.HEADPHONES_LAYER, BecoyaAccessoryModel::createHeadphonesLayer);
            event.registerLayerDefinition(BecoyaAccessoriesLayer.CABLE_LAYER, BecoyaAccessoryModel::createCableLayer);
        });
        registerBlockEntityRenderer(VinylCraft.id("vinyl_player"), VinylPlayerBlockEntityRenderer::new);
        registerBlockEntityRenderer(VinylCraft.id("vinyl_recorder"), VinylRecorderBlockEntityRenderer::new);
        registerBlockEntityRenderer(VinylCraft.id("album_frame"), AlbumFrameBlockEntityRenderer::new);
        EntityRenderersEvent.AddLayers.BUS.addListener(event -> {
            for (var modelType : event.getModelTypes()) {
                var renderer = event.getPlayerRenderer(modelType);
                if (renderer instanceof net.minecraft.client.renderer.entity.player.AvatarRenderer<?> avatarRenderer)
                    avatarRenderer.addLayer(new BecoyaAccessoriesLayer(avatarRenderer, event.getEntityModels()));
            }
        });
    }

    private static <T extends BlockEntity, S extends BlockEntityRenderState> void registerBlockEntityRenderer(
            net.minecraft.resources.Identifier id, BlockEntityRendererProvider<T, S> provider) {
        Registry.register(BuiltInClientRegistries.BLOCK_ENTITY_RENDERER, id, provider);
    }
    private static void appendVinylTooltip(ItemTooltipEvent event) {
        var stack = event.getItemStack();
        var lines = event.getToolTip();
        if (stack.is(ModItems.DISCMAN)) {
            lines.add(Component.translatable("screen.recordcraft.player_portable").withStyle(ChatFormatting.GRAY));
            return;
        }
        if (stack.getItem() instanceof HeadphonesItem) {
            lines.add(Component.translatable("screen.recordcraft.headphones_stereo").withStyle(ChatFormatting.GRAY));
            return;
        }
        if (!stack.is(ModItems.BLANK_VINYL)) return;
        String albumId = VinylData.getAlbumId(stack);
        if (albumId == null) {
            lines.add(Component.translatable("screen.recordcraft.unrecorded").withStyle(ChatFormatting.GRAY));
            lines.add(Component.translatable("screen.recordcraft.unrecorded_hint").withStyle(ChatFormatting.DARK_GRAY));
            return;
        }
        AlbumData album = ModAlbums.get(albumId);
        if (album == null) {
            lines.add(Component.translatable("screen.recordcraft.album_unavailable").withStyle(ChatFormatting.RED));
            return;
        }
        if (album.artist() != null && !album.artist().isBlank())
            lines.add(Component.literal(album.artist()).withStyle(ChatFormatting.GRAY));
        int tracks = album.trackCount();
        lines.add(Component.literal(Component.translatable(tracks == 1 ? "screen.recordcraft.tracks.one" : "screen.recordcraft.tracks.many", tracks).getString()).withStyle(ChatFormatting.DARK_GRAY));
        long totalSeconds = album.totalDurationMillis() / 1000L;
        lines.add(Component.literal(String.format("%02d:%02d", totalSeconds / 60L, totalSeconds % 60L))
                .withStyle(ChatFormatting.DARK_GRAY));
        int wallSize = VinylData.getWallSize(stack);
        lines.add(Component.literal(Component.translatable("screen.recordcraft.frame", wallSize, wallSize).getString()).withStyle(ChatFormatting.DARK_GRAY));
    }
}
