package com.radig.vinylcraft.recorder;

/** Keeps client screens out of common code on dedicated servers. */
public final class DiscmanClientBridge {
    private static Runnable openScreen = () -> {};

    private DiscmanClientBridge() {}

    public static void setOpenScreen(Runnable handler) {
        openScreen = handler == null ? () -> {} : handler;
    }

    public static void open() {
        openScreen.run();
    }
}