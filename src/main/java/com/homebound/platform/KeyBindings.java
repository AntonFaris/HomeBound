package com.homebound.platform;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.settings.KeyConflictContext;
import org.lwjgl.glfw.GLFW;

/** HomeBound's keybinds. They show up under Options > Controls > Key Binds > HomeBound and can be remapped. */
public final class KeyBindings {
    public static final String CATEGORY = "key.categories.homebound";

    /** FR-06: opens the map. Defaults to M (unbound in vanilla 1.20.1). */
    public static final KeyMapping OPEN_MAP = new KeyMapping("key.homebound.open_map",
            KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_M, CATEGORY);

    private KeyBindings() {
    }

    static void onRegister(RegisterKeyMappingsEvent event) {
        event.register(OPEN_MAP);
    }
}
