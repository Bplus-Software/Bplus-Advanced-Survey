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
    private static final java.util.concurrent.atomic.AtomicBoolean busy = new java.util.concurrent.atomic.AtomicBoolean();
    private static final long MAX_APK_BYTES = 128L * 1024 * 1024;

    public interface Callback { void done(boolean ok, String message, UpdateRules.Offer offer); }

    private static byte[] get(String url, int max) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(15000); c.setReadTimeout(30000);
        c.setRequestProperty("User-Agent", "BplusAdvancedSurvey/" + BuildConfig.VERSION_NAME);
        c.setRequestProperty("Accept", "application/vnd.github+json");
        c.setInstanceFollowRedirects(true);
        try {
            int code = c.getResponseCode();
            if (code != 200) throw new IOException("HTTP " + code);
            try (InputStream in = c.getInputStream(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                byte[] b = new byte[16384]; int k, total = 0;
                while ((k = in.read(b)) > 0) { total += k; if (total > max) throw new IOException("too large"); out.write(b, 0, k); }
                return out.toByteArray();
            }
        } finally { c.disconnect(); }
    }

    public static void check(Activity a,boolean includeTests,Callback cb) {
        new Thread(() -> {
            try {
                String json;
                boolean atom=false;
                try { json = new String(get("https://api.github.com/repos/" + REPO + "/releases?per_page=20", 4_000_000), "UTF-8"); }
                catch (IOException apiErr) {   // API refused (403 rate limit on shared mobile IPs, 429): fall back to the public releases feed
                    atom=true;
                    json = fromAtom(new String(get("https://github.com/" + REPO + "/releases.atom", 2_000_000), "UTF-8"));
                }
                UpdateRules.Offer offer=UpdateRules.pick(json,BuildConfig.VERSION_NAME,includeTests);
                if(atom&&offer!=null&&offer.test){
                    // Atom is a tag list, not an asset manifest. Do not offer an inferred test APK
                    // unless the corresponding checksum entry and an APK endpoint both exist.
                    try{
                        String sums=new String(get(offer.sumsUrl,100_000),java.nio.charset.StandardCharsets.UTF_8);
                        if(UpdateRules.hashFor(sums,UpdateRules.apkName(offer.version,true))==null||!assetExists(offer.apkUrl))
                            offer=UpdateRules.pick(json,BuildConfig.VERSION_NAME);
                    }catch(IOException e){offer=UpdateRules.pick(json,BuildConfig.VERSION_NAME);}
                }
                final UpdateRules.Offer o=offer;
                a.runOnUiThread(() -> cb.done(true, o == null ? "latest" : "available", o));
            } catch (Exception e) {
                a.runOnUiThread(() -> cb.done(false, reason(e), null));
            }
        }).start();
    }

    private static boolean assetExists(String url)throws IOException{
        HttpURLConnection c=(HttpURLConnection)new URL(url).openConnection();
        try{c.setRequestMethod("HEAD");c.setConnectTimeout(10000);c.setReadTimeout(10000);c.setInstanceFollowRedirects(true);
            return c.getResponseCode()==200&&c.getContentLengthLong()<=MAX_APK_BYTES;
        }finally{c.disconnect();}
    }

    /** Builds the same JSON shape UpdateRules.pick reads from the public releases.atom feed (no API quota). */
    static String fromAtom(String atom) throws IOException {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("/releases/tag/([^\"'<>\\s]+)").matcher(atom);
        java.util.LinkedHashSet<String> tags = new java.util.LinkedHashSet<>();
        while (m.find() && tags.size() < 20) tags.add(java.net.URLDecoder.decode(m.group(1), "UTF-8"));
        try {
            org.json.JSONArray arr = new org.json.JSONArray();
            for (String tag : tags) {
                boolean test=UpdateRules.testTag(tag);
                if(!test&&!UpdateRules.plainTag(tag))continue;
                String ver=UpdateRules.versionOf(tag);
                String base = "https://github.com/" + REPO + "/releases/download/" + tag + "/";
                String apk=UpdateRules.apkName(ver,test),sums=UpdateRules.sumsName(ver,test);
                org.json.JSONArray assets = new org.json.JSONArray()
                    .put(new org.json.JSONObject().put("name", apk).put("browser_download_url", base + apk))
                    .put(new org.json.JSONObject().put("name", sums).put("browser_download_url", base + sums));
                arr.put(new org.json.JSONObject().put("tag_name", tag).put("draft", false).put("prerelease",test).put("body", "").put("assets", assets));
            }
            return arr.toString();
        } catch (org.json.JSONException e) { throw new IOException("feed"); }
    }

    private static String reason(Exception e) {
        String m = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
        if (e instanceof java.net.UnknownHostException || e instanceof java.net.SocketTimeoutException || e instanceof java.net.ConnectException) return "Network problem";
        return m;
    }

    public static boolean busy() { return busy.get(); }

    /** Progress states: "downloading" with a percent, then "verifying". */
    public interface Progress { void on(String state, int pct); }

    public static void download(Activity a, UpdateRules.Offer o, Callback cb) { download(a, o, null, cb); }

    public static void download(Activity a, UpdateRules.Offer o, Progress pr, Callback cb) {
        if (!busy.compareAndSet(false, true)) { cb.done(false, "busy", null); return; }
        new Thread(() -> {
            File dir = new File(a.getCacheDir(), "updates");
            File part = null;
            HttpURLConnection c = null;
            try {
                if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("Could not open update cache");
                File[] cached = dir.listFiles();
                if (cached != null) for (File f : cached) {
                    long age = System.currentTimeMillis() - f.lastModified();
                    if ((f.getName().endsWith(".part")||f.getName().endsWith(".part.apk")) || (f.getName().endsWith(".apk") && age > 86_400_000L)) f.delete();
                }
                String name=UpdateRules.apkName(o.version,o.test);
                String sums = new String(get(o.sumsUrl, 100_000), "UTF-8");
                String want = UpdateRules.hashFor(sums, name);
                if (want == null) throw new IOException("checksum list has no entry for " + name);
                // A unique path prevents a later download from deleting the file Android is still installing.
                part = File.createTempFile("update-", ".part.apk", dir);
                File apk = new File(dir, part.getName().replace(".part.apk", ".apk"));
                c = (HttpURLConnection) new URL(o.apkUrl).openConnection();
                c.setConnectTimeout(15000); c.setReadTimeout(60000);
                c.setRequestProperty("User-Agent", "BplusAdvancedSurvey/" + BuildConfig.VERSION_NAME);
                int code = c.getResponseCode();
                if (code != 200) throw new IOException("HTTP " + code);
                MessageDigest md = MessageDigest.getInstance("SHA-256");
                final long total = c.getContentLength(); final Progress pr2 = pr;
                if (total > MAX_APK_BYTES) throw new IOException("Update is too large");
                try (InputStream in = c.getInputStream(); FileOutputStream out = new FileOutputStream(part)) {
                    byte[] b = new byte[32768]; int k; long got = 0; int lastPct = -1;
                    while ((k = in.read(b)) > 0) {
                        got += k;
                        if (got > MAX_APK_BYTES) throw new IOException("Update is too large");
                        md.update(b, 0, k); out.write(b, 0, k);
                        if (pr2 != null && total > 0) { final int p = (int) Math.min(100, got * 100 / total); if (p != lastPct) { lastPct = p; a.runOnUiThread(() -> pr2.on("downloading", p)); } }
                    }
                }
                if (pr2 != null) a.runOnUiThread(() -> pr2.on("verifying", 100));
                StringBuilder hex = new StringBuilder();
                for (byte x : md.digest()) hex.append(String.format("%02x", x));
                if (!hex.toString().equals(want)) { part.delete(); throw new IOException("checksum mismatch"); }
                verifyCandidate(a,part,o);
                if (!part.renameTo(apk)) throw new IOException("could not save the file");
                a.runOnUiThread(() -> finishDownload(a, () -> install(a, apk), o, cb));
            } catch (Exception e) {
                a.runOnUiThread(() -> { busy.set(false); cb.done(false, reason(e), null); });
            } finally {
                if (part != null) part.delete();
                if (c != null) c.disconnect();
            }
        }).start();
    }

    @SuppressWarnings("deprecation")
    private static void verifyCandidate(Activity a,File part,UpdateRules.Offer o)throws IOException{
        android.content.pm.PackageManager pm=a.getPackageManager();
        int flags=Build.VERSION.SDK_INT>=28?android.content.pm.PackageManager.GET_SIGNING_CERTIFICATES:android.content.pm.PackageManager.GET_SIGNATURES;
        android.content.pm.PackageInfo candidate=pm.getPackageArchiveInfo(part.getAbsolutePath(),flags), installed;
        try{installed=pm.getPackageInfo(a.getPackageName(),flags);}catch(android.content.pm.PackageManager.NameNotFoundException e){throw new IOException("installed package not found");}
        if(candidate==null||!a.getPackageName().equals(candidate.packageName)||!o.version.equals(candidate.versionName)
            ||(Build.VERSION.SDK_INT>=28?candidate.getLongVersionCode()<=installed.getLongVersionCode():candidate.versionCode<=installed.versionCode))
            throw new IOException("invalid update package or version");
        android.content.pm.Signature[] expected=Build.VERSION.SDK_INT>=28&&installed.signingInfo!=null?installed.signingInfo.getApkContentsSigners():installed.signatures;
        android.content.pm.Signature[] actual=Build.VERSION.SDK_INT>=28&&candidate.signingInfo!=null?candidate.signingInfo.getApkContentsSigners():candidate.signatures;
        if(expected==null||actual==null||expected.length==0||!new java.util.HashSet<>(java.util.Arrays.asList(expected)).equals(new java.util.HashSet<>(java.util.Arrays.asList(actual))))
            throw new IOException("update signing certificate mismatch");
    }

    static void finishDownload(Activity a, Runnable launch, UpdateRules.Offer offer, Callback cb) {
        String error = null;
        try {
            if (a.isFinishing() || a.isDestroyed()) error = "Open the app again to install the update";
            else launch.run();
        } catch (RuntimeException ex) { error = reason(ex); }
        finally { busy.set(false); }
        cb.done(error == null, error == null ? "downloaded" : error, error == null ? offer : null);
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
