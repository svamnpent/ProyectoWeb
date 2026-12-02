package com.phantom.api.media;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.stream.FileImageOutputStream;
import javax.imageio.stream.MemoryCacheImageInputStream;
import java.awt.Color;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Set;

@Service
public class ProductImages {
    private static final int[] WIDTHS = {192, 384, 768, 1200};
    private static final Set<String> FORMATS = Set.of("jpeg", "png");
    private static final int MAX_PIXELS = 16_000_000;
    private static final long MAX_BYTES = 5 * 1024 * 1024;
    private final Path directory;

    public ProductImages(@Value("${app.media.directory:media}") String directory) {
        this.directory = Path.of(directory).toAbsolutePath().normalize();
    }

    public String save(MultipartFile file) throws IOException {
        if (file.isEmpty() || file.getSize() > MAX_BYTES) {
            throw new IllegalArgumentException("Selecciona una imagen JPEG o PNG de hasta 5 MB.");
        }

        byte[] bytes = file.getBytes();
        String key = key(bytes);
        Path target = directory.resolve(key);
        if (published(target)) {
            return url(key);
        }

        BufferedImage source = readImage(bytes);
        Files.createDirectories(directory);
        Path temporary = Files.createTempDirectory(directory, ".upload-");
        try {
            for (int width : WIDTHS) {
                writeVariant(source, width, temporary.resolve(width + ".jpg"));
            }
            // El directorio temporal tiene permisos privados. Nginx sirve las variantes como otro usuario.
            if (Files.getFileStore(temporary).supportsFileAttributeView("posix")) {
                Files.setPosixFilePermissions(temporary, PosixFilePermissions.fromString("rwxr-xr-x"));
                for (int width : WIDTHS) {
                    Files.setPosixFilePermissions(temporary.resolve(width + ".jpg"),
                            PosixFilePermissions.fromString("rw-r--r--"));
                }
            }
            try {
                Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE);
            } catch (IOException publishError) {
                if (!published(target)) {
                    throw publishError;
                }
            }
        } finally {
            if (Files.isDirectory(temporary)) {
                try (var paths = Files.walk(temporary)) {
                    for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
                        Files.deleteIfExists(path);
                    }
                }
            }
        }
        return url(key);
    }

    private boolean published(Path directory) {
        for (int width : WIDTHS) {
            if (!Files.isRegularFile(directory.resolve(width + ".jpg"))) {
                return false;
            }
        }
        return true;
    }

    private BufferedImage readImage(byte[] bytes) {
        try (var input = new MemoryCacheImageInputStream(new ByteArrayInputStream(bytes))) {
            var readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) {
                throw new IllegalArgumentException("Solo se admiten imágenes JPEG o PNG.");
            }
            var reader = readers.next();
            try {
                reader.setInput(input, true, true);
                if (!FORMATS.contains(reader.getFormatName().toLowerCase(Locale.ROOT))) {
                    throw new IllegalArgumentException("Solo se admiten imágenes JPEG o PNG.");
                }
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                if ((long) width * height > MAX_PIXELS) {
                    throw new IllegalArgumentException("La imagen supera los 16 megapíxeles.");
                }
                return reader.read(0);
            } finally {
                reader.dispose();
            }
        } catch (IOException invalidImage) {
            throw new IllegalArgumentException("No se pudo leer la imagen. Verifica el archivo.");
        }
    }

    private void writeVariant(BufferedImage original, int width, Path output) throws IOException {
        var variant = new BufferedImage(width, width, BufferedImage.TYPE_INT_RGB);
        var graphic = variant.createGraphics();
        try {
            graphic.setColor(new Color(245, 245, 245));
            graphic.fillRect(0, 0, width, width);
            graphic.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            double scale = (double) width / Math.max(original.getWidth(), original.getHeight());
            int w = Math.max(1, (int) Math.round(original.getWidth() * scale));
            int h = Math.max(1, (int) Math.round(original.getHeight() * scale));
            graphic.drawImage(original, (width - w) / 2, (width - h) / 2, w, h, null);
        } finally {
            graphic.dispose();
        }
        var writer = ImageIO.getImageWritersByFormatName("jpeg").next();
        try (var file = new FileImageOutputStream(output.toFile())) {
            writer.setOutput(file);
            var params = writer.getDefaultWriteParam();
            params.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            params.setCompressionQuality(.78f);
            writer.write(null, new IIOImage(variant, null, null), params);
        } finally {
            writer.dispose();
        }
    }

    private String key(byte[] bytes) {
        try {
            MessageDigest hash = MessageDigest.getInstance("SHA-256");
            hash.update((byte) 1); // Cambiar al modificar el formato de las variantes.
            return HexFormat.of().formatHex(hash.digest(bytes));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    private String url(String key) {
        return "/media/" + key + "/768.jpg";
    }
}
