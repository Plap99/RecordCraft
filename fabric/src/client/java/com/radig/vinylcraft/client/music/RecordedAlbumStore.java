package com.radig.vinylcraft.client.music;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.HashSet;
import java.util.Set;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.radig.vinylcraft.VinylCraft;
import com.radig.vinylcraft.client.library.MetadataTextSanitizer;
import com.radig.vinylcraft.music.AlbumData;
import com.radig.vinylcraft.music.ModAlbums;
import com.radig.vinylcraft.music.TrackData;

import com.radig.vinylcraft.platform.RecordCraftPaths;

/**
 * Catálogo local persistente de los álbumes creados por el usuario.
 *
 * El ItemStack solamente guarda album_id y duraciones. Las rutas de los
 * archivos de audio y de la portada permanecen en el cliente, de modo que
 * no enviamos rutas locales del PC dentro del ItemStack ni al servidor.
 */
public final class RecordedAlbumStore {

    private static final Gson GSON =
            new GsonBuilder()
                    .setPrettyPrinting()
                    .create();

    private static final int FORMAT_VERSION = 1;

    private RecordedAlbumStore() {
    }

    private static Path getFile() {
        return RecordCraftPaths.configDirectory()
                .resolve("vinylcraft")
                .resolve("albums.json");
    }

    public static void load() {
        Path file = getFile();
        Set<String> loadedIds = new HashSet<>();
        int loaded = loadFile(file, loadedIds);
        int imported = 0;

        // CurseForge installs each Minecraft version in a separate instance.
        // Bring forward local albums from sibling instances so placed frames
        // keep resolving their album IDs after an upgrade.
        Path instanceDir = file.toAbsolutePath().normalize().getParent().getParent().getParent();
        Path instancesDir = instanceDir.getParent();
        if (instancesDir != null && Files.isDirectory(instancesDir)) {
            try (var siblings = Files.list(instancesDir)) {
                for (Path sibling : siblings.filter(Files::isDirectory).toList()) {
                    if (sibling.equals(instanceDir)) continue;
                    Path siblingCatalog = sibling.resolve("config").resolve("vinylcraft").resolve("albums.json");
                    if (Files.isRegularFile(siblingCatalog)) {
                        imported += loadFile(siblingCatalog, loadedIds);
                    }
                }
            } catch (IOException exception) {
                VinylCraft.LOGGER.warn("Could not scan sibling instances for recorded albums", exception);
            }
        }

        if (imported > 0) {
            VinylCraft.LOGGER.info("Imported {} recorded albums from older Minecraft instances", imported);
            saveAll();
        }
        if (loaded + imported > 0) {
            VinylCraft.LOGGER.info("Loaded {} recorded VinylCraft albums in total", loaded + imported);
        }
    }

    private static int loadFile(Path file, Set<String> loadedIds) {
        if (!Files.isRegularFile(file)) return 0;
        try (Reader reader = Files.newBufferedReader(
                file,
                StandardCharsets.UTF_8
        )) {
            JsonElement rootElement = JsonParser.parseReader(reader);

            if (!rootElement.isJsonObject()) {
                return 0;
            }

            JsonObject root = rootElement.getAsJsonObject();
            JsonArray albums = root.getAsJsonArray("albums");

            if (albums == null) {
                return 0;
            }

            int loaded = 0;

            for (JsonElement element : albums) {
                if (!element.isJsonObject()) {
                    continue;
                }

                AlbumData album = parseAlbum(element.getAsJsonObject());

                if (album == null || album.isEmpty() || !loadedIds.add(album.id())) {
                    continue;
                }

                ModAlbums.register(album);
                loaded++;
            }

            return loaded;

        } catch (Exception exception) {
            VinylCraft.LOGGER.error(
                    "Could not load recorded VinylCraft albums from {}",
                    file,
                    exception
            );
            return 0;
        }
    }


    /**
     * Crea una copia independiente de un álbum ya registrado.
     * Las pistas conservan los mismos archivos de audio y duraciones, pero
     * el nuevo álbum obtiene su propio ID. De esta manera título, artista,
     * portada y nombres visibles de pistas pueden editarse sin alterar el
     * original.
     *
     * El método es idempotente: si targetAlbumId ya existe no vuelve a crear
     * ni a sobrescribir nada. Esto permite llamarlo cada tick mientras el
     * BlockEntity sincroniza el estado COMPLETE.
     */
    public static void cloneAlbumAsIndependent(
            String sourceAlbumId,
            String targetAlbumId) {

        if (sourceAlbumId == null
                || sourceAlbumId.isBlank()
                || targetAlbumId == null
                || targetAlbumId.isBlank()
                || ModAlbums.contains(targetAlbumId)) {
            return;
        }

        AlbumData source = ModAlbums.get(sourceAlbumId);

        if (source == null || source.isEmpty()) {
            return;
        }

        AlbumData clone = new AlbumData(
                targetAlbumId,
                source.title(),
                source.artist(),
                source.coverFile(),
                source.tracks()
        );

        registerAndSave(clone);
    }

    public static void registerAndSave(AlbumData album) {

        if (album == null || album.isEmpty()) {
            return;
        }

        ModAlbums.register(album);
        saveAll();
    }

    public static void saveAll() {

        Path file = getFile();

        try {
            Files.createDirectories(file.getParent());

            List<AlbumData> recordedAlbums =
                    ModAlbums.getAll()
                            .values()
                            .stream()
                            .filter(RecordedAlbumStore::isUserAlbum)
                            .sorted(Comparator.comparing(AlbumData::id))
                            .toList();

            JsonObject root = new JsonObject();
            root.addProperty("version", FORMAT_VERSION);

            JsonArray albums = new JsonArray();

            for (AlbumData album : recordedAlbums) {
                albums.add(serializeAlbum(album));
            }

            root.add("albums", albums);

            try (Writer writer = Files.newBufferedWriter(
                    file,
                    StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE,
                    StandardOpenOption.TRUNCATE_EXISTING,
                    StandardOpenOption.WRITE
            )) {
                GSON.toJson(root, writer);
            }

        } catch (IOException exception) {
            VinylCraft.LOGGER.error(
                    "Could not save recorded VinylCraft albums to {}",
                    file,
                    exception
            );
        }
    }

    private static boolean isUserAlbum(AlbumData album) {
        return album != null
                && album.id() != null
                && !album.id().isBlank()
                && !"test_album".equals(album.id());
    }

    private static JsonObject serializeAlbum(AlbumData album) {

        JsonObject object = new JsonObject();
        object.addProperty("id", album.id());
        object.addProperty("title", album.title());
        object.addProperty("artist", album.artist());
        object.addProperty("coverFile", album.coverFile());

        JsonArray tracks = new JsonArray();

        for (TrackData track : album.tracks()) {
            JsonObject trackObject = new JsonObject();
            trackObject.addProperty("id", track.id());
            trackObject.addProperty("title", track.title());
            trackObject.addProperty("audioFile", track.audioFile());
            trackObject.addProperty("durationMillis", track.durationMillis());
            tracks.add(trackObject);
        }

        object.add("tracks", tracks);
        return object;
    }

    private static AlbumData parseAlbum(JsonObject object) {

        String id = getString(object, "id");
        String title = MetadataTextSanitizer.clean(getString(object, "title"));
        String artist = MetadataTextSanitizer.clean(getString(object, "artist"));
        String coverFile = getString(object, "coverFile");

        if (id.isBlank()) {
            return null;
        }

        JsonArray tracksArray = object.getAsJsonArray("tracks");
        List<TrackData> tracks = new ArrayList<>();

        if (tracksArray != null) {
            for (JsonElement element : tracksArray) {
                if (!element.isJsonObject()) {
                    continue;
                }

                JsonObject trackObject = element.getAsJsonObject();

                String trackId = getString(trackObject, "id");
                String trackTitle = getString(trackObject, "title");
                String audioFile = getString(trackObject, "audioFile");

                try {
                    trackTitle = MetadataTextSanitizer.titleOrFileName(
                            trackTitle,
                            audioFile.isBlank() ? null : Path.of(audioFile)
                    );
                } catch (Exception ignored) {
                    trackTitle = MetadataTextSanitizer.clean(trackTitle);
                }
                long durationMillis = getLong(trackObject, "durationMillis");

                if (audioFile.isBlank()) {
                    continue;
                }

                tracks.add(
                        new TrackData(
                                trackId,
                                trackTitle,
                                audioFile,
                                Math.max(0L, durationMillis)
                        )
                );
            }
        }

        return new AlbumData(
                id,
                title,
                artist,
                coverFile,
                tracks
        );
    }

    private static String getString(JsonObject object, String key) {
        try {
            JsonElement value = object.get(key);
            return value == null || value.isJsonNull()
                    ? ""
                    : value.getAsString();
        } catch (Exception ignored) {
            return "";
        }
    }

    private static long getLong(JsonObject object, String key) {
        try {
            JsonElement value = object.get(key);
            return value == null || value.isJsonNull()
                    ? 0L
                    : value.getAsLong();
        } catch (Exception ignored) {
            return 0L;
        }
    }
}
