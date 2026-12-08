package com.stradaos.launcher;

import android.annotation.SuppressLint;
import android.content.Context;
import android.os.Build;
import android.view.ViewGroup;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;

/**
 * Modelo 3D del vehículo (tema Kia). Un .glb que se copia a la memoria de la app y se muestra girando en un WebView
 * con three.js (assets/car3d, licencia MIT), sin salir a internet: las páginas y el modelo se sirven desde aquí.
 * Necesita Android 5.0 o más (WebView con WebGL); en versiones anteriores se sigue usando la foto.
 */
@android.annotation.TargetApi(21)
final class Car3D {
    private Car3D() { }

    private static final String HOST = "stradaos.local";
    private static WebView current;

    static boolean supported() { return Build.VERSION.SDK_INT >= 21; }

    static File file(Context c) { return new File(c.getFilesDir(), "car3d.glb"); }

    static boolean has(Context c) { return supported() && file(c).length() > 0; }

    /** Copia el .glb elegido a la memoria de la app. */
    static void install(Context c, InputStream in) throws Exception {
        File tmp = new File(c.getFilesDir(), "car3d.tmp");
        OutputStream out = new FileOutputStream(tmp);
        try {
            byte[] buf = new byte[64 * 1024];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        } finally {
            try { out.close(); } catch (Throwable ignored) { }
            try { in.close(); } catch (Throwable ignored) { }
        }
        File dst = file(c);
        if (dst.exists()) dst.delete();
        if (!tmp.renameTo(dst)) throw new java.io.IOException("no se pudo guardar el modelo");
    }

    static void delete(Context c) { file(c).delete(); }

    /** El visor. Devuelve null si el equipo no lo soporta o falla al crearse (se usa la foto). */
    @SuppressLint("SetJavaScriptEnabled")
    static WebView create(final Context c) {
        if (!has(c)) return null;
        try {
            release();
            WebView wv = new WebView(c);
            wv.setBackgroundColor(0);
            wv.setVerticalScrollBarEnabled(false);
            wv.setHorizontalScrollBarEnabled(false);
            wv.setOverScrollMode(WebView.OVER_SCROLL_NEVER);
            WebSettings st = wv.getSettings();
            st.setJavaScriptEnabled(true);
            st.setAllowFileAccess(false);
            st.setCacheMode(WebSettings.LOAD_NO_CACHE);
            wv.setWebViewClient(new WebViewClient() {
                @Override public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
                    try {
                        if (r == null || r.getUrl() == null || !HOST.equals(r.getUrl().getHost())) return null;
                        String p = r.getUrl().getPath();
                        if (p == null || "/".equals(p)) p = "/index.html";
                        String name = p.substring(1);
                        if (name.equals("car3d.glb")) {
                            File f = file(c);
                            if (!f.exists()) return null;
                            return new WebResourceResponse("model/gltf-binary", null, new FileInputStream(f));
                        }
                        if (name.indexOf('/') >= 0 || name.indexOf("..") >= 0) return null;
                        String mime = name.endsWith(".html") ? "text/html" : name.endsWith(".js") ? "application/javascript" : null;
                        if (mime == null) return null;
                        return new WebResourceResponse(mime, "UTF-8", c.getAssets().open("car3d/" + name));
                    } catch (Throwable e) { return null; }
                }
            });
            current = wv;
            wv.loadUrl("https://" + HOST + "/index.html?m=" + file(c).lastModified());
            return wv;
        } catch (Throwable e) {
            current = null;
            return null;
        }
    }

    /** Libera el visor anterior (al reconstruir la pantalla). */
    static void release() {
        WebView w = current;
        current = null;
        if (w == null) return;
        try {
            if (w.getParent() instanceof ViewGroup) ((ViewGroup) w.getParent()).removeView(w);
            w.destroy();
        } catch (Throwable ignored) { }
    }
}
