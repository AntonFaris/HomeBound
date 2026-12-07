package com.homebound.platform.map;

import com.homebound.core.NavSession;
import com.homebound.core.model.Pin;
import com.homebound.core.model.PinColors;
import com.homebound.platform.ui.Vanilla;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.BannerBlock;

/**
 * How a pin looks, using Minecraft's own pieces: World Origin is the compass (it points at world spawn
 * in vanilla too), Home is a bed (or a respawn anchor outside the overworld), custom pins are banners.
 */
public final class PinLook {
    private PinLook() {
    }

    public static DyeColor dye(int color) {
        return DyeColor.byId(PinColors.dyeId(color));
    }

    public static int mapIcon(Pin pin) {
        return switch (pin.type()) {
            case WORLD_ORIGIN -> Vanilla.ICON_TARGET_POINT;
            case HOME_RESPAWN -> Vanilla.ICON_MANSION;
            case CUSTOM -> Vanilla.ICON_FIRST_BANNER + dye(pin.color()).getId();
        };
    }

    public static ItemStack item(Pin pin) {
        return switch (pin.type()) {
            case WORLD_ORIGIN -> new ItemStack(Items.COMPASS);
            case HOME_RESPAWN -> new ItemStack(NavSession.OVERWORLD.equals(pin.dimension()) ? Items.RED_BED : Items.RESPAWN_ANCHOR);
            case CUSTOM -> banner(pin.color());
        };
    }

    public static ItemStack banner(int color) {
        return new ItemStack(BannerBlock.byColor(dye(color)));
    }

    /** RGB of the pin's dye, 0..1, for the beacon beam. */
    public static float[] beamColor(Pin pin) {
        return dye(pin.color()).getTextureDiffuseColors();
    }
}
