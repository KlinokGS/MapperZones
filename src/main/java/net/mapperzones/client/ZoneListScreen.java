package net.mapperzones.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.renderer.GameRenderer;
import net.mapperzones.network.ModNetwork;
import com.google.gson.JsonObject;

import java.util.*;

public class ZoneListScreen extends Screen {
    private static final ResourceLocation MOD_LOGO = new ResourceLocation("mapperzones", "textures/gui/mapperzones_logo.png");
    private int page = 0;
    private static final int PER_PAGE = 6;
    private EditBox searchBox;
    private String searchText = "";

    private List<JsonObject> filteredZones() {
        String q = searchText == null ? "" : searchText.trim().toLowerCase(Locale.ROOT);
        return ClientData.ZONES.stream().filter(z -> !q.isEmpty()
                ? z.has("name") && z.get("name").getAsString().toLowerCase(Locale.ROOT).contains(q)
                : true).toList();
    }

    public ZoneListScreen() {
        super(Component.translatable("screen.mapperzones.title"));
    }

    @Override
    protected void init() {

        addRenderableWidget(Button.builder(Component.empty(), b -> minecraft.setScreen(new SettingsScreen(this)))
                .bounds(6, 6, 20, 20).tooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable("screen.mapperzones.settings.open"))).build());

        int left = width / 2 - 150, top = 45;

        searchBox = new EditBox(font, left, top - 25, 300, 20, Component.translatable("screen.mapperzones.search"));
        searchBox.setMaxLength(64);
        searchBox.setValue(searchText);
        searchBox.setHint(Component.empty());
        searchBox.setResponder(value -> { searchText = value; page = 0; rebuildWidgets(); setFocused(searchBox); });
        addRenderableWidget(searchBox);

        addRenderableWidget(Button.builder(Component.translatable("screen.mapperzones.refresh"), b -> ModNetwork.requestSync()).bounds(left, top, 90, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("screen.mapperzones.variables_button"), b -> minecraft.setScreen(new VariableScreen(this))).bounds(left + 100, top, 100, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("screen.mapperzones.close"), b -> onClose()).bounds(left + 210, top, 90, 20).build());

        List<JsonObject> filtered = filteredZones();
        int start = page * PER_PAGE;

        for (int i = 0; i < PER_PAGE; i++) {
            int idx = start + i;
            if (idx >= filtered.size()) break;
            JsonObject z = filtered.get(idx);
            String name = z.get("name").getAsString();
            String shape = z.has("shape") ? z.get("shape").getAsString() : "BOX";
            boolean enabled = !z.has("enabled") || z.get("enabled").getAsBoolean();
            addRenderableWidget(Button.builder(Component.literal(name + "  |  " + shape + "  |  " + Component.translatable(enabled ? "screen.mapperzones.on" : "screen.mapperzones.off").getString()), b -> minecraft.setScreen(new ZoneEditScreen(this, name))).bounds(left, top + 30 + i * 27, 300, 22).build());
        }

        if (page > 0) addRenderableWidget(Button.builder(Component.translatable("screen.mapperzones.previous"), b -> {
            page--;
            rebuildWidgets();
        }).bounds(left, top + 200, 90, 20).build());

        if ((page + 1) * PER_PAGE < filtered.size())
            addRenderableWidget(Button.builder(Component.translatable("screen.mapperzones.next"), b -> {
                page++;
                rebuildWidgets();
            }).bounds(left + 210, top + 200, 90, 20).build());
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        boolean clicked = super.mouseClicked(mouseX, mouseY, button);
        if (searchBox != null && mouseX >= searchBox.getX() && mouseX < searchBox.getX() + searchBox.getWidth()
                && mouseY >= searchBox.getY() && mouseY < searchBox.getY() + searchBox.getHeight()) {
            setFocused(searchBox);
            searchBox.setFocused(true);
        }
        return clicked;
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        renderBackground(g);
        g.drawCenteredString(font, title.getString(), width / 2, 5, 0xFFFFFF);
        super.render(g, mx, my, pt);
        if (searchBox != null && searchBox.getValue().isEmpty() && !searchBox.isFocused()) {
            g.drawString(font, Component.translatable("screen.mapperzones.search_hint"),
                    searchBox.getX() + 5, searchBox.getY() + 6, 0xFF888888, false);
        }
        if (searchBox != null && searchBox.isFocused()) {
            int sx = searchBox.getX(), sy = searchBox.getY(), sw = searchBox.getWidth(), sh = searchBox.getHeight();
            int focus = 0xFF80BFFF;
            g.fill(sx - 1, sy - 1, sx + sw + 1, sy, focus);
            g.fill(sx - 1, sy + sh, sx + sw + 1, sy + sh + 1, focus);
            g.fill(sx - 1, sy, sx, sy + sh, focus);
            g.fill(sx + sw, sy, sx + sw + 1, sy + sh, focus);
        }
        // Draw the logo after widgets so it appears over the blank settings button.
        // Explicitly restore the GUI texture shader and alpha blending: other renderers may
        // leave a different shader/blend state active when this screen is drawn.
        RenderSystem.setShader(GameRenderer::getPositionTexShader);
        RenderSystem.setShaderTexture(0, MOD_LOGO);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        g.blit(MOD_LOGO, 7, 7, 18, 18, 0, 0, 128, 128, 128, 128);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
