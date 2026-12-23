package home.tv;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.view.KeyEvent;
import android.webkit.JavascriptInterface;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

// The home screen itself: index.html from inside the app, plus a few things a web page can't fetch by itself.
class Page extends FrameLayout {
    static final String HOST = "home.local", START = "https://" + HOST + "/";
    WebView web;
    boolean ready, resting;
    volatile int plate = -1; // where the app being opened grew from (see Leaving)

    Page(Context c) {
        super(c);
        setBackgroundColor(0xFF0C0F13);
        make();
    }

    void make() {
        ready = false;
        // This app's own Home button service makes WebView think a screen reader is on, and describing
        // every change to it makes each button press slow. Nothing reads this page, so leave that off.
        web = new WebView(getContext()) {
            @Override public android.view.accessibility.AccessibilityNodeProvider getAccessibilityNodeProvider() { return null; }
        };
        web.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        web.setBackgroundColor(0xFF0C0F13);
        web.setDefaultFocusHighlightEnabled(false);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(true);
        s.setTextZoom(100);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE); // the live stations redirect to http streams
        web.addJavascriptInterface(new Bridge(), "TV");
        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) { return true; } // never leaves the page
            @Override public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
                return HOST.equals(r.getUrl().getHost()) ? local(r.getUrl()) : null;
            }
            @Override public void onPageFinished(WebView v, String url) { // also called when the page only switches views
                if (ready) return;
                ready = true;
                if (!resting) shown(true);
            }
            @Override public boolean onRenderProcessGone(WebView v, RenderProcessGoneDetail d) {
                removeView(v); // Android took the memory back, or it crashed: start it again
                v.destroy();
                make();
                return true;
            }
        });
        addView(web, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        web.loadUrl(START);
        web.requestFocus();
    }

    class Bridge {
        @JavascriptInterface public void plate(int place) { plate = place; }
        @JavascriptInterface public void bars(final boolean on, final int x, final int y, final boolean light) {
            post(() -> { if (HomeService.running != null) HomeService.running.bars(on, x, y, light); });
        }
        @JavascriptInterface public void open(final String name) { post(() -> Apps.open(getContext(), name)); }
        @JavascriptInterface public void video(final String id) { if (id.matches(ID)) post(() -> Apps.video(getContext(), id)); }
    }

    static final String ID = "[A-Za-z0-9_-]{11}";

    WebResourceResponse local(Uri u) {
        String path = u.getPath();
        try {
            if (path == null || path.equals("/")) return ok("text/html", read(getContext().getAssets().open("index.html")));
            if (path.equals("/settings.json")) return ok("application/json", read(getContext().getAssets().open("settings.json")));
            if (path.equals("/live.json")) return ok("application/json", live());
            if (path.equals("/find.json")) return ok("application/json", find(u.getQueryParameter("q")));
            if (path.equals("/img")) return ok("image/jpeg", image(u.getQueryParameter("u")));
        } catch (IOException | RuntimeException e) { /* not there */ }
        return new WebResourceResponse("text/plain", "utf-8", 404, "Not found", Collections.emptyMap(), new ByteArrayInputStream(new byte[0]));
    }

    WebResourceResponse ok(String type, byte[] b) {
        return new WebResourceResponse(type, "utf-8", 200, "OK", Collections.singletonMap("Cache-Control", "no-store"), new ByteArrayInputStream(b));
    }

    static byte[] get(String url) throws IOException {
        HttpURLConnection h = (HttpURLConnection) new URL(url).openConnection();
        h.setConnectTimeout(6000);
        h.setReadTimeout(8000);
        h.setRequestProperty("User-Agent", "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/138.0 Safari/537.36");
        h.setRequestProperty("Accept-Language", "en");
        try {
            if (h.getResponseCode() != 200) throw new IOException("status " + h.getResponseCode());
            return read(h.getInputStream());
        } finally { h.disconnect(); }
    }

    // Today's live video from each mosque's official channel.
    byte[] live() {
        StringBuilder o = new StringBuilder("{");
        for (String[] c : new String[][] {{"makkah", "UCos52azQNBgW63_9uDJoPDA"}, {"madinah", "UCROKYPep-UuODNwyipe6JMw"}}) {
            try {
                String t = new String(get("https://www.youtube.com/channel/" + c[1] + "/live"), StandardCharsets.UTF_8);
                Matcher m = Pattern.compile("rel=\"canonical\" href=\"https://www\\.youtube\\.com/watch\\?v=(" + ID + ")\"").matcher(t);
                if (m.find()) o.append(o.length() > 1 ? "," : "").append("\"" + c[0] + "\":\"" + m.group(1) + "\"");
            } catch (IOException e) { /* off the air, or no internet */ }
        }
        return o.append("}").toString().getBytes(StandardCharsets.UTF_8);
    }

    // The first few YouTube results: number and title.
    byte[] find(String q) throws IOException {
        String t = new String(get("https://www.youtube.com/results?search_query=" + Uri.encode(q)), StandardCharsets.UTF_8);
        Matcher m = Pattern.compile("\"videoRenderer\":\\{\"videoId\":\"(" + ID + ")\"").matcher(t);
        Pattern title = Pattern.compile("\"title\":\\{\"runs\":\\[\\{\"text\":(\"(?:[^\"\\\\]|\\\\.)*\")");
        StringBuilder o = new StringBuilder("[");
        for (int n = 0; n < 8 && m.find(); n++) {
            Matcher w = title.matcher(t).region(m.end(), Math.min(t.length(), m.end() + 6000));
            if (w.find()) o.append(o.length() > 1 ? "," : "").append("{\"id\":\"" + m.group(1) + "\",\"title\":" + w.group(1) + "}");
        }
        return o.append("]").toString().getBytes(StandardCharsets.UTF_8);
    }

    // Show artwork can be 4K, too big for this TV: made smaller first.
    byte[] image(String url) throws IOException {
        if (url == null || !url.startsWith("https://static.tvmaze.com/")) throw new IOException("not allowed");
        byte[] b = get(url);
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(b, 0, b.length, o);
        o.inJustDecodeBounds = false;
        o.inSampleSize = 1;
        while (o.outWidth / o.inSampleSize > 1920) o.inSampleSize *= 2;
        Bitmap p = BitmapFactory.decodeByteArray(b, 0, b.length, o);
        if (p == null) throw new IOException("not a picture");
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        p.compress(Bitmap.CompressFormat.JPEG, 86, out);
        p.recycle();
        return out.toByteArray();
    }

    static byte[] read(InputStream i) throws IOException {
        try (InputStream in = i) {
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            byte[] b = new byte[16384];
            for (int n; (n = in.read(b)) > 0; ) o.write(b, 0, n);
            return o.toByteArray();
        }
    }

    void js(String code) { web.evaluateJavascript(code, null); }

    void shown(boolean home) {
        resting = false;
        web.onResume();
        web.requestFocus();
        if (ready) js("window.tvShown&&tvShown(" + home + ")");
    }

    // Another app is in front: stop the radio and rest.
    void hidden() {
        if (ready) js("window.tvHidden&&tvHidden()");
        resting = true;
        web.postDelayed(() -> { if (resting) web.onPause(); }, 700); // after it has drawn Home again, ready for next time
    }

    void destroy() { removeAllViews(); web.destroy(); }

    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        int k = e.getKeyCode();
        boolean down = e.getAction() == KeyEvent.ACTION_DOWN, first = down && e.getRepeatCount() == 0;
        if (down && (k == KeyEvent.KEYCODE_VOLUME_UP || k == KeyEvent.KEYCODE_VOLUME_DOWN || k == KeyEvent.KEYCODE_VOLUME_MUTE))
            postDelayed(() -> { if (HomeService.running != null) HomeService.running.volume(null); }, 30); // sooner than Android's own notice
        if (k == KeyEvent.KEYCODE_BACK) { if (first) js("window.tvBack&&tvBack()"); return true; }
        if (k == KeyEvent.KEYCODE_DPAD_CENTER || k == KeyEvent.KEYCODE_ENTER) { if (first) js("window.tvSelect&&tvSelect()"); return true; }
        if (k == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) { if (first) js("pp()"); return true; }
        return super.dispatchKeyEvent(e);
    }
}
