package android.graphics;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;

import javax.imageio.ImageIO;

/** Remplace le BitmapFactory d'Android pendant les tests : lit un PNG ou un JPEG avec Java ; null si ce n'en est pas un. */
public class BitmapFactory {
    public static class Options {
        public boolean inJustDecodeBounds;
        public int inSampleSize = 1;
        public int outWidth;
        public int outHeight;
    }

    public static Bitmap decodeFile(String path) {
        try { return bitmap(ImageIO.read(new File(path))); } catch (IOException e) { return null; }
    }

    public static Bitmap decodeFile(String path, Options opts) {
        try {
            BufferedImage img = ImageIO.read(new File(path));
            if (img == null) return null;
            if (opts != null) {
                opts.outWidth = img.getWidth();
                opts.outHeight = img.getHeight();
                if (opts.inJustDecodeBounds) return null;
            }
            return bitmap(img);
        } catch (IOException e) { return null; }
    }

    public static Bitmap decodeByteArray(byte[] data, int offset, int length) {
        try { return bitmap(ImageIO.read(new ByteArrayInputStream(data, offset, length))); } catch (IOException e) { return null; }
    }

    public static Bitmap decodeByteArray(byte[] data, int offset, int length, Options opts) {
        try {
            BufferedImage img = ImageIO.read(new ByteArrayInputStream(data, offset, length));
            if (img == null) return null;
            if (opts != null) {
                opts.outWidth = img.getWidth();
                opts.outHeight = img.getHeight();
                if (opts.inJustDecodeBounds) return null;
            }
            return bitmap(img);
        } catch (IOException e) { return null; }
    }

    private static Bitmap bitmap(BufferedImage i) {
        return i == null ? null : Bitmap.of(i.getRGB(0, 0, i.getWidth(), i.getHeight(), null, 0, i.getWidth()), i.getWidth());
    }
}
