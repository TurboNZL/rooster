package nz.turbo.rooster;

import android.app.Activity;
import android.app.DownloadManager;
import android.app.PendingIntent;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInstaller;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.Insets;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.view.inputmethod.EditorInfo;
import android.webkit.CookieManager;
import android.webkit.URLUtil;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.webkit.WebViewCompat;
import androidx.webkit.WebViewFeature;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/** The Rooster page, with claude.ai laid over it. Each account has its own WebView profile, so its own sign-in. */
public class MainActivity extends Activity {
    private static final int PICK = 1;
    private static final String SHIM = "(()=>{if(window!==top)return;const s=(...a)=>roosterBridge.postMessage(JSON.stringify(a));let f;"
        + "window.rooster={show:(k,u,b,t)=>s('show',k,u,b.x,b.y,b.width,b.height,t||''),hide:()=>s('hide'),cover:on=>s('cover',!!on),open:(k,u)=>s('open',k,u),nav:(k,w)=>s('nav',k,w),forget:()=>s('forget'),update:{check:()=>new Promise(r=>{window.rooster.checked=r;s('check')}),run:f=>new Promise(r=>{window.rooster.progress=f;window.rooster.done=r;s('update')})},tint:c=>s('tint',c),onLink:g=>{f=g},link:u=>f&&f(u)}})()";
    private SharedPreferences prefs;
    private FrameLayout root;
    private WebView page;
    private String home = "";
    /** One live claude.ai page per chat and account ("a:chat id"), least recently shown first. */
    private final Map<String, WebView> claude = new LinkedHashMap<>(8, .75f, true);
    private final Map<String, String> left = new HashMap<>();
    private static final int KEEP = 3;
    private final Map<String, String> asked = new HashMap<>();
    private String shown;
    private boolean covered;
    private ValueCallback<Uri[]> picking;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = getSharedPreferences("rooster", MODE_PRIVATE);
        home = prefs.getString("url", "");
        root = new FrameLayout(this);
        root.setBackgroundColor(getColor(R.color.bg));
        root.setOnApplyWindowInsetsListener((v, in) -> {
            if (Build.VERSION.SDK_INT >= 30) { Insets i = in.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime()); v.setPadding(i.left, i.top, i.right, i.bottom); return WindowInsets.CONSUMED; }
            v.setPadding(in.getSystemWindowInsetLeft(), in.getSystemWindowInsetTop(), in.getSystemWindowInsetRight(), in.getSystemWindowInsetBottom());
            return in.consumeSystemWindowInsets();
        });
        setContentView(root);
        if ((getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0) WebView.setWebContentsDebuggingEnabled(true);
        if (!fromLink(getIntent())) { if (home.isEmpty()) connect("", ""); else open(); }
    }

    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); fromLink(i); }

    /** rooster://connect?url=... only fills in the address; the person still presses Connect. */
    private boolean fromLink(Intent i) {
        Uri u = i == null ? null : i.getData();
        if (u == null || !"rooster".equals(u.getScheme())) return false;
        String to = u.getQueryParameter("url");
        i.setData(null);
        if (to == null || (to.equals(home) && page != null)) return false;
        connect(to, "");
        return true;
    }

    private int dp(float n) { return Math.round(n * getResources().getDisplayMetrics().density); }
    private GradientDrawable round(int color, int r) { GradientDrawable d = new GradientDrawable(); d.setColor(color); d.setCornerRadius(dp(r)); return d; }
    private boolean isHome(Uri u) { return !home.isEmpty() && home.equals(origin(u)); }
    private static String origin(Uri u) { return u.getScheme() + "://" + u.getAuthority(); }
    private static boolean isClaude(Uri u) { String h = u.getHost(); return "https".equals(u.getScheme()) && h != null && (h.equals("claude.ai") || h.endsWith(".claude.ai")); }

    private void clear() {
        for (WebView w : claude.values()) { root.removeView(w); w.destroy(); }
        claude.clear(); asked.clear(); left.clear(); shown = null; covered = false;
        root.removeAllViews();
        if (page != null) { page.destroy(); page = null; }
    }

    /* ---- the address, asked once ---- */
    private void connect(String url, String problem) {
        clear();
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL); l.setGravity(Gravity.CENTER); l.setPadding(dp(28), dp(28), dp(28), dp(28));
        TextView t = new TextView(this); t.setText("Rooster"); t.setTextSize(32); t.setTextColor(0xFFEEF2E8); t.setGravity(Gravity.CENTER);
        TextView p = new TextView(this); p.setText("Enter the address of your Rooster page. Tailscale needs to be on."); p.setTextSize(16); p.setTextColor(0xFFA9B1A4); p.setGravity(Gravity.CENTER); p.setPadding(0, dp(8), 0, dp(20));
        EditText e = new EditText(this); e.setSingleLine(); e.setText(url); e.setHint("computer.your-network.ts.net:8444"); e.setHintTextColor(0xFF7E867A); e.setTextColor(0xFFEEF2E8); e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI); e.setImeOptions(EditorInfo.IME_ACTION_GO); e.setBackground(round(0xFF20261F, 28)); e.setPadding(dp(20), dp(16), dp(20), dp(16)); e.setContentDescription("Address");
        Button b = new Button(this); b.setText("Connect"); b.setAllCaps(false); b.setTextSize(16); b.setTextColor(0xFF14200F); b.setBackground(round(0xFFB9E27C, 20)); b.setStateListAnimator(null);
        TextView err = new TextView(this); err.setText(problem); err.setTextColor(0xFFFFB59C); err.setGravity(Gravity.CENTER); err.setPadding(0, dp(16), 0, 0);
        l.addView(t); l.addView(p); l.addView(e, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-1, dp(56)); bp.topMargin = dp(12); l.addView(b, bp); l.addView(err);
        root.addView(l, new FrameLayout.LayoutParams(-1, -1));
        e.setOnEditorActionListener((v, a, k) -> { b.performClick(); return true; });
        b.setOnClickListener(v -> {
            String s = e.getText().toString().trim();
            Uri u = Uri.parse(s.matches("^https?://.*") ? s : "https://" + s);
            boolean test = (getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0;
            if (u.getHost() == null || !(test || "https".equals(u.getScheme()))) { err.setText("That address doesn't look right."); return; }
            b.setEnabled(false); err.setText("Connecting…");
            String o = origin(u);
            new Thread(() -> { boolean ok = answers(o); runOnUiThread(() -> { if (isDestroyed()) return; b.setEnabled(true); if (!ok) { err.setText("Rooster didn't answer at that address. Check it, and check that Tailscale is on."); return; } home = o; prefs.edit().putString("url", o).apply(); open(); }); }).start();
        });
    }

    private static boolean answers(String origin) {
        try {
            HttpURLConnection c = (HttpURLConnection) new URL(origin + "/api/hello").openConnection();
            c.setConnectTimeout(8000); c.setReadTimeout(8000);
            try (InputStream in = c.getInputStream()) { ByteArrayOutputStream o = new ByteArrayOutputStream(); byte[] x = new byte[2048]; int n; while ((n = in.read(x)) > 0 && o.size() < 10000) o.write(x, 0, n); return "rooster".equals(new JSONObject(o.toString("UTF-8")).optString("app")); }
        } catch (Exception e) { return false; }
    }

    /* ---- the page ---- */
    private void settings(WebView w) {
        WebSettings s = w.getSettings();
        s.setJavaScriptEnabled(true); s.setDomStorageEnabled(true); s.setAllowFileAccess(false); s.setAllowContentAccess(false); s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        w.setBackgroundColor(getColor(R.color.bg));
        w.setWebChromeClient(new WebChromeClient() {
            @Override public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams p) {
                if (picking != null) picking.onReceiveValue(null);
                picking = cb;
                Intent i = new Intent(Intent.ACTION_GET_CONTENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*").putExtra(Intent.EXTRA_ALLOW_MULTIPLE, p.getMode() == FileChooserParams.MODE_OPEN_MULTIPLE);
                String[] t = p.getAcceptTypes(); if (t.length > 0 && t[0].contains("/")) i.putExtra(Intent.EXTRA_MIME_TYPES, t);
                try { startActivityForResult(i, PICK); } catch (ActivityNotFoundException e) { picking = null; return false; }
                return true;
            }
        });
        w.setDownloadListener((url, agent, disposition, type, size) -> {
            if (!URLUtil.isNetworkUrl(url)) { Toast.makeText(this, "That can't be downloaded here.", Toast.LENGTH_SHORT).show(); return; }
            String name = URLUtil.guessFileName(url, disposition, type);
            if (disposition != null && disposition.contains("filename*=UTF-8''")) name = Uri.decode(disposition.substring(disposition.indexOf("''") + 2)).replaceAll("[/\\\\]", "_");
            DownloadManager.Request r = new DownloadManager.Request(Uri.parse(url)).setMimeType(type).setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
            String c = w == page ? null : cookies(w).getCookie(url);
            if (c != null) r.addRequestHeader("Cookie", c);
            if (Build.VERSION.SDK_INT >= 29) r.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, name); else r.setDestinationInExternalFilesDir(this, Environment.DIRECTORY_DOWNLOADS, name);
            getSystemService(DownloadManager.class).enqueue(r);
            Toast.makeText(this, "Downloading " + name, Toast.LENGTH_SHORT).show();
        });
    }

    private CookieManager cookies(WebView w) { return WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE) ? WebViewCompat.getProfile(w).getCookieManager() : CookieManager.getInstance(); }

    private void outside(Uri u) {
        if (!"https".equals(u.getScheme()) && !"http".equals(u.getScheme()) && !"mailto".equals(u.getScheme())) return;
        try { startActivity(new Intent(Intent.ACTION_VIEW, u)); } catch (ActivityNotFoundException e) { Toast.makeText(this, "No app can open that link.", Toast.LENGTH_SHORT).show(); }
    }

    private void open() {
        clear();
        page = new WebView(this); settings(page);
        boolean can = WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER) && WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT) && WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE);
        if (can) { // only the page itself may use this, never claude.ai or anything it links to
            WebViewCompat.addWebMessageListener(page, "roosterBridge", Set.of(home), (v, m, from, main, reply) -> { if (main && m.getData() != null) told(m.getData()); });
            WebViewCompat.addDocumentStartJavaScript(page, SHIM, Set.of(home));
        }
        page.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                Uri u = r.getUrl();
                if (isHome(u) || !r.isForMainFrame()) return false;
                if (can && isClaude(u)) v.evaluateJavascript("rooster.link(" + JSONObject.quote(u.toString()) + ")", null); else outside(u);
                return true;
            }
            @Override public void onReceivedError(WebView v, WebResourceRequest r, WebResourceError e) { if (r.isForMainFrame()) root.post(() -> connect(home, "Can't reach your page. Check that Tailscale is on, then press Connect.")); }
        });
        root.addView(page, new FrameLayout.LayoutParams(-1, -1));
        page.loadUrl(home + "/");
    }

    /* ---- claude.ai over the page ---- */
    private void told(String text) {
        try {
            org.json.JSONArray a = new org.json.JSONArray(text);
            switch (a.getString(0)) {
                case "show": {
                    String k = a.getString(1), url = a.getString(2), tab = a.optString(7), id = k + ":" + tab;
                    if (!k.matches("[a-z]") || !tab.matches("[\\w-]{0,64}") || !isClaude(Uri.parse(url))) return;
                    WebView w = claude.get(id); boolean fresh = w == null; if (fresh) w = view(id, k);
                    float d = getResources().getDisplayMetrics().density;
                    FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(Math.round((float) a.getDouble(5) * d), Math.round((float) a.getDouble(6) * d));
                    p.leftMargin = Math.round((float) a.getDouble(3) * d); p.topMargin = Math.round((float) a.getDouble(4) * d);
                    w.setLayoutParams(p);
                    boolean same = url.equals(asked.get(id));
                    if (!same || fresh) { w.loadUrl(same && left.get(id) != null ? left.get(id) : url); asked.put(id, url); }
                    shown = id; place(); return;
                }
                case "hide": shown = null; place(); return;
                case "cover": covered = a.getBoolean(1); place(); return;
                case "open": { Uri u = Uri.parse(a.getString(2)); if (isClaude(u)) outside(u); return; }
                case "nav": { WebView w = shown == null || !shown.startsWith(a.getString(1) + ":") ? null : claude.get(shown); if (w == null) return; if ("back".equals(a.getString(2))) { if (w.canGoBack()) w.goBack(); } else w.reload(); return; }
                case "check": check(); return;
                case "update": update(); return;
                case "tint": tint(a.getString(1)); return;
                case "forget": connect(home, "");
            }
        } catch (org.json.JSONException e) { /* not one of ours */ }
    }

    private static final String RELEASES = "https://github.com/TurboNZL/rooster/releases";

    /** The bars around the page take its colour, which changes with the account. */
    private void tint(String hex) {
        if (!hex.matches("#[0-9a-f]{6}")) return;
        int c = Color.parseColor(hex);
        root.setBackgroundColor(c); getWindow().setBackgroundDrawable(new ColorDrawable(c)); getWindow().setStatusBarColor(c); getWindow().setNavigationBarColor(c);
    }

    private volatile boolean updating;

    private void tell(String js) { runOnUiThread(() -> { if (page != null && !isDestroyed()) page.evaluateJavascript(js, null); }); }

    private void stopped(String message) {
        updating = false;
        try { tell("window.rooster?.done?.(" + new JSONObject().put("ok", false).put("message", message) + ")"); } catch (org.json.JSONException e) { /* a fixed text always fits */ }
    }

    /** Downloads the newest APK straight into Android's installer, which checks it is signed like this one and asks first. */
    private void update() {
        if (!getPackageManager().canRequestPackageInstalls()) {
            startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + getPackageName())));
            stopped("Allow Rooster to install apps, then press Try again."); return;
        }
        if (updating) return;
        updating = true; Installed.failed = this::stopped;
        new Thread(() -> {
            PackageInstaller installer = getPackageManager().getPackageInstaller();
            int id = -1;
            try {
                HttpURLConnection c = (HttpURLConnection) new URL(RELEASES + "/latest/download/rooster-android.apk").openConnection();
                c.setConnectTimeout(8000); c.setReadTimeout(30000);
                if (c.getResponseCode() != 200) throw new IOException("not there");
                long size = c.getContentLengthLong();
                id = installer.createSession(new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL));
                try (PackageInstaller.Session s = installer.openSession(id)) {
                    try (InputStream in = c.getInputStream(); OutputStream out = s.openWrite("rooster.apk", 0, size)) {
                        byte[] b = new byte[65536]; long done = 0; int n, was = -1;
                        while ((n = in.read(b)) > 0) { out.write(b, 0, n); done += n; int p = size > 0 ? (int) (100 * done / size) : 0; if (p != was) { was = p; tell("window.rooster?.progress?.(" + p + ")"); } }
                        s.fsync(out);
                    }
                    int flags = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0);
                    s.commit(PendingIntent.getBroadcast(this, id, new Intent(this, Installed.class), flags).getIntentSender());
                }
                updating = false;
            } catch (Exception e) {
                if (id >= 0) try { installer.abandonSession(id); } catch (Exception x) { /* already gone */ }
                stopped("Couldn't download the update.");
            }
        }).start();
    }

    /** github.com/…/releases/latest redirects to the newest version's page, so its address names the version. */
    private void check() {
        String have = BuildConfig.VERSION_NAME;
        new Thread(() -> {
            JSONObject r = new JSONObject();
            try {
                r.put("current", have);
                HttpURLConnection c = (HttpURLConnection) new URL(RELEASES + "/latest").openConnection();
                c.setInstanceFollowRedirects(false); c.setConnectTimeout(8000); c.setReadTimeout(8000);
                String to = c.getHeaderField("Location"), v = to == null ? "" : to.substring(to.lastIndexOf('/') + 1).replaceFirst("^v", "");
                c.disconnect();
                if (!v.matches("\\d+\\.\\d+\\.\\d+")) r.put("reason", "Couldn't check for updates."); else if (newer(v, have)) r.put("version", v);
            } catch (Exception e) { try { r.put("reason", "Couldn't check for updates."); } catch (org.json.JSONException x) { /* a fixed text always fits */ } }
            runOnUiThread(() -> { if (page != null && !isDestroyed()) page.evaluateJavascript("window.rooster?.checked?.(" + r + ")", null); });
        }).start();
    }

    private static boolean newer(String a, String b) {
        if (!b.matches("\\d+\\.\\d+\\.\\d+")) return false;
        String[] x = a.split("\\."), y = b.split("\\.");
        for (int i = 0; i < 3; i++) { int d = Integer.parseInt(x[i]) - Integer.parseInt(y[i]); if (d != 0) return d > 0; }
        return false;
    }

    private void place() { for (Map.Entry<String, WebView> e : claude.entrySet()) e.getValue().setVisibility(e.getKey().equals(shown) && !covered ? View.VISIBLE : View.INVISIBLE); }

    private WebView view(String id, String k) {
        while (claude.size() >= KEEP) { // the one unused longest closes; its address is kept
            Map.Entry<String, WebView> old = claude.entrySet().iterator().next();
            WebView o = old.getValue(); String at = o.getUrl();
            if (at != null && isClaude(Uri.parse(at))) left.put(old.getKey(), at);
            claude.remove(old.getKey()); root.removeView(o); o.destroy();
        }
        WebView w = new WebView(this);
        WebViewCompat.setProfile(w, "claude-" + k); // has to come before anything else touches it
        settings(w);
        w.setOutlineProvider(new android.view.ViewOutlineProvider() { @Override public void getOutline(View v, android.graphics.Outline o) { o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), dp(28)); } });
        w.setClipToOutline(true);
        w.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) { Uri u = r.getUrl(); if (!r.isForMainFrame() || isClaude(u)) return false; outside(u); return true; }
        });
        root.addView(w); claude.put(id, w);
        return w;
    }

    @Override protected void onActivityResult(int code, int result, Intent data) {
        super.onActivityResult(code, result, data);
        if (code != PICK || picking == null) return;
        Uri[] got = null;
        if (result == RESULT_OK && data != null) {
            if (data.getClipData() != null) { got = new Uri[data.getClipData().getItemCount()]; for (int i = 0; i < got.length; i++) got[i] = data.getClipData().getItemAt(i).getUri(); }
            else if (data.getData() != null) got = new Uri[]{data.getData()};
        }
        picking.onReceiveValue(got); picking = null;
    }

    @Override public void onBackPressed() {
        WebView c = shown == null || covered ? null : claude.get(shown);
        if (c != null && c.canGoBack()) c.goBack();
        else if (page != null && page.canGoBack()) page.goBack();
        else super.onBackPressed();
    }

    @Override protected void onPause() { super.onPause(); CookieManager.getInstance().flush(); for (WebView w : claude.values()) cookies(w).flush(); }
    @Override protected void onDestroy() { clear(); super.onDestroy(); }
}
