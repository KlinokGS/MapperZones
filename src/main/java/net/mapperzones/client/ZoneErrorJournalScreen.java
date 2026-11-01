package net.mapperzones.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import java.util.List;

public final class ZoneErrorJournalScreen extends Screen {
    private final Screen parent;
    private final String zoneName;

    public ZoneErrorJournalScreen(Screen parent, String zoneName) {
        super(Component.translatable("screen.mapperzones.error_journal"));
        this.parent = parent;
        this.zoneName = zoneName == null ? "" : zoneName;
    }

    private String currentError() {
        var zone = ClientData.find(zoneName);
        return zone != null && zone.has("lastError") ? zone.get("lastError").getAsString() : "";
    }

    @Override protected void init() {
        addRenderableWidget(Button.builder(Component.translatable("screen.mapperzones.back_editor"),
                b -> minecraft.setScreen(parent))
                .bounds(width / 2 - 70, height - 30, 140, 20).build());
    }

    @Override public void render(GuiGraphics g, int mx, int my, float pt) {
        renderBackground(g);
        g.drawCenteredString(font, title, width / 2, 12, 0xFFFFFF);
        int left = 18, top = 38, right = width - 18, bottom = height - 38;
        g.fill(left - 2, top - 2, right + 2, bottom + 2, 0xFF858585);
        g.fill(left, top, right, bottom, 0xE8000000);
        String error = currentError();
        if (error.isBlank()) {
            g.drawString(font, Component.translatable("screen.mapperzones.error_journal_empty"),
                    left + 12, top + 12, 0xFFAAAAAA, false);
        } else {
            int maxWidth = right - left - 48;
            List<net.minecraft.util.FormattedCharSequence> lines = font.split(Component.literal(error), maxWidth);
            int y = top + 10;
            int maxLines = Math.max(1, (bottom - top - 18) / font.lineHeight);
            for (int i = 0; i < Math.min(lines.size(), maxLines); i++) {
                g.drawString(font, String.format(java.util.Locale.ROOT, "%02d", i + 1),
                        left + 8, y, 0xFF7F8C98, false);
                g.drawString(font, lines.get(i), left + 34, y, 0xFFFF7777, false);
                y += font.lineHeight + 2;
            }
        }
        super.render(g, mx, my, pt);
    }
    @Override public boolean isPauseScreen() { return false; }
}
