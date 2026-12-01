package at.gymapp.tracker;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Insets;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.os.VibratorManager;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.webkit.JavascriptInterface;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.window.OnBackInvokedCallback;
import android.window.OnBackInvokedDispatcher;

public class MainActivity extends Activity {

    private static final String START_URL = "file:///android_asset/web/index.html";
    private static final int REQ_EXPORT = 41;
    private static final int REQ_IMPORT = 42;
    private static final int MAX_IMPORT_BYTES = 20 * 1024 * 1024;
    private String pendingExport;
    private static volatile boolean foreground;

    private final Handler main = new Handler(Looper.getMainLooper());
    private FrameLayout root;
    private WebView web;
    private boolean pageReady;
    private float insetTop, insetBottom;
    private OnBackInvokedCallback backCallback;

    static boolean isInForeground() {
        return foreground;
    }

    @SuppressLint({"SetJavaScriptEnabled", "AddJavascriptInterface"})
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Workout.ensureChannels(this);

        Window w = getWindow();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            w.setDecorFitsSystemWindows(false);
        } else {
            w.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        }
        w.setStatusBarColor(Color.TRANSPARENT);
        w.setNavigationBarColor(Color.TRANSPARENT);

        root = new FrameLayout(this);
        web = new WebView(this);
        root.addView(web, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        setContentView(root);
        applyTheme();

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(true);
        s.setAllowContentAccess(false);
        s.setTextZoom(100);
        s.setSupportZoom(false);
        s.setBuiltInZoomControls(false);
        s.setDisplayZoomControls(false);
        s.setMediaPlaybackRequiresUserGesture(true);
        web.setVerticalScrollBarEnabled(false);
        web.setHorizontalScrollBarEnabled(false);
        web.setOverScrollMode(View.OVER_SCROLL_NEVER);
        web.setLongClickable(false);
        web.setOnLongClickListener(v -> true);
        web.setHapticFeedbackEnabled(false);
        web.addJavascriptInterface(new Bridge(), "AndroidBridge");
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri u = request.getUrl();
                if ("file".equals(u.getScheme())) return false;
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, u));
                } catch (Exception ignored) {
                }
                return true;
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                pageReady = true;
                pushInsets();
                js("window.__setDark && window.__setDark(" + isDark() + ")");
                js("window.__fg && window.__fg(" + foreground + ")");
            }
        });

        root.setOnApplyWindowInsetsListener((v, insets) -> {
            float d = getResources().getDisplayMetrics().density;
            int top, bottomBars, ime;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Insets bars = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                top = bars.top;
                bottomBars = bars.bottom;
                ime = insets.getInsets(WindowInsets.Type.ime()).bottom;
            } else {
                top = insets.getSystemWindowInsetTop();
                bottomBars = insets.getStableInsetBottom();
                ime = insets.getSystemWindowInsetBottom();
            }
            boolean keyboard = ime > bottomBars;
            root.setPadding(0, 0, 0, keyboard ? ime : 0);
            insetTop = top / d;
            insetBottom = keyboard ? 0 : bottomBars / d;
            pushInsets();
            return insets;
        });

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            backCallback = this::handleBack;
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, backCallback);
        }

        web.loadUrl(START_URL);
    }

    // ---------- lifecycle ----------

    @Override
    protected void onResume() {
        super.onResume();
        foreground = true;
        web.onResume();
        Workout.cancelRestDone(this);
        js("window.__fg && window.__fg(true)");
    }

    @Override
    protected void onPause() {
        foreground = false;
        js("window.__fg && window.__fg(false)");
        web.onPause();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && backCallback != null) {
            getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(backCallback);
        }
        if (web != null) {
            root.removeView(web);
            web.destroy();
            web = null;
        }
        super.onDestroy();
    }

    @SuppressWarnings("deprecation")
    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        Uri uri = data == null ? null : data.getData();
        if (requestCode == REQ_EXPORT) {
            String json = pendingExport;
            pendingExport = null;
            if (resultCode != RESULT_OK || uri == null || json == null) return;
            new Thread(() -> {
                boolean ok = false;
                try (java.io.OutputStream out = getContentResolver().openOutputStream(uri, "wt")) {
                    if (out != null) {
                        out.write(json.getBytes(java.nio.charset.StandardCharsets.UTF_8));
                        ok = true;
                    }
                } catch (Exception ignored) {
                }
                js("window.__app && window.__app.say('" + (ok ? "Sicherung gespeichert" : "Speichern fehlgeschlagen") + "')");
            }).start();
        } else if (requestCode == REQ_IMPORT) {
            if (resultCode != RESULT_OK || uri == null) return;
            new Thread(() -> {
                String text = null;
                try (java.io.InputStream in = getContentResolver().openInputStream(uri)) {
                    if (in != null) {
                        java.io.ByteArrayOutputStream buf = new java.io.ByteArrayOutputStream();
                        byte[] chunk = new byte[64 * 1024];
                        int n, total = 0;
                        while ((n = in.read(chunk)) != -1) {
                            total += n;
                            if (total > MAX_IMPORT_BYTES) throw new java.io.IOException("too large");
                            buf.write(chunk, 0, n);
                        }
                        text = buf.toString("UTF-8");
                    }
                } catch (Exception ignored) {
                }
                if (text == null) {
                    js("window.__app && window.__app.say('Datei konnte nicht gelesen werden')");
                } else {
                    js("window.__importResult && window.__importResult(" + org.json.JSONObject.quote(text) + ")");
                }
            }).start();
        }
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        applyTheme();
        js("window.__setDark && window.__setDark(" + isDark() + ")");
    }

    @SuppressWarnings("deprecation")
    @Override
    public void onBackPressed() {
        handleBack();
    }

    private void handleBack() {
        if (web == null || !pageReady) {
            moveTaskToBack(true);
            return;
        }
        web.evaluateJavascript("window.__back ? window.__back() : 'exit'", result -> {
            if (result != null && result.contains("handled")) return;
            // Workout screen or start screen: leave the app, everything keeps running.
            moveTaskToBack(true);
        });
    }

    // ---------- look ----------

    private boolean isDark() {
        return (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
    }

    @SuppressWarnings("deprecation")
    private void applyTheme() {
        boolean dark = isDark();
        int bg = dark ? Color.BLACK : 0xFFF2F2F2;
        getWindow().getDecorView().setBackgroundColor(bg);
        root.setBackgroundColor(bg);
        web.setBackgroundColor(bg);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            WindowInsetsController c = getWindow().getInsetsController();
            if (c != null) {
                int mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                c.setSystemBarsAppearance(dark ? 0 : mask, mask);
            }
        } else {
            View decor = getWindow().getDecorView();
            int flags = decor.getSystemUiVisibility();
            int light = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            decor.setSystemUiVisibility(dark ? (flags & ~light) : (flags | light));
        }
        getWindow().setNavigationBarContrastEnforced(false);
        getWindow().setStatusBarContrastEnforced(false);
    }

    private void pushInsets() {
        if (!pageReady) return;
        js("document.documentElement.style.setProperty('--sat','" + insetTop + "px');"
                + "document.documentElement.style.setProperty('--sab','" + insetBottom + "px');");
    }

    private void js(String code) {
        main.post(() -> {
            if (web != null && pageReady) web.evaluateJavascript(code, null);
        });
    }

    // ---------- bridge for the web interface ----------

    private final class Bridge {
        @JavascriptInterface
        public void sync(String json) {
            Workout.save(getApplicationContext(), json);
            main.post(() -> WorkoutService.apply(getApplicationContext()));
        }

        @JavascriptInterface
        public void saveData(String json) {
            // commit() on the bridge thread: written to disk before the call returns.
            getSharedPreferences("appdata", MODE_PRIVATE).edit().putString("data", json).commit();
        }

        @JavascriptInterface
        public String loadData() {
            return getSharedPreferences("appdata", MODE_PRIVATE).getString("data", "");
        }

        @JavascriptInterface
        public void shareImage(String base64, String kind, String action, String color) {
            main.post(() -> {
                String msg;
                try {
                    msg = Share.run(MainActivity.this, base64, kind, action, color);
                } catch (Exception e) {
                    msg = "Teilen fehlgeschlagen";
                }
                if (msg != null) js("window.__app && window.__app.say(" + org.json.JSONObject.quote(msg) + ")");
            });
        }

        @JavascriptInterface
        public void exportData(String json, String fileName) {
            main.post(() -> {
                pendingExport = json;
                Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT)
                        .addCategory(Intent.CATEGORY_OPENABLE)
                        .setType("application/json")
                        .putExtra(Intent.EXTRA_TITLE, fileName);
                try {
                    startActivityForResult(i, REQ_EXPORT);
                } catch (Exception e) {
                    pendingExport = null;
                    js("window.__app && window.__app.say('Kein Dateimanager gefunden')");
                }
            });
        }

        @JavascriptInterface
        public void importData() {
            main.post(() -> {
                Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT)
                        .addCategory(Intent.CATEGORY_OPENABLE)
                        .setType("*/*")
                        .putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"application/json", "text/plain", "application/octet-stream"});
                try {
                    startActivityForResult(i, REQ_IMPORT);
                } catch (Exception e) {
                    js("window.__app && window.__app.say('Kein Dateimanager gefunden')");
                }
            });
        }

        @JavascriptInterface
        public void setQuotes(String json) {
            MotivationReceiver.setQuotes(getApplicationContext(), json);
        }

        @JavascriptInterface
        public void setMotivation(boolean on, int hour) {
            MotivationReceiver.configure(getApplicationContext(), on, hour);
        }

        @JavascriptInterface
        public void scheduleRecap(String at, String title, String text) {
            long when;
            try {
                when = Long.parseLong(at);
            } catch (NumberFormatException e) {
                when = 0L;
            }
            RecapReceiver.schedule(getApplicationContext(), when, title, text);
        }

        @JavascriptInterface
        public boolean isDark() {
            return MainActivity.this.isDark();
        }

        @JavascriptInterface
        public void vibrate(int ms) {
            int dur = Math.max(20, Math.min(ms, 1000));
            Vibrator v;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                VibratorManager vm = getSystemService(VibratorManager.class);
                v = vm == null ? null : vm.getDefaultVibrator();
            } else {
                v = getSystemService(Vibrator.class);
            }
            if (v != null && v.hasVibrator()) v.vibrate(VibrationEffect.createOneShot(dur, VibrationEffect.DEFAULT_AMPLITUDE));
        }

        @JavascriptInterface
        public void askNotifications() {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return;
            main.post(() -> {
                if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                    requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
                }
            });
        }
    }
}
