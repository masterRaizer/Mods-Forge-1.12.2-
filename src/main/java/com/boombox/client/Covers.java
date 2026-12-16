package com.boombox.client;

import com.boombox.Boombox;
import com.boombox.library.Track;
import com.boombox.net.MsgData;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.util.ResourceLocation;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** Cover pictures as textures, loaded lazily from the download cache. */
public final class Covers {
    private static final Map<String, ResourceLocation> textures = new HashMap<>();
    private static final Set<String> broken = new HashSet<>();

    private Covers() {}

    /** Texture of the track's cover, or null while it is not available. */
    public static ResourceLocation get(Track t) {
        if (t == null || !t.hasCover) return null;
        String k = t.id + "_" + t.rev;
        ResourceLocation rl = textures.get(k);
        if (rl != null || broken.contains(k)) return rl;
        File f = Downloads.file(t, MsgData.COVER);
        if (!f.isFile()) {
            Downloads.requestCover(t);
            return null;
        }
        try {
            BufferedImage img = ImageIO.read(f);
            if (img == null) throw new IOException("unreadable");
            DynamicTexture tex = new DynamicTexture(img);
            rl = Minecraft.getMinecraft().getTextureManager().getDynamicTextureLocation("boombox_cover", tex);
            textures.put(k, rl);
            return rl;
        } catch (IOException | RuntimeException e) {
            Boombox.LOG.debug("Boombox: bad cover {}: {}", f, e.toString());
            broken.add(k);
            f.delete();
            return null;
        }
    }

    static void loaded(Track t) {
        broken.remove(t.id + "_" + t.rev);
    }

    public static void clear() {
        for (ResourceLocation rl : textures.values()) Minecraft.getMinecraft().getTextureManager().deleteTexture(rl);
        textures.clear();
        broken.clear();
    }
}
