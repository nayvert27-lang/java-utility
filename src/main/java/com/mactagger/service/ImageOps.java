package com.mactagger.service;

import com.mactagger.model.Artwork;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;

/**
 * Чистые операции над обложкой (без JavaFX, без требований к потоку UI).
 * PNG-обложки остаются PNG (альфа сохраняется); всё остальное записывается как JPEG высокого качества.
 */
public final class ImageOps {

    private ImageOps() {
    }

    public static BufferedImage decode(Artwork art) throws IOException {
        BufferedImage img = ImageIO.read(new ByteArrayInputStream(art.data()));
        if (img == null) {
            throw new IOException("Unsupported image format (" + art.mimeType() + ")");
        }
        return img;
    }

    /** Обрезает по заданному пиксельному прямоугольнику, ограничивая границами изображения. */
    public static Artwork crop(Artwork art, int x, int y, int w, int h) throws IOException {
        BufferedImage src = decode(art);
        int cx = Math.max(0, Math.min(x, src.getWidth() - 1));
        int cy = Math.max(0, Math.min(y, src.getHeight() - 1));
        int cw = Math.max(1, Math.min(w, src.getWidth() - cx));
        int ch = Math.max(1, Math.min(h, src.getHeight() - cy));
        // Копируем в новое изображение, чтобы результат не удерживал в памяти весь исходный растр.
        BufferedImage out = new BufferedImage(cw, ch, argbOrRgb(src));
        Graphics2D g = out.createGraphics();
        g.drawImage(src, 0, 0, cw, ch, cx, cy, cx + cw, cy + ch, null);
        g.dispose();
        return encode(out, art.mimeType());
    }

    /** Преобразует в чёрно-белое по яркости Rec. 709; альфа сохраняется. */
    public static Artwork grayscale(Artwork art) throws IOException {
        BufferedImage src = decode(art);
        int w = src.getWidth();
        int h = src.getHeight();
        BufferedImage out = new BufferedImage(w, h, argbOrRgb(src));
        int[] row = new int[w];
        for (int y = 0; y < h; y++) {
            src.getRGB(0, y, w, 1, row, 0, w);
            for (int x = 0; x < w; x++) {
                int p = row[x];
                int r = p >> 16 & 0xFF;
                int g = p >> 8 & 0xFF;
                int b = p & 0xFF;
                int l = (int) Math.round(0.2126 * r + 0.7152 * g + 0.0722 * b);
                row[x] = (p & 0xFF000000) | l << 16 | l << 8 | l;
            }
            out.setRGB(0, y, w, 1, row, 0, w);
        }
        return encode(out, art.mimeType());
    }

    public static Artwork encode(BufferedImage img, String mime) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        if ("image/png".equals(mime)) {
            ImageIO.write(img, "png", out);
            return new Artwork(out.toByteArray(), "image/png");
        }
        // В JPEG нет альфа-канала: заливаем белым.
        BufferedImage rgb = img;
        if (img.getType() != BufferedImage.TYPE_INT_RGB) {
            rgb = new BufferedImage(img.getWidth(), img.getHeight(), BufferedImage.TYPE_INT_RGB);
            Graphics2D g = rgb.createGraphics();
            g.setColor(Color.WHITE);
            g.fillRect(0, 0, rgb.getWidth(), rgb.getHeight());
            g.drawImage(img, 0, 0, null);
            g.dispose();
        }
        ImageWriter writer = ImageIO.getImageWritersByFormatName("jpeg").next();
        try (ImageOutputStream ios = ImageIO.createImageOutputStream(out)) {
            writer.setOutput(ios);
            ImageWriteParam param = writer.getDefaultWriteParam();
            param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            param.setCompressionQuality(0.93f);
            writer.write(null, new IIOImage(rgb, null, null), param);
        } finally {
            writer.dispose();
        }
        return new Artwork(out.toByteArray(), "image/jpeg");
    }

    private static int argbOrRgb(BufferedImage src) {
        return src.getColorModel().hasAlpha() ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB;
    }
}
