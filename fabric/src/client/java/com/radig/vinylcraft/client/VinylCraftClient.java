package com.radig.vinylcraft.client;

import com.radig.vinylcraft.VinylCraft;
import com.radig.vinylcraft.block.entity.ModBlockEntities;
import com.radig.vinylcraft.client.render.VinylPlayerBlockEntityRenderer;
import com.radig.vinylcraft.client.config.VinylHudConfig;
import com.radig.vinylcraft.client.config.VinylHudSettingsScreen;
import com.radig.vinylcraft.client.render.VinylPlayerTonearmModel;
import com.radig.vinylcraft.client.render.VinylPlayerButtonModel;
import com.radig.vinylcraft.client.render.VinylRecorderBlockEntityRenderer;
import com.radig.vinylcraft.client.render.VinylRecorderTonearmModel;
import com.radig.vinylcraft.client.render.AlbumFrameBlockEntityRenderer;
import com.radig.vinylcraft.client.render.becoya.BecoyaAccessoriesLayer;
import com.radig.vinylcraft.client.render.becoya.BecoyaAccessoryModel;
import com.radig.vinylcraft.client.sound.VinylPlayerSoundManager;
import com.radig.vinylcraft.item.HeadphonesItem;
import com.radig.vinylcraft.client.sound.DiscmanSoundManager;
import com.radig.vinylcraft.client.music.RecordedAlbumStore;
import com.radig.vinylcraft.sound.VinylPlayerAudioBridge;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityRenderLayerRegistrationCallback;

import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.client.core.registries.ClientRegistries;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;

import com.radig.vinylcraft.item.ModItems;
import com.radig.vinylcraft.item.VinylData;
import com.radig.vinylcraft.music.AlbumData;
import com.radig.vinylcraft.music.ModAlbums;

import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

import java.nio.file.Path;

import com.radig.vinylcraft.client.library.MusicLibraryEntry;
import com.radig.vinylcraft.client.library.MusicLibraryScanner;

import com.radig.vinylcraft.client.library.AudioMetadata;
import com.radig.vinylcraft.client.library.AudioMetadataReader;

import com.radig.vinylcraft.client.library.MusicLibraryConfig;

import com.mojang.blaze3d.platform.InputConstants;
import com.radig.vinylcraft.client.library.MusicLibraryScreen;
import com.radig.vinylcraft.client.recorder.VinylRecorderScreen;
import com.radig.vinylcraft.client.recorder.VinylAlbumInfoScreen;
import com.radig.vinylcraft.recorder.VinylRecorderClientBridge;
import com.radig.vinylcraft.platform.RecordCraftClientNetworking;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;

public class VinylCraftClient implements ClientModInitializer {
    public static void renderKeyConflictHud(net.minecraft.client.gui.GuiGraphicsExtractor graphics) {
        com.radig.vinylcraft.client.render.KeyConflictHud.render(graphics,
                net.minecraft.client.Minecraft.getInstance(), OPEN_HUD_SETTINGS_KEY, OPEN_LIBRARY_KEY);
    }

    @Override
    public void onInitializeClient() {
        com.radig.vinylcraft.recorder.DiscmanClientBridge.setOpenScreen(() -> {
            var client = net.minecraft.client.Minecraft.getInstance();
            if (client.gui.screen() == null) {
                client.gui.setScreen(new com.radig.vinylcraft.client.discman.DiscmanScreen());
            }
        });
        RecordCraftClientNetworking.install(net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking::send);

        RecordedAlbumStore.load();
        registerVinylTooltips();
        MusicLibraryConfig.load();
        VinylHudConfig.load();

        VinylRecorderClientBridge.setOpenScreenHandler(
                pos -> {
                    var client = net.minecraft.client.Minecraft.getInstance();

                    if (client.gui.screen() == null) {
                        client.gui.setScreen(
                                new VinylRecorderScreen(pos)
                        );
                    }
                }
        );

        VinylRecorderClientBridge.setOpenAlbumInfoHandler(pos -> {
            var client = net.minecraft.client.Minecraft.getInstance();
            if (client.gui.screen() == null) {
                client.gui.setScreen(new VinylAlbumInfoScreen(pos));
            }
        });


        VinylRecorderClientBridge.setCloneAlbumHandler(
                RecordedAlbumStore::cloneAlbumAsIndependent
        );

        ModelLayerRegistry.registerModelLayer(
                VinylPlayerBlockEntityRenderer.TONEARM_LAYER,
                VinylPlayerTonearmModel::createLayer
        );

        ModelLayerRegistry.registerModelLayer(
                VinylPlayerBlockEntityRenderer.BUTTON_LAYER,
                VinylPlayerButtonModel::createLayer
        );

        ModelLayerRegistry.registerModelLayer(
                VinylRecorderBlockEntityRenderer.TONEARM_LAYER,
                VinylRecorderTonearmModel::createLayer
        );

        /*
         * Becoya's Module: modelos realmente unidos al avatar.
         * Al usar un RenderLayer de jugador se ven tanto en tercera persona
         * como en la vista previa del inventario.
         */
        ModelLayerRegistry.registerModelLayer(
                BecoyaAccessoriesLayer.DISCMAN_LAYER,
                BecoyaAccessoryModel::createDiscmanLayer
        );

        ModelLayerRegistry.registerModelLayer(
                BecoyaAccessoriesLayer.HEADPHONES_LAYER,
                BecoyaAccessoryModel::createHeadphonesLayer
        );

        ModelLayerRegistry.registerModelLayer(
                BecoyaAccessoriesLayer.CABLE_LAYER,
                BecoyaAccessoryModel::createCableLayer
        );

        LivingEntityRenderLayerRegistrationCallback.EVENT.register(
                (entityType, entityRenderer, registrationHelper, context) -> {
                    if (entityRenderer instanceof AvatarRenderer<?> avatarRenderer) {
                        registrationHelper.register(
                                new BecoyaAccessoriesLayer(
                                        avatarRenderer,
                                        context.getModelSet()
                                )
                        );
                    }
                }
        );

        registerBlockEntityRenderer(ModBlockEntities.VINYL_PLAYER, VinylPlayerBlockEntityRenderer::new);
        registerBlockEntityRenderer(ModBlockEntities.VINYL_RECORDER, VinylRecorderBlockEntityRenderer::new);
        registerBlockEntityRenderer(ModBlockEntities.ALBUM_FRAME, AlbumFrameBlockEntityRenderer::new);
/*
         * Conectamos el BlockEntity común
         * con el sistema de audio del cliente.
         */
        VinylPlayerAudioBridge.setClientTicker(
                VinylPlayerSoundManager::tickPlayer
        );

        ClientTickEvents.END_CLIENT_TICK.register(
                client -> {

                        while (OPEN_HUD_SETTINGS_KEY.consumeClick()) {

                                if (client.gui.screen() != null) {
                                        continue;
                                }

                                client.gui.setScreen(
                                        new VinylHudSettingsScreen()
                                );
                        }

                        while (OPEN_LIBRARY_KEY.consumeClick()) {

                                if (client.gui.screen() != null) {
                                        continue;
                                }

                                client.gui.setScreen(
                                        new MusicLibraryScreen()
                                );
                        }

                        DiscmanSoundManager.tick(client);
                }
        );
    }

    private static void registerVinylTooltips() {
        ItemTooltipCallback.EVENT.register(
                (stack, tooltipContext, tooltipFlag, lines) -> {

                        if (stack.is(ModItems.DISCMAN)) {
                                lines.add(
                                        Component.literal(
                                                Component.translatable("screen.recordcraft.player_portable").getString()
                                        ).withStyle(ChatFormatting.GRAY)
                                );
                                return;
                        }

                        if (stack.getItem() instanceof HeadphonesItem) {
                                lines.add(
                                        Component.literal(
                                                Component.translatable("screen.recordcraft.headphones_stereo").getString()
                                        ).withStyle(ChatFormatting.GRAY)
                                );
                                return;
                        }

                        if (!stack.is(ModItems.BLANK_VINYL)) {
                        return;
                        }

                        String albumId =
                                VinylData.getAlbumId(stack);

                        // Vinilo virgen
                        if (albumId == null) {

                        lines.add(
                                Component.translatable("screen.recordcraft.unrecorded")
                                        .withStyle(ChatFormatting.GRAY)
                        );

                        lines.add(
                                Component.literal(
                                        Component.translatable("screen.recordcraft.unrecorded_hint").getString()
                                ).withStyle(ChatFormatting.DARK_GRAY)
                        );

                        return;
                        }

                        AlbumData album =
                                ModAlbums.get(albumId);

                        if (album == null) {
                        lines.add(
                                Component.translatable("screen.recordcraft.album_unavailable")
                                        .withStyle(ChatFormatting.RED)
                        );
                        return;
                        }

                        // Artista
                        if (
                                album.artist() != null
                                && !album.artist().isBlank()
                        ) {
                        lines.add(
                                Component.literal(album.artist())
                                        .withStyle(ChatFormatting.GRAY)
                        );
                        }

                        // Número de pistas
                        int tracks = album.trackCount();

                        lines.add(
                                Component.literal(
                                        Component.translatable(tracks == 1 ? "screen.recordcraft.tracks.one" : "screen.recordcraft.tracks.many", tracks).getString()
                                ).withStyle(ChatFormatting.DARK_GRAY)
                        );

                        // Duración total
                        long totalSeconds =
                                album.totalDurationMillis() / 1000L;

                        long minutes =
                                totalSeconds / 60L;

                        long seconds =
                                totalSeconds % 60L;

                        lines.add(
                                Component.literal(
                                        String.format(
                                                "%02d:%02d",
                                                minutes,
                                                seconds
                                        )
                                ).withStyle(ChatFormatting.DARK_GRAY)
                        );

                        int wallSize = VinylData.getWallSize(stack);

                        lines.add(
                                Component.literal(
                                        Component.translatable("screen.recordcraft.frame", wallSize, wallSize).getString()
                                ).withStyle(ChatFormatting.DARK_GRAY)
                        );

                }
        );
        }

        // Utilidad de diagnóstico manual; se conserva para pruebas futuras.
        @SuppressWarnings("unused")
        private static void testMusicLibraryScanner() {

                Path musicFolder =
                        Path.of(
                                "G:\\Music\\Panic! At The Disco"
                        );

                System.out.println();
                System.out.println(
                        "========== VINYLCRAFT MUSIC LIBRARY =========="
                );

                MusicLibraryEntry library =
                        MusicLibraryScanner.scan(
                                musicFolder
                        );

                if (library == null) {

                        System.out.println(
                                "[VinylCraft] No se pudo analizar la carpeta:"
                        );

                        System.out.println(
                                musicFolder
                        );

                        return;
                }

                printLibraryTree(
                        library,
                        0
                );

                System.out.println(
                        "=============================================="
                );

                System.out.println();
                }


                private static void printLibraryTree(
                        MusicLibraryEntry entry,
                        int depth) {

                String indent =
                        "  ".repeat(depth);

                String icon =
                        switch (entry.type()) {

                                case FOLDER ->
                                        "[DIR] ";

                                case AUDIO_FILE ->
                                        "[AUDIO] ";

                                case IMAGE_FILE ->
                                        "[IMAGE] ";
                        };

                System.out.println(
                        indent
                                + icon
                                + entry.name()
                );

                for (
                        MusicLibraryEntry child
                                : entry.children()
                ) {

                        printLibraryTree(
                                child,
                                depth + 1
                        );
                }
        }

        // Utilidad de diagnóstico manual; se conserva para pruebas futuras.
        @SuppressWarnings("unused")
        private static void testAudioMetadata() {
                Path audioFile =
                        Path.of(
                                "G:\\Music\\Panic! At The Disco"
                                + "\\Death of a Bachelor"
                                + "\\10 House of Memories.mp3"
                        );

                System.out.println();
                System.out.println(
                        "========== VINYLCRAFT METADATA =========="
                );

                AudioMetadata metadata =
                        AudioMetadataReader.read(audioFile);

                if (metadata == null) {

                        System.out.println(
                                "[VinylCraft] No se pudieron obtener "
                                        + "los metadatos."
                        );

                        System.out.println(
                                "=========================================="
                        );

                        return;
                }

                System.out.println(
                        "Archivo:      "
                                + metadata.file().getFileName()
                );

                System.out.println(
                        "Titulo:       "
                                + metadata.title()
                );

                System.out.println(
                        "Artista:      "
                                + metadata.artist()
                );

                System.out.println(
                        "Album:        "
                                + metadata.album()
                );

                System.out.println(
                        "Album Artist: "
                                + metadata.albumArtist()
                );

                System.out.println(
                        "Pista:        "
                                + metadata.trackNumber()
                );

                System.out.println(
                        "Disco:        "
                                + metadata.discNumber()
                );

                System.out.println(
                        "Año:          "
                                + metadata.year()
                );

                System.out.println(
                        "Duracion:     "
                                + metadata.formattedDuration()
                );

                System.out.println(
                        "Portada:      "
                                + (
                                        metadata.hasEmbeddedCover()
                                                ? "SI"
                                                : "NO"
                                )
                );

                if (metadata.hasEmbeddedCover()) {

                        System.out.println(
                                "Portada bytes: "
                                        + metadata.embeddedCover().length
                        );
                }

                System.out.println(
                        "=========================================="
                );

                System.out.println();
        }

        private static final KeyMapping.Category VINYLCRAFT_CATEGORY =
                KeyMapping.Category.register(
                        VinylCraft.id("vinylcraft")
                );

        private static final KeyMapping OPEN_HUD_SETTINGS_KEY =
                KeyMappingHelper.registerKeyMapping(
                        new KeyMapping(
                                "key.vinylcraft.open_hud_settings",
                                InputConstants.Type.KEYBOARD,
                                InputConstants.KEY_F6,
                                VINYLCRAFT_CATEGORY
                        )
                );

        private static final KeyMapping OPEN_LIBRARY_KEY =
                KeyMappingHelper.registerKeyMapping(
                        new KeyMapping(
                                "key.vinylcraft.open_library",
                                InputConstants.Type.KEYBOARD,
                                InputConstants.KEY_F7,
                                VINYLCRAFT_CATEGORY
                        )
                );

    private static <T extends BlockEntity, S extends BlockEntityRenderState> void registerBlockEntityRenderer(
            BlockEntityType<T> type,
            BlockEntityRendererProvider<T, S> provider
    ) {
        Registry.register(
                BuiltInClientRegistries.BLOCK_ENTITY_RENDERER,
                ResourceKey.create(
                        ClientRegistries.BLOCK_ENTITY_RENDERER,
                        BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(type)
                ),
                provider
        );
    }
}
