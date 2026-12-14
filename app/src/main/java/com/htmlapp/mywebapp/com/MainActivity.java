package com.htmlapp.mywebapp.com;

import android.annotation.SuppressLint;
import android.app.DownloadManager;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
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
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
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

public class MainActivity extends AppCompatActivity {

    private WebView webView;
    private SwipeRefreshLayout swipeRefresh;
    private ProgressBar progressBar;
    private ValueCallback<Uri[]> filePathCallback;
    private long lastBackPress = 0L;
    private float touchStartX = 0f;
    private String initialHost = "";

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

    @SuppressLint({"SetJavaScriptEnabled", "ClickableViewAccessibility"})
    @SuppressWarnings("deprecation")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM);
        super.onCreate(savedInstanceState);

        requestWindowFeature(Window.FEATURE_NO_TITLE);
        getWindow().setFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN,
                WindowManager.LayoutParams.FLAG_FULLSCREEN);

        

        String startUrl = "file:///android_asset/www/index.html";
        try {
            Uri parsed = Uri.parse(startUrl);
            if (parsed.getHost() != null) initialHost = parsed.getHost().toLowerCase();
        } catch (Exception ignored) {}

        FrameLayout root = new FrameLayout(this);
        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);

        // Optional Top App Bar
        if (false) {
            LinearLayout bar = new LinearLayout(this);
            bar.setOrientation(LinearLayout.HORIZONTAL);
            bar.setGravity(Gravity.CENTER_VERTICAL);
            bar.setBackgroundColor(Color.parseColor("#e24e26"));
            int pad = (int) (14 * getResources().getDisplayMetrics().density);
            bar.setPadding(pad, pad / 2, pad, pad / 2);

            TextView title = new TextView(this);
            title.setText(getString(R.string.app_name));
            title.setTextColor(Color.WHITE);
            title.setTextSize(17f);
            title.setTypeface(null, Typeface.BOLD);
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            bar.addView(title, tlp);

            if (true) {
                TextView ref = new TextView(this);
                ref.setText("↻");
                ref.setTextColor(Color.WHITE);
                ref.setTextSize(20f);
                ref.setPadding(pad / 2, 0, pad / 2, 0);
                ref.setOnClickListener(v -> { if (webView != null) webView.reload(); });
                bar.addView(ref);
            }
            if (false) {
                TextView sh = new TextView(this);
                sh.setText("↗");
                sh.setTextColor(Color.WHITE);
                sh.setTextSize(18f);
                sh.setPadding(pad / 2, 0, 0, 0);
                sh.setOnClickListener(v -> {
                    Intent share = new Intent(Intent.ACTION_SEND);
                    share.setType("text/plain");
                    share.putExtra(Intent.EXTRA_TEXT, webView != null && webView.getUrl() != null ? webView.getUrl() : startUrl);
                    startActivity(Intent.createChooser(share, "Share"));
                });
                bar.addView(sh);
            }
            column.addView(bar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }

        // Optional Top Loading Bar
        progressBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progressBar.setMax(100);
        progressBar.setVisibility(View.GONE);
        if (true) {
            int h = (int) (3 * getResources().getDisplayMetrics().density);
            column.addView(progressBar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, h));
        }

        webView = new WebView(this);
        if (true) {
            webView.setVerticalScrollBarEnabled(false);
            webView.setHorizontalScrollBarEnabled(false);
        }

        swipeRefresh = new SwipeRefreshLayout(this);
        swipeRefresh.setEnabled(false);
        swipeRefresh.setColorSchemeColors(Color.parseColor("#e24e26"));
        swipeRefresh.setOnRefreshListener(() -> webView.reload());
        swipeRefresh.addView(webView, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        column.addView(swipeRefresh, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        root.addView(column, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // Optional Splash Screen Overlay
        if (false) {
            LinearLayout splash = new LinearLayout(this);
            splash.setOrientation(LinearLayout.VERTICAL);
            splash.setGravity(Gravity.CENTER);
            splash.setBackgroundColor(Color.parseColor("#fdf9f6"));
            if (false) {
                ImageView iv = new ImageView(this);
                iv.setImageResource(R.mipmap.ic_launcher);
                int sz = (int) (88 * getResources().getDisplayMetrics().density);
                splash.addView(iv, new LinearLayout.LayoutParams(sz, sz));
            }
            if (false) {
                TextView tv = new TextView(this);
                tv.setText(getString(R.string.app_name));
                tv.setTextSize(20f);
                tv.setTypeface(null, Typeface.BOLD);
                tv.setTextColor(Color.parseColor("#e24e26"));
                int top = (int) (14 * getResources().getDisplayMetrics().density);
                tv.setPadding(0, top, 0, 0);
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
        s.setAllowFileAccess(true);
        s.setAllowContentAccess(true);
        s.setAllowFileAccessFromFileURLs(true);
        s.setAllowUniversalAccessFromFileURLs(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setBuiltInZoomControls(false);
        s.setDisplayZoomControls(false);
        s.setSupportZoom(false);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        s.setCacheMode(WebSettings.LOAD_DEFAULT);

        if (false) {
            final int edgePx = (int) (36 * getResources().getDisplayMetrics().density);
            final int minSwipe = (int) (80 * getResources().getDisplayMetrics().density);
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
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest req) {
                String url = req.getUrl().toString();
                if (url.startsWith("file://")) return false;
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
            public void onPageFinished(WebView view, String url) {
                swipeRefresh.setRefreshing(false);
                progressBar.setVisibility(View.GONE);
            }

            @Override
            public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                swipeRefresh.setRefreshing(false);
                if (true && request.isForMainFrame()) {
                    view.loadDataWithBaseURL(null, "<!DOCTYPE html><html><head><meta name='viewport' content='width=device-width,initial-scale=1'><style>body{font-family:sans-serif;display:flex;flex-direction:column;align-items:center;justify-content:center;min-height:100vh;margin:0;background:#FDF9F6;color:#1E1A18;text-align:center;padding:24px;}h2{margin:0 0 8px;}p{color:#6B625D;margin:0 0 20px;font-size:14px;}button{background:#e24e26;color:#fff;border:0;padding:12px 28px;border-radius:999px;font-size:15px;font-weight:600;}</style></head><body><h2>No Internet Connection</h2><p>Please check your connection and try again.</p><button onclick='location.reload()'>Retry</button></body></html>", "text/html", "UTF-8", null);
                }
            }
        });

        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onProgressChanged(WebView view, int newProgress) {
                if (!true) return;
                progressBar.setProgress(newProgress);
                progressBar.setVisibility(newProgress < 100 ? View.VISIBLE : View.GONE);
            }

            @Override
            public boolean onShowFileChooser(WebView wv, ValueCallback<Uri[]> cb, FileChooserParams params) {
                if (filePathCallback != null) filePathCallback.onReceiveValue(null);
                filePathCallback = cb;
                try {
                    fileChooserLauncher.launch(params.createIntent());
                } catch (ActivityNotFoundException e) {
                    filePathCallback = null;
                    return false;
                }
                return true;
            }

            @Override
            public void onGeolocationPermissionsShowPrompt(String origin, GeolocationPermissions.Callback cb) {
                cb.invoke(origin, false, false);
            }

            @Override
            public void onPermissionRequest(PermissionRequest request) {
                if (false) request.grant(request.getResources());
                else request.deny();
            }
        });

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (webView != null && webView.canGoBack()) {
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

        webView.loadUrl(startUrl);
    }
}
