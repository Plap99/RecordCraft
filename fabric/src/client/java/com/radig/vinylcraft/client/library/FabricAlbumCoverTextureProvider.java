package com.radig.vinylcraft.client.library;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.renderer.texture.MipmapStrategy;
import net.minecraft.client.renderer.texture.TextureContents;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.client.renderer.texture.TextureProvider;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.client.resources.metadata.texture.TextureMetadataSection;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;

import java.nio.file.Path;

/** Provides album cover images through Minecraft 26.4's texture-provider API. */
final class FabricAlbumCoverTextureProvider implements TextureProvider<TextureContents, TextureResources> {
    private static final TextureMetadataSection METADATA =
            new TextureMetadataSection(false, false, MipmapStrategy.AUTO, 0.0f);

    private final NativeImage source;

    private FabricAlbumCoverTextureProvider(NativeImage source) {
        this.source = source;
    }

    static FabricAlbumCoverTextureProvider register(TextureManager manager, Identifier id, NativeImage image) {
        FabricAlbumCoverTextureProvider provider = new FabricAlbumCoverTextureProvider(image);
        manager.registerProvider(id, provider);
        return provider;
    }

    void close() {
        if (!source.isClosed()) {
            source.close();
        }
    }

    @Override
    public TextureContents prepareState(ResourceManager resources, Identifier id) {
        return new TextureContents(source.mappedCopy(pixel -> pixel), METADATA);
    }

    @Override
    public TextureContents missingState() {
        return TextureContents.createMissing();
    }

    @Override
    public TextureResources createTexture(TextureContents contents, Identifier id) {
        return TextureResources.from2dImage(() -> id.toString(), contents.image());
    }

    @Override
    public void dumpContents(Identifier id, Path path, TextureResources texture) {
        texture.dumpContents(id, path);
    }

    @Override
    public void releaseTexture(TextureResources texture) {
        texture.close();
    }
}
