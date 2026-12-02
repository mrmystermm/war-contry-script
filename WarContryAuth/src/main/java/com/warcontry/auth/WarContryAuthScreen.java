package com.warcontry.auth;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import java.util.List;

public class WarContryAuthScreen extends Screen {

    private final String linkCode;
    private String statusMessage = "";
    private int statusColor = 0xFFFFFF;

    public WarContryAuthScreen() {
        this("");
    }

    public WarContryAuthScreen(String linkCode) {
        super(Component.literal("Liaison du compte War Contry"));
        this.linkCode = linkCode == null ? "" : linkCode;
    }

    public void setStatus(String message, int color) {
        this.statusMessage = message == null ? "" : message;
        this.statusColor = color;
    }

    @Override
    protected void init() {
        int centerX = this.width / 2;
        int centerY = this.height / 2;

        addRenderableWidget(Button.builder(
                Component.literal("Copier le code"),
                button -> {
                    if (!linkCode.isBlank()) {
                        Minecraft.getInstance().keyboardHandler.setClipboard(linkCode);
                        button.setMessage(Component.literal("Code copié !"));
                    }
                }
        ).bounds(centerX - 100, centerY + 36, 200, 20).build());

        setInitialFocus(null);
    }

    @Override
    public void render(
            GuiGraphics graphics,
            int mouseX,
            int mouseY,
            float partialTick
    ) {
        renderBackground(graphics);

        int centerX = this.width / 2;
        int centerY = this.height / 2;

        graphics.drawCenteredString(
                this.font,
                "Liaison de ton compte Minecraft",
                centerX,
                centerY - 92,
                0xFFD66B
        );

        graphics.drawCenteredString(
                this.font,
                "Pour jouer, associe ton compte Minecraft à ton compte War Contry.",
                centerX,
                centerY - 65,
                0xFFFFFF
        );

        graphics.drawCenteredString(
                this.font,
                "1. Connecte-toi au site War Contry",
                centerX,
                centerY - 45,
                0xFFFFFF
        );

        graphics.drawCenteredString(
                this.font,
                "2. Ouvre Mon compte > Connexion Minecraft",
                centerX,
                centerY - 30,
                0xFFFFFF
        );

        graphics.drawCenteredString(
                this.font,
                "3. Entre le code ci-dessous sur le site",
                centerX,
                centerY - 15,
                0xFFFFFF
        );

        graphics.drawCenteredString(
                this.font,
                linkCode.isBlank() ? "CODE EN ATTENTE" : linkCode,
                centerX,
                centerY + 5,
                linkCode.isBlank() ? 0xAAAAAA : 0x55FF55
        );

        graphics.drawCenteredString(
                this.font,
                "Le code est temporaire et ne peut être utilisé qu'une fois.",
                centerX,
                centerY + 65,
                0xAAAAAA
        );

        graphics.drawCenteredString(
                this.font,
                "Cet écran restera ouvert jusqu'à la liaison du compte.",
                centerX,
                centerY + 80,
                0xAAAAAA
        );

        if (!statusMessage.isBlank()) {
            List<FormattedCharSequence> lines = this.font.split(
                    Component.literal(statusMessage), 240
            );
            int statusY = centerY + 92;
            for (int i = 0; i < lines.size(); i++) {
                graphics.drawCenteredString(
                        this.font,
                        lines.get(i),
                        centerX,
                        statusY + i * 10,
                        statusColor
                );
            }
        }

        super.render(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    @Override
    public void onClose() {
        // La liaison doit être finalisée avant de pouvoir fermer l'écran.
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
