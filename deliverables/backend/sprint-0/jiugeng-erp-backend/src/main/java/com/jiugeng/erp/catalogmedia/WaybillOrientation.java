package com.jiugeng.erp.catalogmedia;

import com.twelvemonkeys.imageio.metadata.jpeg.JPEG;
import com.twelvemonkeys.imageio.metadata.jpeg.JPEGSegmentUtil;
import com.twelvemonkeys.imageio.metadata.tiff.TIFF;
import com.twelvemonkeys.imageio.metadata.tiff.TIFFReader;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import javax.imageio.stream.MemoryCacheImageInputStream;

/** Apply the phone's orientation before normalizing the JPEG without its private metadata. */
final class WaybillOrientation {
    private WaybillOrientation() {}

    private static int orientation(byte[] source) {
        try (var stream = new MemoryCacheImageInputStream(new ByteArrayInputStream(source))) {
            for (var segment : JPEGSegmentUtil.readSegments(stream, JPEG.APP1, "Exif")) {
                try (var data = segment.segmentData()) {
                    data.skipNBytes(6); // Exif followed by two NUL bytes
                    try (var tiff = new MemoryCacheImageInputStream(data)) {
                        var field = new TIFFReader().read(tiff).getEntryById(TIFF.TAG_ORIENTATION);
                        if (field != null && field.getValue() instanceof Number n) return n.intValue();
                    }
                }
            }
        } catch (IOException | RuntimeException ignored) {
            // Optional metadata can be invalid on an otherwise fully decoded image.
        }
        return 1;
    }

    static BufferedImage apply(BufferedImage image, byte[] source) {
        int w = image.getWidth(), h = image.getHeight(), orientation = orientation(source);
        var transform = switch (orientation) {
            case 2 -> new AffineTransform(-1, 0, 0, 1, w, 0);
            case 3 -> new AffineTransform(-1, 0, 0, -1, w, h);
            case 4 -> new AffineTransform(1, 0, 0, -1, 0, h);
            case 5 -> new AffineTransform(0, 1, 1, 0, 0, 0);
            case 6 -> new AffineTransform(0, 1, -1, 0, h, 0);
            case 7 -> new AffineTransform(0, -1, -1, 0, h, w);
            case 8 -> new AffineTransform(0, -1, 1, 0, 0, w);
            default -> null;
        };
        if (transform == null) return image;
        var out = new BufferedImage(orientation >= 5 ? h : w, orientation >= 5 ? w : h, BufferedImage.TYPE_INT_RGB);
        var g = out.createGraphics();
        try { g.drawImage(image, transform, null); } finally { g.dispose(); }
        return out;
    }
}
