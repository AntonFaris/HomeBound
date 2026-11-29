package com.homebound;

import com.mojang.logging.LogUtils;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.slf4j.Logger;

@Mod(HomeBound.MODID)
public class HomeBound {
    public static final String MODID = "homebound";
    public static final Logger LOGGER = LogUtils.getLogger();

    public HomeBound(FMLJavaModLoadingContext context) {
        LOGGER.info("HomeBound loaded");
    }
}
