package com.mactagger.image;

import com.mactagger.model.Artwork;
import com.mactagger.service.ImageOps;
import com.mactagger.support.Images;
import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.awt.image.BufferedImage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@Epic("Cover art")
@Feature("Image processing")
@Tag("unit")
class ImageOpsTest {

    @ParameterizedTest(name = "crop({0},{1},{2}×{3}) of 100×60 → {4}×{5}")
    @CsvSource({
            "0,  0,  100, 60, 100, 60",   // всё изображение
            "10, 10, 30,  20, 30,  20",   // внутри
            "60, 0,  40,  60, 40,  60",   // правая половина
            "90, 50, 500, 500, 10, 10",   // выход за границы обрезается по краю
            "-5, -5, 20,  20, 20,  20",   // отрицательное начало обрезается до 0
            "10, 10, 0,   0,  1,   1"     // вырожденный прямоугольник всё равно даёт пиксель
    })
    void cropProducesExpectedDimensions(int x, int y, int w, int h, int ew, int eh) throws Exception {
        Artwork cropped = ImageOps.crop(Images.twoTone("png", 100, 60), x, y, w, h);
        BufferedImage img = Images.decode(cropped);
        assertThat(img.getWidth()).isEqualTo(ew);
        assertThat(img.getHeight()).isEqualTo(eh);
    }

    @Test
    void cropKeepsTheCorrectPixels() throws Exception {
        Artwork src = Images.twoTone("png", 100, 60);       // красный | синий, разделены по x=50
        assertThat(Images.rgb(ImageOps.crop(src, 0, 0, 40, 60), 5, 5)).isEqualTo(Images.RED);
        assertThat(Images.rgb(ImageOps.crop(src, 60, 0, 40, 60), 5, 5)).isEqualTo(Images.BLUE);
        Artwork straddle = ImageOps.crop(src, 40, 0, 20, 60);   // 10 px красного + 10 px синего
        assertThat(Images.rgb(straddle, 2, 5)).isEqualTo(Images.RED);
        assertThat(Images.rgb(straddle, 17, 5)).isEqualTo(Images.BLUE);
    }

    @Test
    void squareCropOfALandscapeImage() throws Exception {
        Artwork square = ImageOps.crop(Images.twoTone("jpg", 600, 400), 100, 0, 400, 400);
        assertThat(Images.decode(square).getWidth()).isEqualTo(Images.decode(square).getHeight()).isEqualTo(400);
    }

    @Test
    void formatIsPreserved() throws Exception {
        assertThat(ImageOps.crop(Images.twoTone("png", 40, 40), 0, 0, 20, 20).mimeType()).isEqualTo("image/png");
        assertThat(ImageOps.crop(Images.twoTone("jpg", 40, 40), 0, 0, 20, 20).mimeType()).isEqualTo("image/jpeg");
        assertThat(ImageOps.grayscale(Images.twoTone("png", 40, 40)).mimeType()).isEqualTo("image/png");
        assertThat(ImageOps.grayscale(Images.twoTone("jpg", 40, 40)).mimeType()).isEqualTo("image/jpeg");
    }

    @Test
    void grayscaleRemovesAllColourAndKeepsSize() throws Exception {
        Artwork g = ImageOps.grayscale(Images.twoTone("jpg", 64, 32));
        BufferedImage img = Images.decode(g);
        assertThat(img.getWidth()).isEqualTo(64);
        assertThat(img.getHeight()).isEqualTo(32);
        for (int x : new int[]{4, 31, 32, 60}) {
            assertThat(Images.isGray(img.getRGB(x, 10) & 0xFFFFFF, 3)).as("x=" + x).isTrue();
        }
    }

    @Test
    void grayscaleKeepsDistinctToneOrdering() throws Exception {
        // красный (E02020) и синий (2020E0) имеют разную яркость, поэтому должны оставаться различимыми
        BufferedImage img = Images.decode(ImageOps.grayscale(Images.twoTone("png", 40, 40)));
        int red = img.getRGB(5, 5) & 0xFF;
        int blue = img.getRGB(35, 5) & 0xFF;
        assertThat(red).isGreaterThan(blue);
    }

    @Test
    void grayscalePreservesTransparency() throws Exception {
        int p = Images.decode(ImageOps.grayscale(Images.twoToneWithAlpha(20, 20))).getRGB(2, 2);
        assertThat(p >>> 24).isEqualTo(0x80);
    }

    @Test
    void undecodableDataIsReportedAsIoError() {
        Artwork junk = new Artwork(new byte[]{1, 2, 3, 4}, "image/jpeg");
        assertThatThrownBy(() -> ImageOps.crop(junk, 0, 0, 1, 1)).isInstanceOf(java.io.IOException.class);
        assertThatThrownBy(() -> ImageOps.grayscale(junk)).isInstanceOf(java.io.IOException.class);
    }

    @Test
    void mimeTypeIsSniffedFromBytes() {
        assertThat(Artwork.of(Images.twoTone("png", 8, 8).data()).mimeType()).isEqualTo("image/png");
        assertThat(Artwork.of(Images.twoTone("jpg", 8, 8).data()).mimeType()).isEqualTo("image/jpeg");
    }
}
