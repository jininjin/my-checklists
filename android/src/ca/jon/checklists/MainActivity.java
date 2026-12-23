package ca.jon.checklists;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;
import android.view.ViewGroup;
import android.webkit.*;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import org.json.JSONObject;

/** Shows the bundled checklist page. The page itself talks to Firebase and keeps an offline copy. */
public class MainActivity extends Activity {
    private static final String HOST = "appassets.androidplatform.net", HOME = "https://" + HOST + "/index.html";
    private static final String UPDATES = "https://raw.githubusercontent.com/jininjin/my-checklists/main/www/";
    private Updater updater;
    private volatile File root;
    private volatile int shown;
    private volatile boolean pending, checking;
    private long lastCheck;
    private WebView web;
    private ValueCallback<Uri[]> picking;
    private String shared, go, saving;
    private boolean loaded;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        updater = new Updater(new File(getFilesDir(), "www"), UPDATES, new Updater.Bundled() {
            @Override public InputStream open(String name) throws java.io.IOException { return getAssets().open("www/" + name); }
        });
        web = new WebView(this);
        web.addJavascriptInterface(new Object() {
            @JavascriptInterface public void look(final String color, final boolean light) {
                runOnUiThread(new Runnable() { public void run() { bars(color, light); } });
            }
            @JavascriptInterface public void data(String json, boolean wait) { Reminders.data(getApplicationContext(), json, wait); }
            @JavascriptInterface public void auth(String json) { Reminders.auth(getApplicationContext(), json); }
            @JavascriptInterface public boolean canNotify() { return Reminders.allowed(MainActivity.this); }
            @JavascriptInterface public void askNotify() { runOnUiThread(new Runnable() { public void run() { askToNotify(); } }); }
            @JavascriptInterface public void save(final String name, final String text) {
                runOnUiThread(new Runnable() { public void run() {
                    saving = text;
                    try { startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/json").putExtra(Intent.EXTRA_TITLE, name), 2); }
                    catch (ActivityNotFoundException e) { saving = null; saved(false); }
                } });
            }
            @JavascriptInterface public void update() {
                new Thread(new Runnable() { public void run() {
                    String s, why = "";
                    try {
                        int r = updater.check(true);
                        s = r == Updater.NEEDS_INSTALL ? "install" : updater.currentVersion() > shown ? "ready" : "none";
                    } catch (Exception e) { s = "error"; why = String.valueOf(e.getMessage()); }
                    final String js = "window.updateResult&&updateResult(" + JSONObject.quote(s) + "," + JSONObject.quote(why) + ")";
                    runOnUiThread(new Runnable() { public void run() { web.evaluateJavascript(js, null); } });
                } }).start();
            }
        }, "Shell");
        web.setBackgroundColor(0xff111315);
        setContentView(web, new ViewGroup.LayoutParams(-1, -1));
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        web.setWebViewClient(new WebViewClient() {
            @Override public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
                return HOST.equals(r.getUrl().getHost()) ? asset(r.getUrl().getPath()) : null;
            }
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                if (HOST.equals(r.getUrl().getHost())) return false;
                outside(r.getUrl());
                return true;
            }
            @Override public void onPageFinished(WebView v, String url) { loaded = true; passShared();
                if (pending) web.evaluateJavascript("window.updateReady&&updateReady()", null);
                if (root != null) web.postDelayed(new Runnable() { public void run() {
                    web.evaluateJavascript("window.APP_OK===true", new ValueCallback<String>() {
                        @Override public void onReceiveValue(String ok) { if (!"true".equals(ok) && root != null) { updater.reject(); web.loadUrl(HOME); } }
                    });
                } }, 8000);
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams p) {
                if (picking != null) picking.onReceiveValue(null);
                picking = cb;
                Intent i = new Intent(Intent.ACTION_GET_CONTENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
                try { startActivityForResult(i, 1); } catch (ActivityNotFoundException e) { picking = null; return false; }
                return true;
            }
            // target=_blank links, such as Remind me
            @Override public boolean onCreateWindow(WebView v, boolean dialog, boolean gesture, android.os.Message msg) {
                if (!gesture) return false;
                final WebView t = new WebView(MainActivity.this);
                t.setWebViewClient(new WebViewClient() {
                    public boolean shouldOverrideUrlLoading(WebView w, WebResourceRequest r) { outside(r.getUrl()); t.post(new Runnable() { public void run() { t.destroy(); } }); return true; }
                });
                ((WebView.WebViewTransport) msg.obj).setWebView(t);
                msg.sendToTarget();
                return true;
            }
        });
        s.setSupportMultipleWindows(true);
        take(getIntent());
        web.loadUrl(HOME);
    }

    private void saved(boolean ok) { web.evaluateJavascript("window.saved&&saved(" + ok + ")", null); }
    /** Android asks once or twice; after a firm no, only its settings page can turn notifications back on. */
    private void askToNotify() {
        try {
            SharedPreferences b = Reminders.box(this);
            int n = b.getInt("asked", 0);
            b.edit().putInt("asked", n + 1).apply();
            if (android.os.Build.VERSION.SDK_INT >= 33 && n < 2) requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 3);
            else startActivity(new Intent("android.settings.APP_NOTIFICATION_SETTINGS").putExtra("android.provider.extra.APP_PACKAGE", getPackageName()));
        } catch (RuntimeException e) { android.util.Log.i("checklists", "notifications: " + e); }
    }
    private void bars(String color, boolean light) {
        if (Reminders.box(this).getBoolean("light", false) != light) { Reminders.box(this).edit().putBoolean("light", light).commit(); Reminders.run(getApplicationContext()); }
        try {
            int c = android.graphics.Color.parseColor(color);
            getWindow().setStatusBarColor(c); getWindow().setNavigationBarColor(c); web.setBackgroundColor(c);
            // 0x2000 and 0x10: dark icons on the light theme
            getWindow().getDecorView().setSystemUiVisibility(light ? 0x2000 | 0x10 : 0);
        } catch (RuntimeException ignored) { }
    }

    private void checkForUpdate() {
        long now = System.currentTimeMillis();
        if (checking || now - lastCheck < 15 * 60 * 1000) return;
        checking = true; lastCheck = now;
        new Thread(new Runnable() { public void run() {
            try {
                final int r = updater.check();
                if (r != Updater.NONE) runOnUiThread(new Runnable() { public void run() {
                    pending = r == Updater.READY;
                    web.evaluateJavascript(pending ? "window.updateReady&&updateReady()" : "window.needsInstall&&needsInstall()", null);
                } });
            } catch (Exception e) { android.util.Log.i("checklists", "update check: " + e); }
            checking = false;
        } }).start();
    }
    @Override protected void onResume() { super.onResume(); checkForUpdate(); }
    // Leaving the app is a good moment to switch to a downloaded update.
    @Override protected void onStop() {
        super.onStop();
        if (pending) web.evaluateJavascript("!!(window.canReload&&canReload())", new ValueCallback<String>() {
            @Override public void onReceiveValue(String ok) { if ("true".equals(ok) && pending) web.loadUrl(HOME); }
        });
    }

    private void outside(Uri u) {
        String k = u.getScheme();
        if (!"https".equals(k) && !"http".equals(k)) return;
        try { startActivity(new Intent(Intent.ACTION_VIEW, u)); } catch (ActivityNotFoundException ignored) { }
    }

    private WebResourceResponse asset(String path) {
        String type = path.endsWith(".html") ? "text/html" : path.endsWith(".js") ? "text/javascript" : path.endsWith(".json") ? "application/json" : "text/plain";
        Map<String, String> fresh = new HashMap<String, String>();
        fresh.put("Cache-Control", "no-store");
        try {
            String name = path.equals("/") ? "index.html" : path.substring(1);
            if (name.contains("..")) throw new java.io.IOException("path");
            // A page always runs with one complete set of files: switch only when it loads.
            if (name.equals("index.html")) { root = updater.current(); shown = updater.currentVersion(); pending = false; }
            File r = root, f = r == null ? null : new File(r, name);
            InputStream in = f != null && f.isFile() ? new FileInputStream(f) : getAssets().open("www/" + name);
            return new WebResourceResponse(type, "utf-8", 200, "OK", fresh, in);
        } catch (Exception e) {
            Map<String, String> none = new HashMap<String, String>();
            return new WebResourceResponse("text/plain", "utf-8", 404, "Not Found", none, new java.io.ByteArrayInputStream(new byte[0]));
        }
    }

    private void take(Intent i) {
        if (i == null) return;
        String g = i.getStringExtra("go");
        if (g != null) {
            go = g.equals("task") ? "window.openTask&&openTask(" + JSONObject.quote(String.valueOf(i.getStringExtra("l"))) + "," + JSONObject.quote(String.valueOf(i.getStringExtra("i"))) + ")" : g.equals("add") ? "window.openAdd&&openAdd()" : "window.openCalendar&&openCalendar()";
            i.removeExtra("go");
        }
        if (!Intent.ACTION_SEND.equals(i.getAction())) return;
        CharSequence t = i.getCharSequenceExtra(Intent.EXTRA_TEXT);
        if (t != null) shared = t.length() > 200000 ? t.subSequence(0, 200000).toString() : t.toString();
        i.setAction(Intent.ACTION_MAIN);
    }
    private void passShared() {
        if (loaded && go != null) { web.evaluateJavascript(go, null); go = null; }
        if (!loaded || shared == null) return;
        String js = "window.openShared&&openShared(" + JSONObject.quote(shared).replace("\u2028", "\\u2028").replace("\u2029", "\\u2029") + ")";
        shared = null;
        web.evaluateJavascript(js, null);
    }

    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); take(i); passShared(); }
    @Override protected void onActivityResult(int code, int result, Intent data) {
        if (code == 2) {
            String t = saving; saving = null; boolean ok = false;
            if (result != RESULT_OK || data == null || data.getData() == null || t == null) return;
            try { java.io.OutputStream o = getContentResolver().openOutputStream(data.getData()); o.write(t.getBytes("UTF-8")); o.close(); ok = true; } catch (Exception e) { android.util.Log.i("checklists", "save: " + e); }
            saved(ok);
        }
        if (code != 1 || picking == null) return;
        picking.onReceiveValue(result == RESULT_OK && data != null && data.getData() != null ? new Uri[]{data.getData()} : null);
        picking = null;
    }
    @Override public void onBackPressed() {
        web.evaluateJavascript("!!(window.goBack&&goBack())", new ValueCallback<String>() {
            @Override public void onReceiveValue(String v) { if (!"true".equals(v)) moveTaskToBack(true); }
        });
    }
    @Override protected void onPause() { super.onPause(); web.evaluateJavascript("document.activeElement&&document.activeElement.className==='nt'&&document.activeElement.blur()", null); }
    @Override protected void onDestroy() { web.destroy(); super.onDestroy(); }
}
