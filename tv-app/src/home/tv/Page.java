package home.tv;

import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.text.Html;
import android.util.JsonReader;
import android.util.JsonToken;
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
import java.io.InputStreamReader;
import java.util.Arrays;
import java.util.HashMap;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

// The home screen itself: index.html from inside the app, plus a few things a web page can't fetch by itself.
class Page extends FrameLayout {
    static final String HOST = "home.local", START = "https://" + HOST + "/";
    WebView web;
    boolean ready;
    volatile boolean resting; // another app is in front
    final Store store;
    volatile boolean alive; // the page's own code has started
    volatile int plate = -1; // where the app being opened grew from (see Leaving)

    Page(Context c) {
        super(c);
        store = new Store(c);
        Apps.refresh(c);
        setBackgroundColor(0xFF0C0F13);
        make();
    }

    void make() {
        ready = alive = false;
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
                String host = r.getUrl().getHost();
                if (HOST.equals(host)) return local(r.getUrl());
                // The fonts never change, so the page doesn't wait for the internet to start
                if ("fonts.googleapis.com".equals(host) || "fonts.gstatic.com".equals(host)) return font(r.getUrl().toString(), host.endsWith("gstatic.com"));
                return null;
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
        @JavascriptInterface public void alive() { alive = true; }
        @JavascriptInterface public boolean resting() { return resting; }
        @JavascriptInterface public String installed() { String s = Apps.known; return s != null ? s : Apps.installed(getContext()); }
        @JavascriptInterface public String inputs() { String s = Apps.ports; return s != null ? s : Apps.inputs(getContext()); }
        @JavascriptInterface public void find(final String name) { post(() -> Apps.find(getContext(), name)); }
        @JavascriptInterface public void plan(final String j) { post(() -> { if (HomeService.running != null && HomeService.running.reminders != null) HomeService.running.reminders.plan(j); }); }
        @JavascriptInterface public void shade(final String j) { post(() -> { if (HomeService.running != null && HomeService.running.shade != null) HomeService.running.shade.plan(j); }); }
        @JavascriptInterface public void follow(final String j) { post(() -> { if (HomeService.running != null && HomeService.running.reminders != null) HomeService.running.reminders.follow(j); }); }
        @JavascriptInterface public void notice(final String t, final String s) { post(() -> { if (HomeService.running != null) HomeService.running.note(t, s, 8000); }); }
        @JavascriptInterface public void plate(int place) { plate = place; }
        @JavascriptInterface public void bars(final boolean on, final int x, final int y, final boolean light) {
            post(() -> { if (HomeService.running != null) HomeService.running.bars(on, x, y, light); });
        }
        @JavascriptInterface public void tile(final boolean on, final int x, final int y) {
            post(() -> { if (HomeService.running != null) HomeService.running.tile(on, x, y); });
        }
        @JavascriptInterface public void open(final String name) { post(() -> Apps.open(getContext(), name)); }
        @JavascriptInterface public void about(final String p) { post(() -> Apps.about(getContext(), p)); }
        @JavascriptInterface public void awake(final boolean on) { post(() -> { if (HomeService.running != null) HomeService.running.awake(on); }); }
        @JavascriptInterface public boolean fire() { return Apps.fire(getContext()); }
        @JavascriptInterface public String update() { return Updates.json(getContext()); }
        @JavascriptInterface public void checkUpdate() { post(() -> { Updates.page = Page.this; Updates.check(getContext().getApplicationContext()); }); }
        @JavascriptInterface public void installUpdate() { post(() -> { Updates.page = Page.this; Updates.install(getContext().getApplicationContext()); }); }
        @JavascriptInterface public void video(final String id) { if (id.matches(ID)) post(() -> Apps.video(getContext(), id)); }
    }

    static final String ID = "[A-Za-z0-9_-]{11}";

    WebResourceResponse local(Uri u) {
        String path = u.getPath();
        try {
            if (path == null || path.equals("/")) return ok("text/html", read(getContext().getAssets().open("index.html")));
            if (path.equals("/settings.json")) return ok("application/json", read(getContext().getAssets().open("settings.json")));
            if (path.equals("/live.json")) return later("application/json", Store.LISTS, "live", 10 * Store.MINUTE, 0, this::live);
            if (path.equals("/find.json")) {
                String q = u.getQueryParameter("q");
                boolean trailer = q != null && q.endsWith(" official trailer"); // highlights are new every match, trailers stay
                return later("application/json", Store.LISTS, "find " + q, trailer ? 72 * Store.HOUR : 20 * Store.MINUTE, 0, () -> find(q));
            }
            if (path.equals("/img")) {
                String from = u.getQueryParameter("u"), w = u.getQueryParameter("w");
                return later("image/jpeg", Store.PICTURES, "img " + w + " " + from, Store.FOREVER, 0, () -> image(from, w));
            }
            if (path.equals("/theaters.json")) return later("application/json", Store.LISTS, "theaters", 3 * Store.HOUR, 72 * Store.HOUR, this::theaters);
            if (path.equals("/film.json")) {
                String page = u.getQueryParameter("u");
                return later("application/json", Store.LISTS, "film " + page, 20 * Store.HOUR, 96 * Store.HOUR, () -> film(page));
            }
            if (path.equals("/onnow.json")) return later("application/json", Store.LISTS, "onnow", 10 * Store.MINUTE, 2 * Store.HOUR, this::onNow);
            if (path.equals("/icon")) {
                String p = u.getQueryParameter("p");
                return later("image/png", Store.PICTURES, "icon " + p + " " + Apps.updated(getContext(), p), Store.FOREVER, 0, () -> icon(p));
            }
        } catch (IOException | RuntimeException e) { /* not there */ }
        return new WebResourceResponse("text/plain", "utf-8", 404, "Not found", Collections.emptyMap(), new ByteArrayInputStream(new byte[0]));
    }

    WebResourceResponse ok(String type, byte[] b) {
        return new WebResourceResponse(type, "utf-8", 200, "OK", Collections.singletonMap("Cache-Control", "no-store"), new ByteArrayInputStream(b));
    }

    WebResourceResponse later(String type, ExecutorService line, String key, long fresh, long stale, Callable<byte[]> make) {
        String keep = type.startsWith("image/") ? "max-age=604800" : "no-store";
        return new WebResourceResponse(type, "utf-8", 200, "OK", Collections.singletonMap("Cache-Control", keep), new Store.Later(line, () -> store.keep(key, fresh, stale, make)));
    }

    WebResourceResponse font(String url, boolean file) {
        Map<String, String> h = new HashMap<>();
        h.put("Access-Control-Allow-Origin", "*");
        h.put("Cache-Control", "max-age=31536000");
        return new WebResourceResponse(file ? "font/woff2" : "text/css", file ? null : "utf-8", 200, "OK", h,
                new Store.Later(Store.PICTURES, () -> store.keep("font " + url, file ? Store.FOREVER : 720 * Store.HOUR, Store.FOREVER, () -> get(url))));
    }

    static byte[] get(String url) throws IOException {
        HttpURLConnection h = (HttpURLConnection) new URL(url).openConnection();
        h.setConnectTimeout(6000);
        h.setReadTimeout(8000);
        h.setRequestProperty("User-Agent", "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/138.0 Safari/537.36");
        h.setRequestProperty("Accept-Language", "en");
        if (h.getResponseCode() != 200) { h.disconnect(); throw new IOException("status " + h.getResponseCode()); }
        try (InputStream i = h.getInputStream()) { return read(i); } // left open for the next one from the same place
    }

    // Today's live video from Makkah, on its official channel.
    byte[] live() {
        StringBuilder o = new StringBuilder("{");
        for (String[] c : new String[][] {{"makkah", "UCos52azQNBgW63_9uDJoPDA"}}) {
            try {
                String t = new String(get("https://www.youtube.com/channel/" + c[1] + "/live"), StandardCharsets.UTF_8);
                Matcher m = Pattern.compile("rel=\"canonical\" href=\"https://www\\.youtube\\.com/watch\\?v=(" + ID + ")\"").matcher(t);
                if (m.find()) o.append(o.length() > 1 ? "," : "").append("\"" + c[0] + "\":\"" + m.group(1) + "\"");
            } catch (IOException e) { /* off the air, or no internet */ }
        }
        return o.append("}").toString().getBytes(StandardCharsets.UTF_8);
    }

    // The first YouTube results: number, title, who posted it (name, channel number, and whether YouTube ticked it), length and age.
    static final String WORDS = "(\"(?:[^\"\\\\]|\\\\.)*\")";
    static final String[][] ABOUT = {{"title", "\"title\":\\{\"runs\":\\[\\{\"text\":" + WORDS}, {"by", "\"ownerText\":\\{\"runs\":\\[\\{\"text\":" + WORDS},
            {"ch", "\"ownerText\":\\{.{0,900}?\"browseId\":(\"UC[\\w-]{22}\")"}, {"len", "\"lengthText\":\\{.{0,200}?\"simpleText\":(\"[\\d:]+\")"}, {"ago", "\"publishedTimeText\":\\{\"simpleText\":" + WORDS}};

    byte[] find(String q) throws IOException {
        String t = new String(get("https://www.youtube.com/results?search_query=" + Uri.encode(q)), StandardCharsets.UTF_8);
        Matcher m = Pattern.compile("\"videoRenderer\":\\{\"videoId\":\"(" + ID + ")\"").matcher(t);
        StringBuilder o = new StringBuilder("[");
        boolean more = m.find();
        for (int n = 0; n < 20 && more; n++) {
            String id = m.group(1);
            int from = m.end();
            more = m.find();
            String one = t.substring(from, Math.min(more ? m.start() : t.length(), from + 20000));
            StringBuilder v = new StringBuilder("{\"id\":\"" + id + "\"");
            for (String[] a : ABOUT) { String s = first(one, a[1]); if (s != null) v.append(",\"" + a[0] + "\":" + s); else if (a[0].equals("title")) v.setLength(0); if (v.length() == 0) break; }
            if (v.length() == 0) continue;
            if (one.contains("BADGE_STYLE_TYPE_VERIFIED")) v.append(",\"ok\":1");
            o.append(o.length() > 1 ? "," : "").append(v).append("}");
        }
        return o.append("]").toString().getBytes(StandardCharsets.UTF_8);
    }

    static final String TOMATOES = "https://www.rottentomatoes.com/";

    // Movies in theaters and coming soon, most popular first: title, opening day, poster, and the movie's page.
    byte[] theaters() throws IOException {
        JSONArray o = new JSONArray();
        Set<String> seen = new HashSet<>();
        for (String list : new String[] {"movies_in_theaters", "movies_coming_soon"}) {
            String t;
            try { t = new String(get(TOMATOES + "browse/" + list + "/sort:popular"), StandardCharsets.UTF_8); } catch (IOException e) { continue; }
            Map<String, Integer> made = new HashMap<>();
            for (Matcher y = Pattern.compile("\"name\":\"([^\"]+)\"[^{}]*?\"dateCreated\":\"?(\\d{4})").matcher(t); y.find(); ) made.put(plain(y.group(1)), Integer.parseInt(y.group(2)));
            String[] parts = t.split("data-qa=\"discovery-media-list-item\"");
            for (int i = 1; i < parts.length; i++) {
                String name = plain(first(parts[i], "alt=\"([^\"]+)\"")), page = first(parts[i], "href=\"/m/([\\w-]+)\""), small = plain(first(parts[i], "src=\"(https://resizing\\.flixster\\.com/[^\"]+)\""));
                Matcher d = Pattern.compile("Open(?:ed|s) ([A-Z][a-z]{2}) (\\d\\d), (\\d{4})").matcher(parts[i]);
                if (name == null || page == null || small == null || !d.find() || !seen.add(name)) continue;
                int year = Integer.parseInt(d.group(3)), month = MONTHS.indexOf(d.group(1)) / 3 + 1;
                Integer first = made.get(name);
                if (first != null && first < year - 1) continue; // an old movie back in theaters
                try {
                    o.put(new JSONObject().put("n", o.length()).put("t", name).put("u", page).put("d", String.format(Locale.US, "%d-%02d-%s", year, month, d.group(2)))
                            .put("c", score(parts[i], "criticsScore")).put("a", score(parts[i], "audienceScore")).put("im", small).put("big", small.substring(small.lastIndexOf("/v2/") + 4)));
                } catch (JSONException e) { /* skip it */ }
            }
        }
        if (o.length() == 0) throw new IOException("no movies");
        return o.toString().getBytes(StandardCharsets.UTF_8);
    }

    static String score(String t, String which) { String s = first(t, "slot=\"" + which + "\"[^>]*>\\s*(\\d+)%"); return s == null ? "" : s; }

    // What Pluto TV's free sports, movie and news channels are showing right now. The list is large, so it's read piece by piece.
    byte[] onNow() throws IOException {
        String now = Instant.now().truncatedTo(ChronoUnit.MINUTES).toString();
        HttpURLConnection h = (HttpURLConnection) new URL("https://api.pluto.tv/v2/channels?start=" + now + "&stop=" + now).openConnection();
        h.setConnectTimeout(6000);
        h.setReadTimeout(12000);
        JSONArray out = new JSONArray();
        long at = System.currentTimeMillis();
        try (JsonReader r = new JsonReader(new InputStreamReader(h.getInputStream(), StandardCharsets.UTF_8))) {
            r.beginArray();
            while (r.hasNext()) {
                String id = "", name = "", kind = "", art = "", logo = "";
                JSONObject on = null;
                r.beginObject();
                while (r.hasNext()) switch (r.nextName()) {
                    case "_id": id = text(r); break;
                    case "name": name = text(r); break;
                    case "category": kind = text(r); break;
                    case "featuredImage": art = path(r); break;
                    case "colorLogoPNG": logo = path(r); break;
                    case "timelines": on = showing(r, at); break;
                    default: r.skipValue();
                }
                r.endObject();
                String k = kind.equals("Sports") ? "s" : kind.equals("Movies") ? "m" : kind.startsWith("News") ? "n" : null;
                if (k == null || on == null) continue;
                String im = on.optString("im").isEmpty() ? art : on.optString("im");
                out.put(on.put("i", id).put("c", name).put("k", k).put("lg", logo).put("im", im.replace("h=900", "h=270").replace("w=1600", "w=480")));
            }
        } catch (JSONException e) { throw new IOException(e); } finally { h.disconnect(); }
        return out.toString().getBytes(StandardCharsets.UTF_8);
    }

    static JSONObject showing(JsonReader r, long at) throws IOException, JSONException {
        if (r.peek() != JsonToken.BEGIN_ARRAY) { r.skipValue(); return null; }
        JSONObject found = null;
        r.beginArray();
        while (r.hasNext()) {
            String title = "", im = "";
            long a = 0, z = 0;
            r.beginObject();
            while (r.hasNext()) switch (r.nextName()) {
                case "title": title = text(r); break;
                case "start": a = Instant.parse(text(r)).toEpochMilli(); break;
                case "stop": z = Instant.parse(text(r)).toEpochMilli(); break;
                case "episode": im = inside(r, "series", "featuredImage"); break;
                default: r.skipValue();
            }
            r.endObject();
            if (a <= at && at < z && found == null) found = new JSONObject().put("t", title).put("a", a).put("z", z).put("im", im);
        }
        r.endArray();
        return found;
    }

    static String text(JsonReader r) throws IOException {
        if (r.peek() == JsonToken.STRING || r.peek() == JsonToken.NUMBER) return r.nextString();
        r.skipValue();
        return "";
    }

    static String path(JsonReader r) throws IOException { return inside(r, "path"); }

    // The text at the end of a chain of names, such as series, featuredImage, path.
    static String inside(JsonReader r, String... names) throws IOException {
        if (names.length == 0) return r.peek() == JsonToken.BEGIN_OBJECT ? path(r) : text(r);
        if (r.peek() != JsonToken.BEGIN_OBJECT) { r.skipValue(); return ""; }
        String found = "";
        r.beginObject();
        while (r.hasNext()) {
            if (r.nextName().equals(names[0])) found = inside(r, Arrays.copyOfRange(names, 1, names.length));
            else r.skipValue();
        }
        r.endObject();
        return found;
    }

    // One movie: its wide photo, story, cast, length, and when and where it can be streamed.
    byte[] film(String page) throws IOException {
        if (page == null || !page.matches("[\\w-]+")) throw new IOException("not allowed");
        String t = new String(get(TOMATOES + "m/" + page), StandardCharsets.UTF_8), w = plain(first(t, "<rt-img\\s+slot=\"iconic\"[^>]*src=\"([^\"]+)\"")), g = first(t, "\"genre\":\\[([^\\]]*)\\]");
        if (w != null) { w = w.substring(w.lastIndexOf(',') + 1); int v = w.lastIndexOf("/v2/"); if (v >= 0) w = w.substring(v + 4); }
        try { return new JSONObject().put("w", w == null ? "" : w).put("g", new JSONArray("[" + (g == null ? "" : g) + "]"))
                    .put("st", streaming(t)).put("min", or(first(t, "Runtime[\\s\\S]{0,300}?(\\d+h(?: \\d+m)?|\\d+m)"))).put("syn", or(plain(first(t, "data-qa=\"synopsis-value\"[^>]*>([^<]+)"))))
                    .put("cast", all(t, "data-qa=\"person-name\"[^>]*>\\s*([^<]+?)\\s*<", 4)).put("on", all(t, "slot=\"license\">([^<]*)", 3)).toString().getBytes(StandardCharsets.UTF_8); }
        catch (JSONException e) { throw new IOException(e); }
    }

    static String or(String s) { return s == null ? "" : s; }

    static final String MONTHS = "JanFebMarAprMayJunJulAugSepOctNovDec";

    static String streaming(String t) {
        Matcher m = Pattern.compile("Release Date \\(Streaming\\)[\\s\\S]{0,400}?([A-Z][a-z]{2}) (\\d+), (\\d{4})").matcher(t);
        return m.find() ? String.format(Locale.US, "%s-%02d-%02d", m.group(3), MONTHS.indexOf(m.group(1)) / 3 + 1, Integer.parseInt(m.group(2))) : "";
    }

    static JSONArray all(String t, String pattern, int most) {
        Set<String> l = new LinkedHashSet<>(), not = new HashSet<>(Arrays.asList("", "In Theaters", "Stream"));
        for (Matcher m = Pattern.compile(pattern).matcher(t); l.size() < most && m.find(); ) { String s = plain(m.group(1)); if (!not.contains(s)) l.add(s); }
        return new JSONArray(l);
    }

    static String first(String t, String pattern) { Matcher m = Pattern.compile(pattern).matcher(t); return m.find() ? m.group(1) : null; }

    static String plain(String t) { return t == null ? null : Html.fromHtml(t, Html.FROM_HTML_MODE_LEGACY).toString().trim(); }

    // The picture of an app this page has no logo for.
    byte[] icon(String p) throws IOException {
        PackageManager pm = getContext().getPackageManager();
        if (p == null || !Apps.canOpen(pm, p)) throw new IOException("not allowed");
        try {
            Drawable d = pm.getApplicationBanner(p);
            boolean wide = d != null;
            if (d == null) d = pm.getApplicationIcon(p);
            Bitmap b = Bitmap.createBitmap(wide ? 320 : 180, 180, Bitmap.Config.ARGB_8888);
            d.setBounds(0, 0, b.getWidth(), b.getHeight());
            d.draw(new Canvas(b));
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            b.compress(Bitmap.CompressFormat.PNG, 100, out);
            return out.toByteArray();
        } catch (PackageManager.NameNotFoundException e) { throw new IOException(e); }
    }

    // Artwork can be 4K, too big for this TV: made smaller first.
    byte[] image(String url, String width) throws IOException {
        if (url == null || !url.startsWith("https://static.tvmaze.com/") && !url.startsWith("https://resizing.flixster.com/") && !url.startsWith("https://statcdn.fandango.com/")) throw new IOException("not allowed");
        int most = width != null && width.matches("\\d{2,4}") ? Integer.parseInt(width) * 2 : 1920;
        byte[] b = get(url);
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(b, 0, b.length, o);
        o.inJustDecodeBounds = false;
        o.inSampleSize = 1;
        while (o.outWidth / (o.inSampleSize * 2) >= most) o.inSampleSize *= 2;
        Bitmap p = BitmapFactory.decodeByteArray(b, 0, b.length, o);
        if (p == null) throw new IOException("not a picture");
        if (p.getWidth() > most) {
            Bitmap small = Bitmap.createScaledBitmap(p, most, Math.round(p.getHeight() * (float) most / p.getWidth()), true);
            p.recycle();
            p = small;
        }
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
        Apps.refresh(getContext());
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

    void destroy() {
        if (Updates.page == this) Updates.page = null;
        removeAllViews();
        web.destroy();
    }

    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        int k = e.getKeyCode();
        boolean down = e.getAction() == KeyEvent.ACTION_DOWN, first = down && e.getRepeatCount() == 0;
        if (down && (k == KeyEvent.KEYCODE_VOLUME_UP || k == KeyEvent.KEYCODE_VOLUME_DOWN || k == KeyEvent.KEYCODE_VOLUME_MUTE))
            postDelayed(() -> { if (HomeService.running != null) HomeService.running.volume(null); }, 30); // sooner than Android's own notice
        if (k == KeyEvent.KEYCODE_BACK) { if (first) js("window.tvBack&&tvBack()"); return true; }
        if (k == KeyEvent.KEYCODE_DPAD_CENTER || k == KeyEvent.KEYCODE_ENTER) { if (first) js("window.tvSelect&&tvSelect(1)"); else if (down && e.isLongPress()) js("window.tvHold&&tvHold()"); else if (e.getAction() == KeyEvent.ACTION_UP) js("window.tvUp&&tvUp()"); return true; }
        if (k == KeyEvent.KEYCODE_MENU) { if (first) js("window.tvMenu&&tvMenu()"); return true; }
        if (k == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) { if (first) js("pp()"); return true; }
        return super.dispatchKeyEvent(e);
    }
}
