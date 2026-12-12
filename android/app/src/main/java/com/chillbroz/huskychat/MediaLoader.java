package com.chillbroz.huskychat;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.widget.ImageView;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.URI;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import javax.net.ssl.HttpsURLConnection;

final class MediaLoader {
    private static final LruCache<String, Bitmap> CACHE = new LruCache<>(64);
    private static final ExecutorService POOL = Executors.newFixedThreadPool(4);
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    static void load(ImageView target, String url) {
        if (target == null || url == null || !url.startsWith("https://")) return;
        target.setTag(url);
        Bitmap cached = CACHE.get(url);
        if (cached != null) {
            target.setImageBitmap(cached);
            return;
        }
        target.setImageBitmap(null);
        POOL.execute(() -> {
            HttpsURLConnection conn = null;
            try {
                conn = (HttpsURLConnection) URI.create(url).toURL().openConnection();
                conn.setConnectTimeout(8000);
                conn.setReadTimeout(10000);
                conn.setInstanceFollowRedirects(true);
                if (conn.getResponseCode() != 200) return;
                var out = new ByteArrayOutputStream();
                byte[] buf = new byte[8192];
                int n;
                try (InputStream in = conn.getInputStream()) {
                    while ((n = in.read(buf)) != -1) {
                        if (out.size() + n > 4_000_000) return;
                        out.write(buf, 0, n);
                    }
                }
                byte[] raw = out.toByteArray();
                BitmapFactory.Options opts = new BitmapFactory.Options();
                opts.inJustDecodeBounds = true;
                BitmapFactory.decodeByteArray(raw, 0, raw.length, opts);
                int maxDim = Math.max(opts.outWidth, opts.outHeight);
                int sample = 1;
                while (maxDim / sample > 640) sample *= 2;
                opts.inJustDecodeBounds = false;
                opts.inSampleSize = sample;
                Bitmap bmp = BitmapFactory.decodeByteArray(raw, 0, raw.length, opts);
                if (bmp == null) return;
                CACHE.put(url, bmp);
                MAIN.post(() -> {
                    if (url.equals(target.getTag())) {
                        target.setImageBitmap(bmp);
                    }
                });
            } catch (Exception ignored) {
            } finally {
                if (conn != null) conn.disconnect();
            }
        });
    }
}
