package com.homebound;

import com.homebound.config.HomeBoundConfig;
import com.homebound.platform.ClientEvents;
import com.mojang.logging.LogUtils;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLEnvironment;
import org.slf4j.Logger;

@Mod(HomeBound.MODID)
public class HomeBound {
    public static final String MODID = "homebound";
    public static final Logger LOGGER = LogUtils.getLogger();

    public HomeBound(FMLJavaModLoadingContext context) {
        // Client-only mod: on a dedicated server it loads but does nothing.
        if (FMLEnvironment.dist == Dist.CLIENT) {
            context.registerConfig(ModConfig.Type.CLIENT, HomeBoundConfig.SPEC);
            ClientEvents.init(context.getModEventBus());
            ClientEvents.registerConfigScreen(context);
        }
        LOGGER.info("HomeBound loaded");
    }
}
