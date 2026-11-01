package net.mapperzones.client;

import com.google.gson.JsonObject;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.mapperzones.network.ModNetwork;

import java.util.List;

/** Copies configuration fields from the edited zone into another existing zone. */
public final class CopyZoneSettingsScreen extends Screen {
    private static final List<String> SETTINGS = List.of("shape", "enabled", "oneTime", "stayInterval",
            "cooldownTicks", "enterActions", "exitActions", "stayActions", "conditions");
    private final Screen parent;
    private final String sourceName;
    private final JsonObject sourceConfig;
    private int page;
    private static final int PER_PAGE = 6;

    public CopyZoneSettingsScreen(Screen parent, String sourceName, JsonObject sourceConfig) {
        super(Component.translatable("screen.mapperzones.copy_settings"));
        this.parent = parent;
        this.sourceName = sourceName;
        this.sourceConfig = sourceConfig.deepCopy();
    }

    @Override protected void init() {
        int left = width / 2 - 145, y = 42;
        List<JsonObject> targets = ClientData.ZONES.stream()
                .filter(z -> !z.get("name").getAsString().equalsIgnoreCase(sourceName)).toList();
        int start = page * PER_PAGE;
        for (int i = start; i < Math.min(targets.size(), start + PER_PAGE); i++) {
            JsonObject target = targets.get(i);
            String name = target.get("name").getAsString();
            addRenderableWidget(Button.builder(Component.literal(name), b -> {
                JsonObject updated = target.deepCopy();
                for (String key : SETTINGS) {
                    if (sourceConfig.has(key)) updated.add(key, sourceConfig.get(key).deepCopy());
                    else updated.remove(key);
                }
                ModNetwork.saveZone(updated.toString());
                ModNetwork.requestSync();
                minecraft.setScreen(parent);
            }).bounds(left, y, 290, 20).build());
            y += 25;
        }
        if (page > 0) addRenderableWidget(Button.builder(Component.translatable("screen.mapperzones.previous"),
                b -> { page--; rebuildWidgets(); }).bounds(left, height - 28, 65, 20).build());
        if ((page + 1) * PER_PAGE < targets.size()) addRenderableWidget(Button.builder(Component.translatable("screen.mapperzones.next"),
                b -> { page++; rebuildWidgets(); }).bounds(left + 225, height - 28, 65, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("screen.mapperzones.back_editor"),
                b -> minecraft.setScreen(parent))
                .bounds(width / 2 - 60, height - 28, 120, 20).build());
    }

    @Override public void render(GuiGraphics g, int mx, int my, float pt) {
        renderBackground(g);
        g.drawCenteredString(font, title, width / 2, 12, 0xFFFFFF);
        g.drawCenteredString(font, Component.translatable("screen.mapperzones.copy_settings_hint", sourceName),
                width / 2, 27, 0xAAAAAA);
        if (ClientData.ZONES.size() <= 1)
            g.drawCenteredString(font, Component.translatable("screen.mapperzones.copy_settings_none"),
                    width / 2, height / 2, 0xAAAAAA);
        super.render(g, mx, my, pt);
    }

    @Override public boolean isPauseScreen() { return false; }
}
