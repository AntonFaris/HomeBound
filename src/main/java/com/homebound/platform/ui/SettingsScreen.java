package com.homebound.platform.ui;

import com.homebound.HomeBound;
import com.homebound.config.HomeBoundConfig;
import com.homebound.core.ui.Palette;
import com.homebound.platform.ClientEvents;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraftforge.common.ForgeConfigSpec;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.TreeSet;

/**
 * In-game settings (fix #9): the options of {@code homebound-client.toml} as buttons. Every change is written
 * to the file straight away and takes effect live. Opened from the map's Settings button and from the
 * Config button in the Mods list.
 */
public final class SettingsScreen extends Screen {
    private static final int ROW_W = 240;
    private static final int ROW_H = 20;
    private static final int GAP = 4;

    private final Screen parent;

    public SettingsScreen(Screen parent) {
        super(Component.translatable("screen.homebound.settings"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int x = (width - ROW_W) / 2;
        int y = 40;

        addRenderableWidget(onOff(HomeBoundConfig.GUIDANCE_ENABLED).create(x, y, ROW_W, ROW_H,
                Component.translatable("settings.homebound.guidance"), (b, v) -> save(HomeBoundConfig.GUIDANCE_ENABLED, v)));
        y += ROW_H + GAP;

        String worldKey = ClientEvents.worldKey();
        if (!worldKey.isEmpty()) {
            addRenderableWidget(CycleButton.onOffBuilder(!isDenied(worldKey)).create(x, y, ROW_W, ROW_H,
                    Component.translatable("settings.homebound.guidance_here"), (b, v) -> setDenied(worldKey, !v)));
            y += ROW_H + GAP;
        }

        addRenderableWidget(onOff(HomeBoundConfig.MARKERS_ENABLED).create(x, y, ROW_W, ROW_H,
                Component.translatable("settings.homebound.markers"), (b, v) -> save(HomeBoundConfig.MARKERS_ENABLED, v)));
        y += ROW_H + GAP;
        addRenderableWidget(number(HomeBoundConfig.MARKER_RANGE, "settings.homebound.blocks", 32, 64, 128, 256, 512)
                .create(x, y, ROW_W, ROW_H, Component.translatable("settings.homebound.marker_range"),
                        (b, v) -> save(HomeBoundConfig.MARKER_RANGE, v)));
        y += ROW_H + GAP;
        addRenderableWidget(onOff(HomeBoundConfig.TERRAIN_COLORS).create(x, y, ROW_W, ROW_H,
                Component.translatable("settings.homebound.terrain"), (b, v) -> save(HomeBoundConfig.TERRAIN_COLORS, v)));
        y += ROW_H + GAP;
        addRenderableWidget(number(HomeBoundConfig.EXPLORE_RADIUS, "settings.homebound.chunks", 2, 3, 4, 6, 8)
                .create(x, y, ROW_W, ROW_H, Component.translatable("settings.homebound.explore_radius"),
                        (b, v) -> save(HomeBoundConfig.EXPLORE_RADIUS, v)));
        y += ROW_H + GAP;
        addRenderableWidget(number(HomeBoundConfig.BREADCRUMB_SPACING, "settings.homebound.blocks", 5, 10, 15, 20, 30)
                .create(x, y, ROW_W, ROW_H, Component.translatable("settings.homebound.spacing"),
                        (b, v) -> save(HomeBoundConfig.BREADCRUMB_SPACING, v)));
        y += ROW_H + GAP * 3;

        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> onClose()).bounds(x, y, ROW_W, ROW_H).build());
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g);
        g.drawCenteredString(font, title, width / 2, 16, Palette.TEXT);
        super.render(g, mouseX, mouseY, partialTick);
    }

    @Override
    public void onClose() {
        if (minecraft != null) {
            minecraft.setScreen(parent);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private static CycleButton.Builder<Boolean> onOff(ForgeConfigSpec.BooleanValue value) {
        return CycleButton.onOffBuilder(value.get());
    }

    /** A button cycling through preset numbers (plus the current value if it was set by hand in the file). */
    private static CycleButton.Builder<Integer> number(ForgeConfigSpec.IntValue value, String unitKey, Integer... presets) {
        TreeSet<Integer> values = new TreeSet<>(List.of(presets));
        values.add(value.get());
        return CycleButton.<Integer>builder(v -> Component.translatable(unitKey, v))
                .withValues(new ArrayList<>(values))
                .withInitialValue(value.get());
    }

    private static <T> void save(ForgeConfigSpec.ConfigValue<T> value, T newValue) {
        try {
            value.set(newValue);
            HomeBoundConfig.SPEC.save();
        } catch (Exception e) {
            HomeBound.LOGGER.error("HomeBound couldn't save its settings", e);
        }
    }

    private static boolean isDenied(String worldKey) {
        String key = worldKey.strip().toLowerCase(Locale.ROOT);
        return HomeBoundConfig.GUIDANCE_DISABLED_WORLDS.get().stream()
                .anyMatch(entry -> entry != null && entry.strip().toLowerCase(Locale.ROOT).equals(key));
    }

    /** FR-12: adds or removes the current world in {@code guidance.disabledWorlds}. */
    private static void setDenied(String worldKey, boolean denied) {
        String key = worldKey.strip().toLowerCase(Locale.ROOT);
        List<String> list = new ArrayList<>();
        for (String entry : HomeBoundConfig.GUIDANCE_DISABLED_WORLDS.get()) {
            if (entry != null && !entry.strip().toLowerCase(Locale.ROOT).equals(key)) {
                list.add(entry);
            }
        }
        if (denied) {
            list.add(worldKey);
        }
        save(HomeBoundConfig.GUIDANCE_DISABLED_WORLDS, list);
    }
}
