package com.homebound.platform.ui;

import com.homebound.core.NavSession;
import com.homebound.core.model.Pin;
import com.homebound.core.model.PinColors;
import com.homebound.core.ui.Palette;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.List;
import java.util.Locale;

/**
 * The pin dialog (WF-03). Creates a custom pin (FR-03) or edits / deletes an existing one (FR-09).
 * World Origin and Home / Respawn can be recolored but not renamed or deleted.
 */
public final class PinEditScreen extends Screen {
    private static final int BOX_W = 220;
    private static final int BOX_H = 150;
    private static final int SWATCH = 18;
    private static final int SWATCH_GAP = 4;

    private final MapScreen parent;
    private final NavSession session;
    /** Null when creating a new pin. */
    private final Pin existing;
    private final String dimension;
    private final int x;
    private final int y;
    private final int z;
    private int color;
    private String nameText;
    private EditBox name;

    private PinEditScreen(MapScreen parent, NavSession session, Pin existing,
                          String dimension, int x, int y, int z, int color, String nameText) {
        super(Component.translatable(existing == null ? "screen.homebound.new_pin" : "screen.homebound.edit_pin"));
        this.parent = parent;
        this.session = session;
        this.existing = existing;
        this.dimension = dimension;
        this.x = x;
        this.y = y;
        this.z = z;
        this.color = color;
        this.nameText = nameText;
    }

    static PinEditScreen create(MapScreen parent, NavSession session, String dimension, int x, int y, int z) {
        return new PinEditScreen(parent, session, null, dimension, x, y, z, session.suggestedColor(), "");
    }

    static PinEditScreen edit(MapScreen parent, NavSession session, Pin pin) {
        return new PinEditScreen(parent, session, pin, pin.dimension(), pin.x(), pin.y(), pin.z(), pin.color(), pin.name());
    }

    private boolean locked() {
        return existing != null && existing.type().isLocked();
    }

    private int boxLeft() {
        return (width - BOX_W) / 2;
    }

    private int boxTop() {
        return (height - BOX_H) / 2;
    }

    private int swatchLeft() {
        int total = PinColors.SWATCHES.size() * (SWATCH + SWATCH_GAP) - SWATCH_GAP;
        return (width - total) / 2;
    }

    private int swatchTop() {
        return boxTop() + 80;
    }

    @Override
    protected void init() {
        int left = boxLeft();
        int top = boxTop();

        name = new EditBox(font, left + 10, top + 34, BOX_W - 20, 20, Component.translatable("screen.homebound.name"));
        name.setMaxLength(32);
        name.setValue(nameText);
        name.setResponder(text -> nameText = text);
        if (existing == null) {
            name.setHint(Component.literal(session.suggestedName()).withStyle(ChatFormatting.DARK_GRAY));
        }
        if (locked()) {
            name.setEditable(false);
        }
        addRenderableWidget(name);
        if (!locked()) {
            setInitialFocus(name);
        }

        int buttonsY = top + BOX_H - 28;
        int bw = 64;
        if (existing == null) {
            addRenderableWidget(Button.builder(Component.translatable("screen.homebound.save"), b -> save())
                    .bounds(left + BOX_W / 2 - bw - 3, buttonsY, bw, 20).build());
            addRenderableWidget(Button.builder(Component.translatable("gui.cancel"), b -> onClose())
                    .bounds(left + BOX_W / 2 + 3, buttonsY, bw, 20).build());
        } else {
            addRenderableWidget(Button.builder(Component.translatable("screen.homebound.save"), b -> save())
                    .bounds(left + 10, buttonsY, bw, 20).build());
            addRenderableWidget(Button.builder(Component.translatable("gui.cancel"), b -> onClose())
                    .bounds(left + 10 + bw + 4, buttonsY, bw, 20).build());
            Button delete = addRenderableWidget(Button.builder(
                            Component.translatable("screen.homebound.delete").withStyle(ChatFormatting.RED), b -> delete())
                    .bounds(left + BOX_W - 10 - bw, buttonsY, bw, 20).build());
            if (locked()) {
                delete.active = false;
                delete.setTooltip(Tooltip.create(Component.translatable("screen.homebound.locked_delete")));
            }
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        parent.render(g, -1, -1, partialTick); // the map stays visible behind the dialog
        g.fill(0, 0, width, height, Palette.BACKDROP);

        int left = boxLeft();
        int top = boxTop();
        g.fill(left - 1, top - 1, left + BOX_W + 1, top + BOX_H + 1, Palette.BORDER);
        g.fill(left, top, left + BOX_W, top + BOX_H, Palette.DIALOG_BG);

        g.drawCenteredString(font, title, width / 2, top + 8, Palette.TEXT);
        g.drawString(font, Component.translatable("screen.homebound.name"), left + 10, top + 23, Palette.TEXT_DIM, false);
        if (locked()) {
            g.drawString(font, Component.translatable("screen.homebound.locked_name"), left + 10, top + 57, Palette.TEXT_DIM, false);
        }

        g.drawString(font, Component.translatable("screen.homebound.color"), left + 10, swatchTop() - 11, Palette.TEXT_DIM, false);
        List<Integer> swatches = PinColors.SWATCHES;
        for (int i = 0; i < swatches.size(); i++) {
            int sx = swatchLeft() + i * (SWATCH + SWATCH_GAP);
            int sy = swatchTop();
            if (swatches.get(i) == color) {
                g.fill(sx - 2, sy - 2, sx + SWATCH + 2, sy + SWATCH + 2, Palette.TEXT);
            }
            g.fill(sx - 1, sy - 1, sx + SWATCH + 1, sy + SWATCH + 1, Palette.OUTLINE);
            g.fill(sx, sy, sx + SWATCH, sy + SWATCH, swatches.get(i));
        }

        String where = String.format(Locale.ROOT, "%d, %d, %d  ·  %s", x, y, z, dimensionName(dimension));
        g.drawCenteredString(font, where, width / 2, swatchTop() + SWATCH + 6, Palette.TEXT_DIM);

        super.render(g, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        List<Integer> swatches = PinColors.SWATCHES;
        for (int i = 0; i < swatches.size(); i++) {
            int sx = swatchLeft() + i * (SWATCH + SWATCH_GAP);
            int sy = swatchTop();
            if (mouseX >= sx && mouseX < sx + SWATCH && mouseY >= sy && mouseY < sy + SWATCH) {
                color = swatches.get(i);
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
            save();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public void onClose() {
        if (minecraft != null) {
            minecraft.setScreen(parent);
        }
    }

    private void save() {
        if (existing == null) {
            Pin pin = session.addCustomPin(nameText, dimension, x, y, z, color);
            parent.select(pin.id());
        } else {
            if (!locked() && !nameText.isBlank() && !nameText.strip().equals(existing.name())) {
                session.renamePin(existing.id(), nameText);
            }
            if (color != existing.color()) {
                session.recolorPin(existing.id(), color);
            }
            parent.select(existing.id());
        }
        onClose();
    }

    private void delete() {
        if (existing != null && session.removePin(existing.id())) {
            parent.select(null);
        }
        onClose();
    }

    /** "minecraft:the_nether" -> "The Nether". */
    static String dimensionName(String id) {
        String path = id.substring(id.indexOf(':') + 1);
        StringBuilder out = new StringBuilder();
        for (String word : path.split("_")) {
            if (!word.isEmpty()) {
                if (!out.isEmpty()) {
                    out.append(' ');
                }
                out.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
            }
        }
        return out.toString();
    }
}
