package vn.hoanglan.qlct.core;

import android.content.ContentResolver;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.net.Uri;

import androidx.exifinterface.media.ExifInterface;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;

/**
 * Thu nhỏ ảnh về cạnh dài 1600 px, xoay theo EXIF, nén JPEG — ảnh lưu trữ ≤ 500 KB (REQUIREMENTS F1.3 AC3,
 * DESIGN 3.1). Ảnh đủ nét để AI đọc chữ trên hóa đơn nhưng không làm chậm upload bằng 4G.
 */
public final class ImageCompressor {
    public static final int MAX_EDGE = 1600;
    public static final int MAX_BYTES = 500 * 1024;

    private ImageCompressor() {}

    public static byte[] compress(ContentResolver resolver, Uri uri) throws IOException {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        try (InputStream in = resolver.openInputStream(uri)) {
            BitmapFactory.decodeStream(in, null, bounds);
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) throw new IOException("Không đọc được ảnh");

        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inSampleSize = sampleSize(Math.max(bounds.outWidth, bounds.outHeight));
        Bitmap bitmap;
        try (InputStream in = resolver.openInputStream(uri)) {
            bitmap = BitmapFactory.decodeStream(in, null, opts);
        }
        if (bitmap == null) throw new IOException("Không đọc được ảnh");

        int rotation = 0;
        try (InputStream in = resolver.openInputStream(uri)) {
            if (in != null) rotation = new ExifInterface(in).getRotationDegrees();
        } catch (IOException ignored) {
            // không có EXIF: giữ nguyên hướng
        }

        float scale = Math.min(1f, (float) MAX_EDGE / Math.max(bitmap.getWidth(), bitmap.getHeight()));
        if (scale < 1f || rotation != 0) {
            Matrix m = new Matrix();
            m.postScale(scale, scale);
            m.postRotate(rotation);
            Bitmap transformed = Bitmap.createBitmap(bitmap, 0, 0, bitmap.getWidth(), bitmap.getHeight(), m, true);
            if (transformed != bitmap) bitmap.recycle();
            bitmap = transformed;
        }

        byte[] out = encode(bitmap, 80);
        for (int quality = 70; out.length > MAX_BYTES && quality >= 40; quality -= 10) out = encode(bitmap, quality);
        bitmap.recycle();
        return out;
    }

    static int sampleSize(int longEdge) {
        int sample = 1;
        while (longEdge / (sample * 2) >= MAX_EDGE) sample *= 2;
        return sample;
    }

    private static byte[] encode(Bitmap bitmap, int quality) {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        bitmap.compress(Bitmap.CompressFormat.JPEG, quality, bos);
        return bos.toByteArray();
    }
}
