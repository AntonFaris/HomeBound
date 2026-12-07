package com.homebound.platform.map;

import com.homebound.HomeBound;
import com.homebound.core.map.MapTiles;
import com.homebound.core.model.ChunkKey;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.material.MapColor;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * GPU textures for the map, one per 8 x 8 chunk region (128 x 128, a vanilla map's size). A region is
 * re-uploaded only when one of its chunks was repainted. Least recently drawn regions are freed past a cap.
 */
public final class MapTextures {
    private static final int MAX_TEXTURES = 512;
    private static int counter;

    private final Map<String, Region> regions = new LinkedHashMap<>(64, 0.75f, true);

    private static final class Region {
        final DynamicTexture texture;
        final ResourceLocation id;
        int stamp = -1;

        Region(DynamicTexture texture, ResourceLocation id) {
            this.texture = texture;
            this.id = id;
        }
    }

    /** The texture for a region, (re)drawn from the tiles if they changed. Render thread only. */
    public ResourceLocation get(MapTiles tiles, String dim, long region) {
        String key = dim + "|" + region;
        Region r = regions.get(key);
        if (r == null) {
            DynamicTexture texture = new DynamicTexture(MapTiles.REGION_PIXELS, MapTiles.REGION_PIXELS, true);
            ResourceLocation id = ResourceLocation.fromNamespaceAndPath(HomeBound.MODID, "map_region_" + (counter++));
            Minecraft.getInstance().getTextureManager().register(id, texture);
            r = new Region(texture, id);
            regions.put(key, r);
            trim();
        }
        int stamp = tiles.stamp(dim, region);
        if (r.stamp != stamp) {
            draw(r.texture.getPixels(), tiles, dim, region);
            r.texture.upload();
            r.stamp = stamp;
        }
        return r.id;
    }

    private static void draw(NativeImage image, MapTiles tiles, String dim, long region) {
        if (image == null) {
            return;
        }
        int baseX = ChunkKey.x(region) * MapTiles.REGION_CHUNKS;
        int baseZ = ChunkKey.z(region) * MapTiles.REGION_CHUNKS;
        for (int cz = 0; cz < MapTiles.REGION_CHUNKS; cz++) {
            for (int cx = 0; cx < MapTiles.REGION_CHUNKS; cx++) {
                MapTiles.Tile tile = tiles.get(dim, ChunkKey.pack(baseX + cx, baseZ + cz));
                for (int i = 0; i < 256; i++) {
                    int px = cx * 16 + (i & 15);
                    int pz = cz * 16 + (i >> 4);
                    // packed color 0 is "nothing here": transparent, so the parchment shows through
                    image.setPixelRGBA(px, pz, tile == null ? 0 : MapColor.getColorFromPackedId(tile.colors()[i] & 0xFF));
                }
            }
        }
    }

    private void trim() {
        Iterator<Map.Entry<String, Region>> it = regions.entrySet().iterator();
        while (regions.size() > MAX_TEXTURES && it.hasNext()) {
            release(it.next().getValue());
            it.remove();
        }
    }

    public void clear() {
        regions.values().forEach(MapTextures::release);
        regions.clear();
    }

    private static void release(Region r) {
        Minecraft.getInstance().getTextureManager().release(r.id);
    }
}
