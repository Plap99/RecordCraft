package com.radig.vinylcraft.client.render;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Key conflict notices use SMC's duration when available, otherwise ten seconds. */
public final class KeyConflictHud {
    private static final float SCALE = 0.7f;
    private static final int ROW_SPACING = 16;
    private static final long EXIT_DURATION_NANOS = 1_200_000_000L;
    private static final Pattern NAMED_MODIFIERS = Pattern.compile("(?i)(?:(?:ctrl|control|alt|shift|f\\d+)_)+[a-z0-9]+$");
    private static final Pattern DISPLAYED_COMBINATION = Pattern.compile(
            "(?i)(?:^|[\\s(])((?:(?:ctrl|control|alt|shift|f\\d+)\\s*\\+\\s*)+)(?:[a-z0-9]+)?\\s*(?:[-—–:]|\\)|$)");
    private static final Map<String, Long> FIRST_SEEN = new HashMap<>();
    private static final Set<String> EXPIRED = new HashSet<>();
    private static boolean atlasChecked;
    private static boolean atlasManaged;
    private static boolean atlasRegistered;
    private static Method registerExternalMethod;
    private static Method configureNoticeModeMethod;
    private static boolean smartKeyConfigChecked;
    private static Method smartKeyModeMethod;
    private static int localMode = Integer.MIN_VALUE;
    private static int atlasMode = Integer.MIN_VALUE;

    private KeyConflictHud() { }

    public static void render(GuiGraphicsExtractor graphics, Minecraft client, KeyMapping... watched) {
        if (client.player == null || client.gui.screen() != null || client.font == null || client.options == null) return;
        int mode = configuredMode();
        if (registerWithAtlas(watched, mode)) return;
        if (localMode != mode) {
            FIRST_SEEN.clear();
            EXPIRED.clear();
            localMode = mode;
        }

        List<String> conflicts = findConflicts(client, watched);
        long now = System.nanoTime();
        FIRST_SEEN.keySet().removeIf(key -> !conflicts.contains(key));
        for (String key : conflicts) {
            if (!FIRST_SEEN.containsKey(key) && !EXPIRED.contains(key)) FIRST_SEEN.put(key, now);
        }
        if (mode == 0 || conflicts.isEmpty()) return;

        long lifetime = mode < 0 ? Long.MAX_VALUE : mode * 1_000_000_000L;
        List<String> visible = new ArrayList<>();
        for (String key : conflicts) {
            long age = now - FIRST_SEEN.getOrDefault(key, now);
            if (age >= lifetime) EXPIRED.add(key);
            else visible.add(key);
        }

        int right = (int) (client.getWindow().getGuiScaledWidth() / SCALE) - 6;
        graphics.pose().pushMatrix();
        graphics.pose().scale(SCALE, SCALE);
        int row = 0;
        for (String key : visible) {
            long age = now - FIRST_SEEN.getOrDefault(key, now);
            long exitWindow = Math.min(EXIT_DURATION_NANOS, lifetime / 3);
            double progress = mode < 0 || exitWindow <= 0 ? 0.0
                    : Math.max(0.0, Math.min(1.0, (double) (age - (lifetime - exitWindow)) / exitWindow));
            Component text = Component.translatable("screen.recordcraft.keys.duplicate", key);
            int width = client.font.width(text) + 10;
            int shift = (int) ((width + 12) * progress);
            int alpha = (int) (255 * (1.0 - progress));
            int x = right - width + shift;
            int y = 6 + row++ * ROW_SPACING;
            graphics.fill(x, y, right + shift, y + 12, (Math.min(0x99, alpha) << 24) | 0x00161A20);
            graphics.fill(x, y, x + 2, y + 12, (alpha << 24) | 0x00FFB347);
            graphics.text(client.font, text, x + 5, y + 2, (alpha << 24) | 0x00FFD58A);
        }
        graphics.pose().popMatrix();
    }

    private static List<String> findConflicts(Minecraft client, KeyMapping... watched) {
        List<String> conflicts = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        if (watched == null) return conflicts;
        for (KeyMapping first : watched) {
            if (first == null || first.isUnbound()) continue;
            for (KeyMapping second : client.options.keyMappings) {
                if (second == null || second == first || second.isUnbound() || !sameBinding(first, second)) continue;
                String key = first.getTranslatedKeyMessage().getString();
                if (seen.add(key)) conflicts.add(key);
                break;
            }
        }
        return conflicts;
    }

    private static boolean sameBinding(KeyMapping first, KeyMapping second) {
        return first.same(second) && bindingModifiers(first).equals(bindingModifiers(second));
    }

    private static Set<String> bindingModifiers(KeyMapping mapping) {
        String name = mapping.getName();
        if (name.startsWith("key.debug.") && !name.equals("key.debug.overlay") && !name.equals("key.debug.modifier")) {
            return Set.of("f3");
        }
        String translated = Component.translatable(name).getString();
        Matcher matcher = DISPLAYED_COMBINATION.matcher(translated);
        if (!matcher.find()) {
            Matcher named = NAMED_MODIFIERS.matcher(name);
            if (!named.find()) return Set.of();
            String[] parts = named.group().toLowerCase(Locale.ROOT).split("_");
            Set<String> modifiers = new TreeSet<>();
            for (int i = 0; i < parts.length - 1; i++) modifiers.add(parts[i].equals("control") ? "ctrl" : parts[i]);
            return Set.copyOf(modifiers);
        }
        Set<String> modifiers = new TreeSet<>();
        for (String part : matcher.group(1).toLowerCase(Locale.ROOT).replace(" ", "").split("\\+")) {
            if (part.isBlank()) continue;
            modifiers.add(part.equals("control") ? "ctrl" : part);
        }
        return Set.copyOf(modifiers);
    }

    private static int configuredMode() {
        if (!smartKeyConfigChecked) {
            smartKeyConfigChecked = true;
            try {
                Class<?> config = Class.forName("com.radig.smartmendcraft.client.config.SmartMendingClientConfig", false,
                        KeyConflictHud.class.getClassLoader());
                smartKeyModeMethod = config.getMethod("getSmartKeyAlertMode");
            } catch (ReflectiveOperationException | LinkageError ignored) { }
        }
        try {
            if (smartKeyModeMethod != null) {
                Object value = smartKeyModeMethod.invoke(null);
                if (value instanceof Integer mode && (mode == 0 || mode == -1 || mode == 3 || mode == 5 || mode == 10 || mode == 30)) {
                    return mode;
                }
            }
        } catch (ReflectiveOperationException | LinkageError ignored) { }
        return 10;
    }

    private static boolean registerWithAtlas(KeyMapping[] watched, int mode) {
        if (!atlasChecked) {
            atlasChecked = true;
            try {
                Class<?> coordinator = Class.forName("com.radig.atlasluminanexus.client.KeyConflictHud", true,
                        KeyConflictHud.class.getClassLoader());
                registerExternalMethod = coordinator.getMethod("registerExternal", String.class, KeyMapping[].class);
                configureNoticeModeMethod = coordinator.getMethod("configureNoticeMode", String.class, int.class);
                atlasManaged = true;
            } catch (ReflectiveOperationException | LinkageError ignored) {
                atlasManaged = false;
            }
        }
        if (!atlasManaged) return false;
        try {
            if (!atlasRegistered) {
                registerExternalMethod.invoke(null, "recordcraft", (Object) watched);
                atlasRegistered = true;
            }
            if (mode != atlasMode) {
                configureNoticeModeMethod.invoke(null, "recordcraft", mode);
                atlasMode = mode;
            }
        } catch (ReflectiveOperationException | LinkageError ignored) {
            atlasManaged = false;
            return false;
        }
        return atlasManaged;
    }

    public static boolean isSameKeyWithModifiers(KeyMapping first, KeyMapping second) {
        return first != null && second != null && sameBinding(first, second);
    }
}
