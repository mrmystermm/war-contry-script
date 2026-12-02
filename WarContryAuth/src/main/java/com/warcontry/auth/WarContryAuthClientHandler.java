package com.warcontry.auth;

import net.minecraft.client.Minecraft;

public final class WarContryAuthClientHandler {

    private WarContryAuthClientHandler() {
    }

    public static void openAuthScreen(String linkCode) {
        Minecraft.getInstance().setScreen(new WarContryAuthScreen(linkCode));
    }

    public static void closeAuthScreen() {
        if (Minecraft.getInstance().screen instanceof WarContryAuthScreen) {
            Minecraft.getInstance().setScreen(null);
        }
    }
}
