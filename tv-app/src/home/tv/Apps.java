package home.tv;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.widget.Toast;
import java.util.HashMap;
import java.util.Map;

// The only apps the page can open.
final class Apps {
    static final Map<String, String> PACKAGES = new HashMap<>();
    static {
        PACKAGES.put("YouTube", "com.amazon.firetv.youtube");
        PACKAGES.put("Netflix", "com.netflix.ninja");
        PACKAGES.put("Prime Video", "com.amazon.firebat");
        PACKAGES.put("Apple TV", "com.apple.atve.amazon.appletv");
        PACKAGES.put("AirPlay", "com.apple.airplay.amazon.airplay");
        PACKAGES.put("Internet", "com.amazon.cloud9");
        PACKAGES.put("Appstore", "com.amazon.venezia");
        PACKAGES.put("Hulu", "com.hulu.plus");
        PACKAGES.put("HBO Max", "com.hbo.hbonow");
        PACKAGES.put("Disney+", "com.disney.disneyplus");
        PACKAGES.put("Sling", "com.sling");
    }

    static void open(Context c, String name) {
        HomeService s = HomeService.running;
        if (name.equals("TV settings")) {
            HomeService.pause(true); // the TV's settings live inside Amazon's home screen
            start(c, new Intent("amazon.intent.action.MAINSETTINGS").addCategory("android.intent.category.MAINSETTINGS")
                    .setComponent(new ComponentName(HomeService.AMAZON_HOME, "com.amazon.tv.launcher.ui.MainSettingsActivity")));
            return;
        }
        String p = PACKAGES.get(name);
        if (p == null) return;
        PackageManager pm = c.getPackageManager();
        Intent i = pm.getLeanbackLaunchIntentForPackage(p);
        if (i == null) i = pm.getLaunchIntentForPackage(p);
        boolean store = p.equals(HomeService.APPSTORE);
        if (i == null) { // not installed: its page in the Appstore
            store = true;
            i = new Intent(Intent.ACTION_VIEW, Uri.parse("amzn://apps/android?p=" + p));
        }
        final Intent go = i;
        if (store) { HomeService.pause(false); start(c, go); }
        else if (s != null && s.justPressedHome()) s.launchThroughAmazon(name, () -> start(c, go), 0);
        else start(c, go);
    }

    static void video(Context c, String id) {
        start(c, new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/watch?v=" + id)).setPackage(PACKAGES.get("YouTube")));
    }

    static void start(Context c, Intent i) {
        try { c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); }
        catch (RuntimeException e) { Toast.makeText(c, "Couldn't open that", Toast.LENGTH_SHORT).show(); }
    }
}
