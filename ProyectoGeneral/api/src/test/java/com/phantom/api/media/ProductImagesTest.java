package com.phantom.api.media;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.file.Path;
import java.util.concurrent.Executors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ProductImagesTest {
    @TempDir Path directory;

    @Test
    void publicaLasCuatroVariantesInclusoConCargasSimultaneas() throws Exception {
        var images = new ProductImages(directory.toString());
        var source = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(640, 360, BufferedImage.TYPE_INT_RGB), "png", source);
        var file = new MockMultipartFile("archivo", "producto.png", "image/png", source.toByteArray());

        String url;
        try (var pool = Executors.newFixedThreadPool(2)) {
            var first = pool.submit(() -> images.save(file));
            var second = pool.submit(() -> images.save(file));
            url = first.get();
            assertEquals(url, second.get());
        }
        var hash = url.split("/")[2];
        for (int size : new int[]{192, 384, 768, 1200}) {
            var variant = ImageIO.read(directory.resolve(hash).resolve(size + ".jpg").toFile());
            assertEquals(size, variant.getWidth());
            assertEquals(size, variant.getHeight());
        }
    }

    @Test
    void rechazaContenidoAunqueLaExtensionYElMimeDeclarenImagen() {
        var images = new ProductImages(directory.toString());
        var file = new MockMultipartFile("archivo", "producto.png", "image/png", new byte[]{1, 2, 3});
        assertThrows(IllegalArgumentException.class, () -> images.save(file));
    }
}
