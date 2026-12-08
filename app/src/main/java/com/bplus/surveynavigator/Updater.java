// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import androidx.core.content.FileProvider;
import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;

/** In-app update from GitHub releases, filtered by UpdateRules. One download at a time. */
public final class Updater {
    public static final String REPO = "Bplus-Software/Bplus-Advanced-Survey";
    private static volatile boolean busy = false;

    public interface Callback { void done(boolean ok, String message, UpdateRules.Offer offer); }

    private static byte[] get(String url, int max) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(15000); c.setReadTimeout(30000);
        c.setRequestProperty("User-Agent", "BplusAdvancedSurvey/" + BuildConfig.VERSION_NAME);
        c.setRequestProperty("Accept", "application/vnd.github+json");
        c.setInstanceFollowRedirects(true);
        int code = c.getResponseCode();
        if (code != 200) throw new IOException("HTTP " + code);
        try (InputStream in = c.getInputStream(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] b = new byte[16384]; int k, total = 0;
            while ((k = in.read(b)) > 0) { total += k; if (total > max) throw new IOException("too large"); out.write(b, 0, k); }
            return out.toByteArray();
        }
    }

    public static void check(Activity a, Callback cb) {
        new Thread(() -> {
            try {
                String json;
                try { json = new String(get("https://api.github.com/repos/" + REPO + "/releases?per_page=20", 4_000_000), "UTF-8"); }
                catch (IOException apiErr) {   // API refused (403 rate limit on shared mobile IPs, 429): fall back to the public releases feed
                    json = fromAtom(new String(get("https://github.com/" + REPO + "/releases.atom", 2_000_000), "UTF-8"));
                }
                UpdateRules.Offer o = UpdateRules.pick(json, BuildConfig.VERSION_NAME);
                a.runOnUiThread(() -> cb.done(true, o == null ? "latest" : "available", o));
            } catch (Exception e) {
                a.runOnUiThread(() -> cb.done(false, reason(e), null));
            }
        }).start();
    }

    /** Builds the same JSON shape UpdateRules.pick reads from the public releases.atom feed (no API quota). */
    static String fromAtom(String atom) throws IOException {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("/releases/tag/([^\"'<>\\s]+)").matcher(atom);
        java.util.LinkedHashSet<String> tags = new java.util.LinkedHashSet<>();
        while (m.find() && tags.size() < 20) tags.add(java.net.URLDecoder.decode(m.group(1), "UTF-8"));
        try {
            org.json.JSONArray arr = new org.json.JSONArray();
            for (String tag : tags) {
                String ver = UpdateRules.strip(tag);
                String base = "https://github.com/" + REPO + "/releases/download/" + tag + "/";
                org.json.JSONArray assets = new org.json.JSONArray()
                    .put(new org.json.JSONObject().put("name", UpdateRules.APK_PREFIX + ver + ".apk").put("browser_download_url", base + UpdateRules.APK_PREFIX + ver + ".apk"))
                    .put(new org.json.JSONObject().put("name", "SHA256SUMS-" + ver + ".txt").put("browser_download_url", base + "SHA256SUMS-" + ver + ".txt"));
                arr.put(new org.json.JSONObject().put("tag_name", tag).put("draft", false).put("body", "").put("assets", assets));
            }
            return arr.toString();
        } catch (org.json.JSONException e) { throw new IOException("feed"); }
    }

    private static String reason(Exception e) {
        String m = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
        if (e instanceof java.net.UnknownHostException || e instanceof java.net.SocketTimeoutException || e instanceof java.net.ConnectException) return "Network problem";
        return m;
    }

    public static boolean busy() { return busy; }

    /** Progress states: "downloading" with a percent, then "verifying". */
    public interface Progress { void on(String state, int pct); }

    public static void download(Activity a, UpdateRules.Offer o, Callback cb) { download(a, o, null, cb); }

    public static void download(Activity a, UpdateRules.Offer o, Progress pr, Callback cb) {
        if (busy) { cb.done(false, "busy", null); return; }
        busy = true;
        new Thread(() -> {
            File dir = new File(a.getCacheDir(), "updates");
            try {
                if (dir.isDirectory()) for (File f : dir.listFiles()) f.delete();
                dir.mkdirs();
                String name = UpdateRules.APK_PREFIX + o.version + ".apk";
                String sums = new String(get(o.sumsUrl, 100_000), "UTF-8");
                String want = UpdateRules.hashFor(sums, name);
                if (want == null) throw new IOException("checksum list has no entry for " + name);
                File apk = new File(dir, name), part = new File(dir, name + ".part");
                HttpURLConnection c = (HttpURLConnection) new URL(o.apkUrl).openConnection();
                c.setConnectTimeout(15000); c.setReadTimeout(60000);
                c.setRequestProperty("User-Agent", "BplusAdvancedSurvey/" + BuildConfig.VERSION_NAME);
                int code = c.getResponseCode();
                if (code != 200) throw new IOException("HTTP " + code);
                MessageDigest md = MessageDigest.getInstance("SHA-256");
                final long total = c.getContentLength(); final Progress pr2 = pr;
                try (InputStream in = c.getInputStream(); FileOutputStream out = new FileOutputStream(part)) {
                    byte[] b = new byte[32768]; int k; long got = 0; int lastPct = -1;
                    while ((k = in.read(b)) > 0) {
                        md.update(b, 0, k); out.write(b, 0, k); got += k;
                        if (pr2 != null && total > 0) { final int p = (int) (got * 100 / total); if (p != lastPct) { lastPct = p; a.runOnUiThread(() -> pr2.on("downloading", p)); } }
                    }
                }
                if (pr2 != null) a.runOnUiThread(() -> pr2.on("verifying", 100));
                StringBuilder hex = new StringBuilder();
                for (byte x : md.digest()) hex.append(String.format("%02x", x));
                if (!hex.toString().equals(want)) { part.delete(); throw new IOException("checksum mismatch"); }
                if (!part.renameTo(apk)) throw new IOException("could not save the file");
                a.runOnUiThread(() -> { busy = false; install(a, apk); cb.done(true, "downloaded", o); });
            } catch (Exception e) {
                a.runOnUiThread(() -> { busy = false; cb.done(false, reason(e), null); });
            }
        }).start();
    }

    /** Returns false (and opens the settings switch) when installs from this app are not allowed yet. */
    public static boolean canInstall(Activity a) {
        if (Build.VERSION.SDK_INT >= 26 && !a.getPackageManager().canRequestPackageInstalls()) {
            Intent i = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + a.getPackageName()));
            a.startActivity(i);
            return false;
        }
        return true;
    }

    private static void install(Activity a, File apk) {
        Uri u = FileProvider.getUriForFile(a, a.getPackageName() + ".fileprovider", apk);
        Intent i = new Intent(Intent.ACTION_VIEW).setDataAndType(u, "application/vnd.android.package-archive");
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
        a.startActivity(i);
    }
}
