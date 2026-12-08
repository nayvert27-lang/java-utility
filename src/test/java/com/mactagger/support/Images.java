package com.mactagger.support;

import com.mactagger.model.Artwork;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;

/** Генерирует тестовые обложки и считывает пиксели обратно. */
public final class Images {

    public static final int RED = 0xE02020;
    public static final int BLUE = 0x2020E0;

    private Images() {
    }

    /** Левая половина красная, правая синяя. */
    public static Artwork twoTone(String format, int w, int h) {
        return encode(twoToneImage(w, h, false), format);
    }

    public static Artwork twoToneWithAlpha(int w, int h) {
        return encode(twoToneImage(w, h, true), "png");
    }

    private static BufferedImage twoToneImage(int w, int h, boolean alpha) {
        BufferedImage img = new BufferedImage(w, h, alpha ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int rgb = x < w / 2 ? RED : BLUE;
                img.setRGB(x, y, (alpha ? 0x80000000 : 0) | rgb);
            }
        }
        return img;
    }

    public static Artwork encode(BufferedImage img, String format) {
        try {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            ImageIO.write(img, format, bos);
            return Artwork.of(bos.toByteArray());
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    public static BufferedImage decode(Artwork a) {
        try {
            return ImageIO.read(new ByteArrayInputStream(a.data()));
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    /** RGB пикселя (без альфа-канала). */
    public static int rgb(Artwork a, int x, int y) {
        return decode(a).getRGB(x, y) & 0xFFFFFF;
    }

    public static boolean isGray(int rgb, int tolerance) {
        int r = rgb >> 16 & 0xFF;
        int g = rgb >> 8 & 0xFF;
        int b = rgb & 0xFF;
        return Math.abs(r - g) <= tolerance && Math.abs(g - b) <= tolerance;
    }
}
