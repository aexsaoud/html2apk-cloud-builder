package com.xtools.aex;

import android.annotation.SuppressLint;
import android.app.DownloadManager;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.webkit.CookieManager;
import android.webkit.GeolocationPermissions;
import android.webkit.PermissionRequest;
import android.webkit.URLUtil;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;
import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HashMap;
import java.util.Map;
import javax.crypto.Cipher;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;

public class MainActivity extends AppCompatActivity {

    private static final boolean USE_VAULT = true;
    private static final String VAULT_HOST = "appassets.local";
    private static final byte[] K_A = new byte[]{ (byte) 0x59, (byte) 0xe0, (byte) 0x17, (byte) 0xb9, (byte) 0xc9, (byte) 0xb0, (byte) 0x17, (byte) 0xaa, (byte) 0x45, (byte) 0xd6, (byte) 0x57, (byte) 0xf3, (byte) 0x50, (byte) 0x0b, (byte) 0xfa, (byte) 0x70, (byte) 0x57, (byte) 0xa0, (byte) 0x40, (byte) 0x40, (byte) 0x2d, (byte) 0x80, (byte) 0xe1, (byte) 0xac, (byte) 0xcc, (byte) 0x67, (byte) 0xaa, (byte) 0x4d, (byte) 0x13, (byte) 0x51, (byte) 0x81, (byte) 0x5f };
    private static final byte[] K_B = new byte[]{ (byte) 0xab, (byte) 0x84, (byte) 0xfc, (byte) 0x4a, (byte) 0xa5, (byte) 0x47, (byte) 0xb1, (byte) 0xbe, (byte) 0x05, (byte) 0x2c, (byte) 0xa4, (byte) 0x98, (byte) 0xc1, (byte) 0x04, (byte) 0x07, (byte) 0x39, (byte) 0xcf, (byte) 0xd8, (byte) 0x48, (byte) 0x62, (byte) 0x71, (byte) 0x2c, (byte) 0xb2, (byte) 0xcc, (byte) 0x8f, (byte) 0x3f, (byte) 0x51, (byte) 0x7c, (byte) 0x8b, (byte) 0xf6, (byte) 0x83, (byte) 0xe5 };
    private static final Map<String, String> VAULT_MAP = new HashMap<>();

    static {
        VAULT_MAP.put("tool.html", "v/a0.dat");
        VAULT_MAP.put("index.html", "v/a1.dat");
    }

    private static final boolean APP_LOCK_ENABLED = false;
    private static final int PIN_LENGTH = 4;
    private static final String PIN_HASH = "";

    private WebView webView;
    private SwipeRefreshLayout swipeRefresh;
    private ProgressBar progressBar;
    private LinearLayout mainColumn;
    private ValueCallback<Uri[]> filePathCallback;
    private long lastBackPress = 0L;
    private float touchStartX = 0f;
    private String initialHost = "";
    private String startUrl = "";
    private boolean appUnlocked = !APP_LOCK_ENABLED;
    private StringBuilder pinBuffer = new StringBuilder();

    private final ActivityResultLauncher<Intent> fileChooserLauncher =
        registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
            if (filePathCallback == null) return;
            Uri[] results = null;
            if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                Uri uri = result.getData().getData();
                if (uri != null) results = new Uri[]{ uri };
            }
            filePathCallback.onReceiveValue(results);
            filePathCallback = null;
        });

    private byte[] deriveVaultKey() {
        byte[] key = new byte[32];
        for (int i = 0; i < 32; i++) key[i] = (byte) (K_A[i] ^ K_B[i]);
        return key;
    }

    private byte[] readAndDecryptVaultAsset(String vaultPath) throws Exception {
        InputStream is = getAssets().open(vaultPath);
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        while ((n = is.read(buf)) != -1) bos.write(buf, 0, n);
        is.close();
        byte[] all = bos.toByteArray();
        if (all.length <= 16) throw new IllegalStateException("Corrupt vault asset");
        byte[] iv = new byte[16];
        byte[] cipherBytes = new byte[all.length - 16];
        System.arraycopy(all, 0, iv, 0, 16);
        System.arraycopy(all, 16, cipherBytes, 0, cipherBytes.length);
        Cipher cipher = Cipher.getInstance("AES/CBC/PKCS5Padding");
        cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(deriveVaultKey(), "AES"), new IvParameterSpec(iv));
        return cipher.doFinal(cipherBytes);
    }

    private String guessMime(String path) {
        String p = path.toLowerCase();
        if (p.endsWith(".html") || p.endsWith(".htm")) return "text/html";
        if (p.endsWith(".css")) return "text/css";
        if (p.endsWith(".js")) return "application/javascript";
        if (p.endsWith(".json")) return "application/json";
        if (p.endsWith(".svg")) return "image/svg+xml";
        if (p.endsWith(".png")) return "image/png";
        if (p.endsWith(".jpg") || p.endsWith(".jpeg")) return "image/jpeg";
        if (p.endsWith(".webp")) return "image/webp";
        if (p.endsWith(".woff2")) return "font/woff2";
        return "application/octet-stream";
    }

    private String sha256Hex(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : digest) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (Exception e) {
            return "";
        }
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }

    private void updatePinDots(LinearLayout dotsRow, int filled, boolean isError) {
        for (int i = 0; i < dotsRow.getChildCount(); i++) {
            View dot = dotsRow.getChildAt(i);
            GradientDrawable gd = new GradientDrawable();
            gd.setShape(GradientDrawable.OVAL);
            if (isError) {
                gd.setColor(Color.parseColor("#F43F5E"));
                gd.setStroke(dp(2), Color.parseColor("#F43F5E"));
            } else if (i < filled) {
                gd.setColor(Color.parseColor("#e24e26"));
                gd.setStroke(dp(2), Color.parseColor("#e24e26"));
            } else {
                gd.setColor(Color.TRANSPARENT);
                gd.setStroke(dp(2), Color.parseColor("#66FFFFFF"));
            }
            dot.setBackground(gd);
        }
    }

    private View buildAppLockOverlay(FrameLayout root) {
        LinearLayout lock = new LinearLayout(this);
        lock.setOrientation(LinearLayout.VERTICAL);
        lock.setGravity(Gravity.CENTER);
        lock.setBackgroundColor(Color.parseColor("#141312"));
        lock.setPadding(dp(24), dp(36), dp(24), dp(36));

        ImageView iv = new ImageView(this);
        iv.setImageResource(R.mipmap.ic_launcher);
        lock.addView(iv, new LinearLayout.LayoutParams(dp(64), dp(64)));

        TextView title = new TextView(this);
        title.setText(getString(R.string.app_name));
        title.setTextColor(Color.WHITE);
        title.setTextSize(19f);
        title.setTypeface(null, Typeface.BOLD);
        title.setPadding(0, dp(12), 0, dp(4));
        lock.addView(title);

        TextView hint = new TextView(this);
        hint.setText("Enter " + PIN_LENGTH + "-digit PIN");
        hint.setTextColor(Color.parseColor("#A69D98"));
        hint.setTextSize(13f);
        lock.addView(hint);

        LinearLayout dotsRow = new LinearLayout(this);
        dotsRow.setOrientation(LinearLayout.HORIZONTAL);
        dotsRow.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams drLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        drLp.topMargin = dp(20);
        drLp.bottomMargin = dp(28);
        for (int i = 0; i < PIN_LENGTH; i++) {
            View dot = new View(this);
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(dp(14), dp(14));
            dlp.setMargins(dp(7), 0, dp(7), 0);
            dotsRow.addView(dot, dlp);
        }
        updatePinDots(dotsRow, 0, false);
        lock.addView(dotsRow, drLp);

        GridLayout pad = new GridLayout(this);
        pad.setColumnCount(3);
        pad.setRowCount(4);
        String[] keys = new String[]{"1", "2", "3", "4", "5", "6", "7", "8", "9", "C", "0", "⌫"};

        for (String key : keys) {
            TextView btn = new TextView(this);
            btn.setText(key);
            btn.setGravity(Gravity.CENTER);
            btn.setTextColor(Color.WHITE);
            btn.setTextSize((key.equals("C") || key.equals("⌫")) ? 16f : 22f);
            btn.setTypeface(null, Typeface.BOLD);
            GradientDrawable bg = new GradientDrawable();
            bg.setShape(GradientDrawable.OVAL);
            bg.setColor(Color.parseColor((key.equals("C") || key.equals("⌫")) ? "#1F1D1B" : "#2A2624"));
            btn.setBackground(bg);

            GridLayout.LayoutParams glp = new GridLayout.LayoutParams();
            glp.width = dp(66);
            glp.height = dp(66);
            glp.setMargins(dp(10), dp(8), dp(10), dp(8));

            btn.setOnClickListener(v -> {
                if (key.equals("C")) {
                    pinBuffer.setLength(0);
                } else if (key.equals("⌫")) {
                    if (pinBuffer.length() > 0) pinBuffer.deleteCharAt(pinBuffer.length() - 1);
                } else if (pinBuffer.length() < PIN_LENGTH) {
                    pinBuffer.append(key);
                }
                updatePinDots(dotsRow, pinBuffer.length(), false);

                if (pinBuffer.length() == PIN_LENGTH) {
                    String enteredHash = sha256Hex(getPackageName() + ":" + pinBuffer.toString());
                    if (PIN_HASH.equals(enteredHash)) {
                        appUnlocked = true;
                        hint.setText("Unlocked");
                        mainColumn.setVisibility(View.VISIBLE);
                        webView.loadUrl(startUrl);
                        lock.animate().alpha(0f).setDuration(220).withEndAction(() -> root.removeView(lock)).start();
                    } else {
                        updatePinDots(dotsRow, PIN_LENGTH, true);
                        hint.setText("Incorrect PIN · Try again");
                        new Handler(Looper.getMainLooper()).postDelayed(() -> {
                            pinBuffer.setLength(0);
                            hint.setText("Enter " + PIN_LENGTH + "-digit PIN");
                            updatePinDots(dotsRow, 0, false);
                        }, 480);
                    }
                }
            });

            pad.addView(btn, glp);
        }

        lock.addView(pad, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return lock;
    }

    @SuppressLint({"SetJavaScriptEnabled", "ClickableViewAccessibility"})
    @SuppressWarnings("deprecation")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM);
        super.onCreate(savedInstanceState);

        WebView.setWebContentsDebuggingEnabled(false);

        requestWindowFeature(Window.FEATURE_NO_TITLE);
        getWindow().setFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN,
                WindowManager.LayoutParams.FLAG_FULLSCREEN);

        

        startUrl = "https://appassets.local/index.html";
        try {
            Uri parsed = Uri.parse(startUrl);
            if (parsed.getHost() != null) initialHost = parsed.getHost().toLowerCase();
        } catch (Exception ignored) {}

        FrameLayout root = new FrameLayout(this);
        mainColumn = new LinearLayout(this);
        mainColumn.setOrientation(LinearLayout.VERTICAL);

        if (false) {
            LinearLayout bar = new LinearLayout(this);
            bar.setOrientation(LinearLayout.HORIZONTAL);
            bar.setGravity(Gravity.CENTER_VERTICAL);
            bar.setBackgroundColor(Color.parseColor("#e24e26"));
            int pad = dp(14);
            bar.setPadding(pad, pad / 2, pad, pad / 2);

            TextView title = new TextView(this);
            title.setText(getString(R.string.app_name));
            title.setTextColor(Color.WHITE);
            title.setTextSize(17f);
            title.setTypeface(null, Typeface.BOLD);
            bar.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            if (false) {
                TextView ref = new TextView(this);
                ref.setText("↻");
                ref.setTextColor(Color.WHITE);
                ref.setTextSize(22f);
                ref.setGravity(Gravity.CENTER);
                ref.setClickable(true);
                ref.setFocusable(true);
                ref.setOnClickListener(v -> {
                    if (webView != null) {
                        webView.reload();
                        Toast.makeText(MainActivity.this, "Refreshing...", Toast.LENGTH_SHORT).show();
                    }
                });
                bar.addView(ref, new LinearLayout.LayoutParams(dp(40), dp(40)));
            }
            mainColumn.addView(bar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }

        progressBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progressBar.setMax(100);
        progressBar.setVisibility(View.GONE);
        if (true) {
            mainColumn.addView(progressBar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(3)));
        }

        webView = new WebView(this);
        if (true) {
            webView.setVerticalScrollBarEnabled(false);
            webView.setHorizontalScrollBarEnabled(false);
        }
        if (false) {
            webView.setLongClickable(false);
            webView.setHapticFeedbackEnabled(false);
            webView.setOnLongClickListener(v -> true);
        }

        swipeRefresh = new SwipeRefreshLayout(this);
        swipeRefresh.setEnabled(true);
        swipeRefresh.setColorSchemeColors(Color.parseColor("#e24e26"));
        swipeRefresh.setOnRefreshListener(() -> webView.reload());
        swipeRefresh.addView(webView, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        mainColumn.addView(swipeRefresh, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        if (APP_LOCK_ENABLED) mainColumn.setVisibility(View.INVISIBLE);
        root.addView(mainColumn, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        if (APP_LOCK_ENABLED) {
            root.addView(buildAppLockOverlay(root), new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }

        if (false) {
            LinearLayout splash = new LinearLayout(this);
            splash.setOrientation(LinearLayout.VERTICAL);
            splash.setGravity(Gravity.CENTER);
            splash.setBackgroundColor(Color.parseColor("#fdf9f6"));
            if (false) {
                ImageView iv = new ImageView(this);
                iv.setImageResource(R.mipmap.ic_launcher);
                splash.addView(iv, new LinearLayout.LayoutParams(dp(88), dp(88)));
            }
            if (false) {
                TextView tv = new TextView(this);
                tv.setText(getString(R.string.app_name));
                tv.setTextSize(20f);
                tv.setTypeface(null, Typeface.BOLD);
                tv.setTextColor(Color.parseColor("#e24e26"));
                tv.setPadding(0, dp(14), 0, 0);
                splash.addView(tv);
            }
            root.addView(splash, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            new Handler(Looper.getMainLooper()).postDelayed(() ->
                splash.animate().alpha(0f).setDuration(260).withEndAction(() -> root.removeView(splash)).start(),
                1500
            );
        }

        setContentView(root);

        WebSettings s = webView.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setAllowFileAccess(!USE_VAULT);
        s.setAllowContentAccess(true);
        s.setAllowFileAccessFromFileURLs(!USE_VAULT);
        s.setAllowUniversalAccessFromFileURLs(!USE_VAULT);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setBuiltInZoomControls(false);
        s.setDisplayZoomControls(false);
        s.setSupportZoom(false);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        s.setTextZoom(95);
        s.setCacheMode(WebSettings.LOAD_DEFAULT);

        if (true) {
            final int edgePx = dp(36);
            final int minSwipe = dp(80);
            webView.setOnTouchListener((v, ev) -> {
                if (ev.getAction() == MotionEvent.ACTION_DOWN) {
                    touchStartX = ev.getX();
                } else if (ev.getAction() == MotionEvent.ACTION_UP) {
                    float dx = ev.getX() - touchStartX;
                    if (touchStartX < edgePx && dx > minSwipe && webView.canGoBack()) {
                        webView.goBack();
                        return true;
                    } else if (touchStartX > v.getWidth() - edgePx && dx < -minSwipe && webView.canGoForward()) {
                        webView.goForward();
                        return true;
                    }
                }
                return false;
            });
        }

        if (true) {
            webView.setDownloadListener((url, ua, cd, mime, len) -> {
                try {
                    DownloadManager.Request req = new DownloadManager.Request(Uri.parse(url));
                    req.setMimeType(mime);
                    req.addRequestHeader("cookie", CookieManager.getInstance().getCookie(url));
                    req.addRequestHeader("User-Agent", ua);
                    req.setTitle(URLUtil.guessFileName(url, cd, mime));
                    req.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
                    req.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, URLUtil.guessFileName(url, cd, mime));
                    DownloadManager dm = (DownloadManager) getSystemService(DOWNLOAD_SERVICE);
                    if (dm != null) {
                        dm.enqueue(req);
                        Toast.makeText(this, "Downloading file...", Toast.LENGTH_SHORT).show();
                    }
                } catch (Exception ignored) {}
            });
        }

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                if (USE_VAULT && request != null && request.getUrl() != null && VAULT_HOST.equalsIgnoreCase(request.getUrl().getHost())) {
                    String path = request.getUrl().getPath();
                    if (path == null || path.equals("/") || path.isEmpty()) path = "index.html";
                    else if (path.startsWith("/")) path = path.substring(1);
                    String vaultPath = VAULT_MAP.get(path);
                    if (vaultPath != null) {
                        try {
                            byte[] plain = readAndDecryptVaultAsset(vaultPath);
                            String mime = guessMime(path);
                            String enc = (mime.startsWith("text/") || mime.contains("javascript") || mime.contains("json") || mime.contains("svg")) ? "UTF-8" : null;
                            return new WebResourceResponse(mime, enc, new ByteArrayInputStream(plain));
                        } catch (Exception ignored) {}
                    }
                }
                return super.shouldInterceptRequest(view, request);
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest req) {
                String url = req.getUrl().toString();
                if (url.toLowerCase().startsWith("view-source:")) return true;
                if (url.startsWith("file://") || (USE_VAULT && VAULT_HOST.equalsIgnoreCase(req.getUrl().getHost()))) return false;
                if (url.startsWith("http://") || url.startsWith("https://")) {
                    if (false) {
                        String host = req.getUrl().getHost() != null ? req.getUrl().getHost().toLowerCase() : "";
                        if (!initialHost.isEmpty() && !host.equals(initialHost) && !host.endsWith("." + initialHost)) {
                            try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))); } catch (ActivityNotFoundException ignored) {}
                            return true;
                        }
                    }
                    return false;
                }
                try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))); } catch (ActivityNotFoundException ignored) {}
                return true;
            }

            @Override
            public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                if (true && request != null && request.isForMainFrame()) {
                    view.loadDataWithBaseURL(null, "<!DOCTYPE html><html><head><meta name='viewport' content='width=device-width,initial-scale=1'><style>body{font-family:sans-serif;display:flex;flex-direction:column;align-items:center;justify-content:center;min-height:100vh;margin:0;background:#FDF9F6;color:#1E1A18;text-align:center;padding:24px;}h2{margin:0 0 8px;}p{color:#6B625D;margin:0 0 20px;font-size:14px;}button{background:#e24e26;color:#fff;border:0;padding:12px 28px;border-radius:999px;font-size:15px;font-weight:600;}</style></head><body><h2>No Internet Connection</h2><p>Please check your connection and try again.</p><button onclick='location.reload()'>Retry</button></body></html>", "text/html", "UTF-8", null);
                }
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                swipeRefresh.setRefreshing(false);
                progressBar.setVisibility(View.GONE);
                if (95 != 100) {
                    view.evaluateJavascript("document.documentElement.style.zoom='95%';", null);
                }
                if (false) {
                    view.evaluateJavascript(
                        "(function(){" +
                        "var s=document.createElement('style');" +
                        "s.innerHTML='html,body,body *{-webkit-user-select:none!important;user-select:none!important;-webkit-touch-callout:none!important;}input,textarea,select{-webkit-user-select:text!important;user-select:text!important;-webkit-touch-callout:default!important;}';" +
                        "if(document.head)document.head.appendChild(s);" +
                        "var ok=function(t){return t&&/^(INPUT|TEXTAREA|SELECT)$/i.test(t.tagName);};" +
                        "['contextmenu','copy','cut','selectstart'].forEach(function(ev){" +
                        "document.addEventListener(ev,function(e){if(!ok(e.target))e.preventDefault();},true);" +
                        "});" +
                        "})();",
                        null
                    );
                }
            }
        });

        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onProgressChanged(WebView view, int newProgress) {
                if (true) {
                    progressBar.setProgress(newProgress);
                    progressBar.setVisibility(newProgress < 100 ? View.VISIBLE : View.GONE);
                }
            }

            @Override
            public void onPermissionRequest(final PermissionRequest request) {
                if (false) {
                    runOnUiThread(() -> request.grant(request.getResources()));
                } else {
                    request.deny();
                }
            }

            @Override
            public void onGeolocationPermissionsShowPrompt(String origin, GeolocationPermissions.Callback callback) {
                callback.invoke(origin, false, false);
            }

            @Override
            public boolean onShowFileChooser(WebView wv, ValueCallback<Uri[]> cb, FileChooserParams params) {
                if (filePathCallback != null) filePathCallback.onReceiveValue(null);
                filePathCallback = cb;
                try {
                    fileChooserLauncher.launch(params.createIntent());
                } catch (Exception e) {
                    filePathCallback = null;
                    return false;
                }
                return true;
            }
        });

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (!appUnlocked) {
                    finish();
                    return;
                }
                if (webView.canGoBack()) {
                    webView.goBack();
                } else if (false) {
                    long now = System.currentTimeMillis();
                    if (now - lastBackPress < 2000) {
                        finish();
                    } else {
                        lastBackPress = now;
                        Toast.makeText(MainActivity.this, "Press back again to exit", Toast.LENGTH_SHORT).show();
                    }
                } else {
                    finish();
                }
            }
        });

        if (appUnlocked) {
            webView.loadUrl(startUrl);
        }
    }
}
