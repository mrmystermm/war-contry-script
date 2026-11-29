package com.warcontry.auth;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.network.chat.Style;

import java.util.List;

public class WarContryAuthScreen extends Screen {

    private EditBox usernameField;
    private EditBox passwordField;
    private EditBox codeField;

    private String statusMessage = "";
    private int statusColor = 0xFFFFFF;

    public WarContryAuthScreen() {
        super(Component.literal("Connexion War Contry"));
    }

    public void setStatus(String message, int color) {
        this.statusMessage = message == null ? "" : message;
        this.statusColor = color;
    }

    @Override
    protected void init() {
        int centerX = this.width / 2;
        int centerY = this.height / 2;
        int top = centerY - 75;

        // Titre
        // Champ pseudo
        usernameField = new EditBox(
                this.font, centerX - 100, top, 200, 20,
                Component.literal("Pseudo")
        );
        usernameField.setMaxLength(32);
        usernameField.setHint(Component.literal("Pseudo du compte"));
        addRenderableWidget(usernameField);

        // Champ mot de passe
        passwordField = new EditBox(
                this.font, centerX - 100, top + 27, 200, 20,
                Component.literal("Mot de passe")
        );
        passwordField.setMaxLength(128);
        passwordField.setHint(Component.literal("Mot de passe"));
        passwordField.setFormatter((text, cursor) ->
                FormattedCharSequence.forward(
                        "*".repeat(text.length()),
                        Style.EMPTY
                )
        );
        addRenderableWidget(passwordField);

        // Champ code 2FA
        codeField = new EditBox(
                this.font, centerX - 100, top + 54, 200, 20,
                Component.literal("Code 2FA")
        );
        codeField.setMaxLength(16);
        codeField.setHint(Component.literal("Code e-mail si demandé"));
        addRenderableWidget(codeField);

        // Bouton connexion
        addRenderableWidget(Button.builder(
                Component.literal("Se connecter / Vérifier"),
                button -> submit()
        ).bounds(centerX - 100, top + 84, 200, 20).build());

        setInitialFocus(usernameField);
    }

    private void submit() {
        WarContryAuthNetwork.CHANNEL.sendToServer(
                new WarContryAuthLoginPacket(
                        usernameField.getValue(),
                        passwordField.getValue(),
                        "",
                        codeField.getValue()
                )
        );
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
        int top = centerY - 75;

        // Titre correctement espacé
        graphics.drawCenteredString(
                this.font,
                "Connexion à votre compte War Contry",
                centerX,
                centerY - 112,
                0xFFD700
        );

        // Labels des champs
        graphics.drawString(
                this.font, "Pseudo",
                centerX - 100, top - 12,
                0xFFFFFF
        );

        graphics.drawString(
                this.font, "Mot de passe",
                centerX - 100, top + 15,
                0xFFFFFF
        );

        graphics.drawString(
                this.font, "Code 2FA (si demandé)",
                centerX - 100, top + 42,
                0xFFFFFF
        );

        // Messages d'état
        if (!statusMessage.isEmpty()) {
            List<FormattedCharSequence> lines =
                    this.font.split(
                            Component.literal(statusMessage),
                            220
                    );

            int statusY = centerY + 36;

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

    // Empêche la fermeture avec Échap
    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    // Empêche toute fermeture manuelle du GUI
    @Override
    public void onClose() {
        // L'écran reste ouvert tant que le joueur
        // n'est pas authentifié.
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}