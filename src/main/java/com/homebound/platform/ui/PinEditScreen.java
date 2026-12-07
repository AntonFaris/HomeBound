package com.homebound.platform.ui;

import com.homebound.core.NavSession;
import com.homebound.core.model.Pin;
import com.homebound.core.model.PinColors;
import com.homebound.core.ui.Palette;
import com.homebound.platform.map.PinLook;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.List;

/**
 * The pin dialog (WF-03) on a grey vanilla panel. Creates a custom pin (FR-03) or edits / deletes one (FR-09).
 * Colors are picked from banner items in inventory slots. World Origin and Home / Respawn can be recolored
 * but not renamed or deleted.
 */
public final class PinEditScreen extends Screen {
    private static final int BOX_W = 200;
    private static final int BOX_H = 130;
    private static final int SLOT = 18;
    private static final int SLOT_GAP = 4;

    private final MapScreen parent;
    private final NavSession session;
    private final Pin existing; // null when creating
    private final String dimension;
    private final int x;
    private final int y;
    private final int z;
    private int color;
    private String nameText;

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

    private int left() {
        return (width - BOX_W) / 2;
    }

    private int top() {
        return (height - BOX_H) / 2;
    }

    private int slotsLeft() {
        return (width - (PinColors.SWATCHES.size() * (SLOT + SLOT_GAP) - SLOT_GAP)) / 2;
    }

    private int slotsTop() {
        return top() + 74;
    }

    @Override
    protected void init() {
        int left = left();
        int top = top();

        EditBox name = new EditBox(font, left + 10, top + 36, BOX_W - 20, 16, Component.translatable("screen.homebound.name"));
        name.setMaxLength(32);
        name.setValue(nameText);
        name.setResponder(text -> nameText = text);
        if (existing == null) {
            name.setHint(Component.literal(session.suggestedName()).withStyle(ChatFormatting.DARK_GRAY));
        }
        if (locked()) {
            name.setEditable(false);
            name.setTooltip(Tooltip.create(Component.translatable("screen.homebound.locked_name")));
        }
        addRenderableWidget(name);
        if (!locked()) {
            setInitialFocus(name);
        }

        int buttonsY = top + BOX_H - 27;
        int bw = 56;
        if (existing == null) {
            addRenderableWidget(Button.builder(Component.translatable("screen.homebound.save"), b -> save())
                    .bounds(left + BOX_W / 2 - bw - 2, buttonsY, bw, 20).build());
            addRenderableWidget(Button.builder(Component.translatable("gui.cancel"), b -> onClose())
                    .bounds(left + BOX_W / 2 + 2, buttonsY, bw, 20).build());
            return;
        }
        if (locked()) {
            // World Origin and Home / Respawn can't be deleted, so there's no Delete button at all (FR-09)
            addRenderableWidget(Button.builder(Component.translatable("screen.homebound.save"), b -> save())
                    .bounds(left + BOX_W / 2 - bw - 2, buttonsY, bw, 20).build());
            addRenderableWidget(Button.builder(Component.translatable("gui.cancel"), b -> onClose())
                    .bounds(left + BOX_W / 2 + 2, buttonsY, bw, 20).build());
            return;
        }
        addRenderableWidget(Button.builder(Component.translatable("screen.homebound.save"), b -> save())
                .bounds(left + 10, buttonsY, bw, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.cancel"), b -> onClose())
                .bounds(left + 10 + bw + 4, buttonsY, bw, 20).build());
        addRenderableWidget(Button.builder(
                        Component.translatable("screen.homebound.delete").withStyle(ChatFormatting.RED), b -> delete())
                .bounds(left + BOX_W - 10 - bw, buttonsY, bw, 20).build());
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        parent.render(g, -1, -1, partialTick);
        g.pose().pushPose();
        g.pose().translate(0, 0, 400); // above the map's items
        renderBackground(g);
        int left = left();
        int top = top();
        Vanilla.panel(g, left, top, BOX_W, BOX_H);

        g.renderItem(locked() ? PinLook.item(existing) : PinLook.banner(color), left + 8, top + 6);
        g.drawString(font, title, left + 28, top + 10, Palette.PANEL_TEXT, false);
        String where = dimensionName(dimension);
        g.drawString(font, where, left + BOX_W - 10 - font.width(where), top + 10, Palette.PANEL_TEXT_DIM, false);

        g.drawString(font, Component.translatable("screen.homebound.name"), left + 10, top + 26, Palette.PANEL_TEXT, false);
        g.drawString(font, Component.translatable("screen.homebound.color"), left + 10, slotsTop() - 10, Palette.PANEL_TEXT, false);
        List<Integer> swatches = PinColors.SWATCHES;
        for (int i = 0; i < swatches.size(); i++) {
            int sx = slotsLeft() + i * (SLOT + SLOT_GAP);
            int sy = slotsTop();
            Vanilla.slot(g, sx, sy);
            if (swatches.get(i) == color) {
                g.renderOutline(sx - 2, sy - 2, SLOT + 4, SLOT + 4, Palette.SLOT_PICKED);
            }
            g.renderItem(PinLook.banner(swatches.get(i)), sx + 1, sy + 1);
        }
        super.render(g, mouseX, mouseY, partialTick);
        g.pose().popPose();
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        List<Integer> swatches = PinColors.SWATCHES;
        for (int i = 0; i < swatches.size(); i++) {
            int sx = slotsLeft() + i * (SLOT + SLOT_GAP);
            int sy = slotsTop();
            if (mouseX >= sx && mouseX < sx + SLOT && mouseY >= sy && mouseY < sy + SLOT) {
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
