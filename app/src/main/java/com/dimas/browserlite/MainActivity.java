package com.dimas.browserlite;

import android.app.Activity;
import android.app.DownloadManager;
import android.app.Notification;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.pm.ActivityInfo;
import android.content.pm.ShortcutInfo;
import android.content.pm.ShortcutManager;
import android.database.Cursor;
import android.graphics.BitmapFactory;
import android.graphics.drawable.Icon;
import android.net.Uri;
import android.print.PrintAttributes;
import android.print.PrintDocumentAdapter;
import android.print.PrintManager;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.MotionEvent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.text.InputType;
import android.util.Base64;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.webkit.CookieManager;
import android.webkit.GeolocationPermissions;
import android.webkit.PermissionRequest;
import android.webkit.SslErrorHandler;
import android.net.http.SslError;
import android.webkit.WebResourceError;
import android.webkit.DownloadListener;
import android.webkit.URLUtil;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import androidx.webkit.ProxyConfig;
import androidx.webkit.ProxyController;
import androidx.webkit.WebViewCompat;
import androidx.webkit.WebViewFeature;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {
    private static final int BLUE = Color.rgb(37, 99, 235);
    private static final String HOME_URL = "https://dimas.browser/home";
    private static final String DESKTOP_UA = "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36";
    private static final Set<String> AD_HOSTS = new HashSet<>(Arrays.asList(
            "doubleclick.net", "googlesyndication.com", "googleadservices.com", "adservice.google.com",
            "pagead2.googlesyndication.com", "ads.yahoo.com", "amazon-adsystem.com", "adnxs.com",
            "criteo.com", "taboola.com", "outbrain.com", "scorecardresearch.com", "quantserve.com",
            "hotjar.com", "fullstory.com", "mixpanel.com", "segment.io", "amplitude.com",
            "connect.facebook.net", "ads.twitter.com", "analytics.twitter.com", "bat.bing.com",
            "mc.yandex.ru", "ads.tiktok.com", "analytics.tiktok.com", "snap.licdn.com"
    ));

    private SharedPreferences prefs;
    private FrameLayout rootView;
    private FrameLayout webContainer;
    private FrameLayout overlay;
    private LinearLayout addressBar;
    private String homeLogoDataUri;
    private boolean homeLogoForDark;
    private String wallpaperCache;
    private long wallpaperCacheStamp = -1;
    private ProgressBar progressBar;
    private ImageButton backButton;
    private ImageButton forwardButton;
    private ImageButton refreshButton;
    private ImageButton homeButton;
    private ImageButton menuButton;
    private FrameLayout tabWrapView;
    private boolean loading;
    private ImageView faviconView;
    private TextView addressText;
    private TextView tabCountText;
    private final List<BrowserTab> tabs = new ArrayList<>();
    private int currentTab = -1;
    private ValueCallback<Uri[]> fileCallback;
    private String proxyStatus = "Proksi mati";
    private boolean darkTheme = true;
    private LinearLayout toolbarView;
    private View customView;
    private WebChromeClient.CustomViewCallback customViewCallback;
    private final List<String> closedTabUrls = new ArrayList<>();
    private PermissionRequest pendingPermission;
    private GeolocationPermissions.Callback pendingGeoCallback;
    private String pendingGeoOrigin;
    private int pendingImportKind;

    private static class BrowserTab {
        WebView web;
        String title = "Beranda";
        String url = HOME_URL;
        Bitmap favicon;
        String errorUrl;
        String errorMessage;
        int blockedCount;
        boolean incognito;
        boolean locked;
        String group = "";
        final List<String> mediaUrls = new ArrayList<>();
    }

    private static class LinkItem {
        String title;
        String url;
        long time;
        String folder = "Umum";
        LinkItem(String title, String url, long time) { this.title = title; this.url = url; this.time = time; }
        LinkItem(String title, String url, long time, String folder) { this.title = title; this.url = url; this.time = time; this.folder = folder == null || folder.isEmpty() ? "Umum" : folder; }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences("browser", MODE_PRIVATE);
        darkTheme = resolveDarkTheme();
        applyWindowTheme();
        buildUi();
        applyOrientation();
        applyProxyFromPrefs(false);

        String incoming = getIntent() != null && getIntent().getData() != null ? getIntent().getDataString() : null;
        if (incoming != null && (incoming.startsWith("http://") || incoming.startsWith("https://"))) {
            addTab(incoming, true);
        } else {
            restoreTabs();
        }
        if (tabs.isEmpty()) addTab(HOME_URL, true);
        updateChrome();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        if (intent != null && intent.getData() != null) {
            String url = intent.getDataString();
            if (url != null && (url.startsWith("http://") || url.startsWith("https://"))) addTab(url, true);
        }
    }

    private String themeMode() {
        String mode = prefs == null ? "dark" : prefs.getString("theme_mode", "dark");
        return "light".equals(mode) || "system".equals(mode) || "amoled".equals(mode) || "blue".equals(mode) ? mode : "dark";
    }

    private boolean resolveDarkTheme() {
        String mode = themeMode();
        if ("light".equals(mode)) return false;
        if ("system".equals(mode)) {
            int night = getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
            return night != Configuration.UI_MODE_NIGHT_NO;
        }
        return true;
    }

    private String themeModeLabel() {
        String mode = themeMode();
        return "light".equals(mode) ? "Terang" : "system".equals(mode) ? "Ikuti Sistem" : "amoled".equals(mode) ? "Hitam AMOLED" : "blue".equals(mode) ? "Biru Malam" : "Gelap";
    }

    private int bgColor() { return !darkTheme ? Color.WHITE : "blue".equals(themeMode()) ? Color.rgb(3, 10, 24) : Color.BLACK; }
    private int surfaceColor() { return !darkTheme ? Color.WHITE : "blue".equals(themeMode()) ? Color.rgb(6, 18, 38) : Color.rgb(3, 6, 11); }
    private int cardColor() { return !darkTheme ? Color.rgb(248, 250, 252) : "blue".equals(themeMode()) ? Color.rgb(9, 25, 50) : Color.rgb(5, 8, 13); }
    private int elevatedColor() { return !darkTheme ? Color.WHITE : "blue".equals(themeMode()) ? Color.rgb(8, 22, 45) : Color.rgb(7, 11, 18); }
    private int borderColor() { return darkTheme ? Color.rgb(27, 42, 66) : Color.rgb(220, 230, 242); }
    private int primaryTextColor() { return darkTheme ? Color.WHITE : Color.rgb(15, 23, 42); }
    private int secondaryTextColor() { return darkTheme ? Color.rgb(203, 213, 225) : Color.rgb(51, 65, 85); }
    private int mutedColor() { return darkTheme ? Color.rgb(148, 163, 184) : Color.rgb(100, 116, 139); }
    private int accentColor() {
        String a = prefs == null ? "blue" : prefs.getString("accent", "blue");
        if ("cyan".equals(a)) return Color.rgb(6, 182, 212);
        if ("violet".equals(a)) return Color.rgb(124, 58, 237);
        if ("green".equals(a)) return Color.rgb(22, 163, 74);
        return darkTheme ? Color.rgb(56, 189, 248) : BLUE;
    }
    private String accentLabel() { String a=prefs.getString("accent","blue"); return "cyan".equals(a)?"Sian":"violet".equals(a)?"Ungu":"green".equals(a)?"Hijau":"Biru"; }
    private int selectedCardColor() { return darkTheme ? Color.rgb(10, 25, 52) : Color.rgb(239, 246, 255); }
    private int handleColor() { return darkTheme ? Color.rgb(42, 60, 88) : Color.rgb(203, 213, 225); }
    private String hex(int color) { return String.format(Locale.ROOT, "#%06X", color & 0xFFFFFF); }

    private void applyWindowTheme() {
        getWindow().setStatusBarColor(bgColor());
        getWindow().setNavigationBarColor(bgColor());
        int flags = getWindow().getDecorView().getSystemUiVisibility();
        if (darkTheme) {
            flags &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            if (Build.VERSION.SDK_INT >= 27) flags &= ~View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        } else {
            flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            if (Build.VERSION.SDK_INT >= 27) flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        }
        getWindow().getDecorView().setSystemUiVisibility(flags);
    }

    private void setThemeMode(String mode) {
        prefs.edit().putString("theme_mode", mode).apply();
        darkTheme = resolveDarkTheme();
        rebuildUiPreservingTabs();
        showThemeSettings();
    }

    private void rebuildUiPreservingTabs() {
        int selected = tabs.isEmpty() ? -1 : Math.max(0, Math.min(currentTab, tabs.size() - 1));
        for (BrowserTab tab : tabs) {
            ViewGroup parent = (ViewGroup) tab.web.getParent();
            if (parent != null) parent.removeView(tab.web);
            tab.web.setBackgroundColor(bgColor());
        }
        applyWindowTheme();
        buildUi();
        for (int i = 0; i < tabs.size(); i++) {
            BrowserTab tab = tabs.get(i);
            webContainer.addView(tab.web, new FrameLayout.LayoutParams(-1, -1));
            tab.web.setVisibility(i == selected ? View.VISIBLE : View.GONE);
            if (isHome(tab.url)) {
                tab.web.loadDataWithBaseURL(HOME_URL, homeHtml(), "text/html", "utf-8", HOME_URL);
            } else if (tab.errorUrl != null && tab.errorUrl.equals(tab.url) && tab.errorMessage != null) {
                showErrorPage(tab, tab.errorUrl, tab.errorMessage);
            }
        }
        currentTab = selected;
        if (tabs.isEmpty()) addTab(HOME_URL, true);
        else selectTab(selected);
        if (rootView != null) { rootView.setVisibility(View.VISIBLE); rootView.requestLayout(); rootView.invalidate(); }
        updateChrome();
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        if ("system".equals(themeMode())) {
            boolean resolved = resolveDarkTheme();
            if (resolved != darkTheme) {
                boolean settingsOpen = overlay != null && overlay.getVisibility() == View.VISIBLE;
                darkTheme = resolved;
                rebuildUiPreservingTabs();
                if (settingsOpen) showSettings();
            }
        }
    }

    private android.graphics.drawable.Drawable toolbarBackground() {
        android.graphics.drawable.GradientDrawable bar = new android.graphics.drawable.GradientDrawable();
        bar.setColor(bgColor());
        android.graphics.drawable.GradientDrawable line = new android.graphics.drawable.GradientDrawable();
        line.setColor(darkTheme ? Color.rgb(38, 38, 42) : Color.rgb(226, 232, 240));
        android.graphics.drawable.LayerDrawable layers = new android.graphics.drawable.LayerDrawable(
                new android.graphics.drawable.Drawable[]{bar, line});
        layers.setLayerHeight(1, Math.max(1, dp(1) / 2));
        layers.setLayerGravity(1, Gravity.TOP);
        return layers;
    }

    private void buildUi() {
        FrameLayout root = new FrameLayout(this);
        rootView = root;
        root.setVisibility(View.VISIBLE);
        root.setBackgroundColor(bgColor());
        LinearLayout main = new LinearLayout(this);
        main.setOrientation(LinearLayout.VERTICAL);
        main.setBackgroundColor(bgColor());
        root.addView(main, new FrameLayout.LayoutParams(-1, -1));
        webContainer = new FrameLayout(this);
        webContainer.setBackgroundColor(bgColor());

        progressBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progressBar.setMax(100);
        progressBar.setProgressDrawable(getDrawable(android.R.drawable.progress_horizontal));
        progressBar.setProgressTintList(android.content.res.ColorStateList.valueOf(accentColor()));
        progressBar.setVisibility(View.GONE);

        // Satu bar ramping nempel bawah ala peramban ringan: kembali, maju, alamat, tab, menu.
        LinearLayout bottom = new LinearLayout(this);
        toolbarView = bottom;
        bottom.setOrientation(LinearLayout.HORIZONTAL);
        bottom.setGravity(Gravity.CENTER_VERTICAL);
        bottom.setPadding(dp(2), dp(3), dp(2), dp(3));
        bottom.setBackground(toolbarBackground());
        bottom.setElevation(dp(10));
        bottom.setVisibility(prefs.getBoolean("fullscreen", false) ? View.GONE : View.VISIBLE);

        backButton = iconButton(R.drawable.ic_back_line, "Kembali");
        backButton.setOnClickListener(v -> { if (currentWeb() != null && currentWeb().canGoBack()) currentWeb().goBack(); });
        bottom.addView(backButton, new LinearLayout.LayoutParams(dp(44), dp(48)));
        forwardButton = iconButton(R.drawable.ic_forward_line, "Maju");
        forwardButton.setOnClickListener(v -> { if (currentWeb() != null && currentWeb().canGoForward()) currentWeb().goForward(); });
        bottom.addView(forwardButton, new LinearLayout.LayoutParams(dp(44), dp(48)));

        homeButton = iconButton(R.drawable.ic_home, "Beranda");
        homeButton.setColorFilter(accentColor());
        homeButton.setOnClickListener(v -> { BrowserTab t = currentTabObj(); if (t != null) loadUrl(t, HOME_URL); });
        bottom.addView(homeButton, new LinearLayout.LayoutParams(0, dp(50), 1f));

        LinearLayout address = new LinearLayout(this);
        addressBar = address;
        address.setOrientation(LinearLayout.HORIZONTAL);
        address.setGravity(Gravity.CENTER_VERTICAL);
        address.setPadding(dp(13), 0, dp(4), 0);
        address.setBackground(round(surfaceColor(), 999, borderColor(), 1));
        address.setContentDescription("Alamat atau pencarian");
        faviconView = new ImageView(this);
        faviconView.setImageResource(R.drawable.ic_home);
        faviconView.setColorFilter(accentColor());
        address.addView(faviconView, new LinearLayout.LayoutParams(dp(19), dp(19)));
        addressText = text("Beranda", 14, secondaryTextColor(), false);
        addressText.setSingleLine(true);
        addressText.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams at = new LinearLayout.LayoutParams(0, -2, 1f);
        at.leftMargin = dp(9);
        address.addView(addressText, at);
        refreshButton = iconButton(R.drawable.ic_refresh, "Muat ulang");
        refreshButton.setColorFilter(secondaryTextColor());
        refreshButton.setOnClickListener(v -> { if (currentWeb() != null) { if (loading) currentWeb().stopLoading(); else currentWeb().reload(); } });
        address.addView(refreshButton, new LinearLayout.LayoutParams(dp(38), dp(42)));
        address.setOnClickListener(v -> {
            BrowserTab t = currentTabObj();
            if (t != null && isHome(t.url)) loadUrl(t, HOME_URL);
            else showAddressEditor();
        });
        address.setOnLongClickListener(v -> { showAddressEditor(); return true; });
        // Geser pill alamat untuk pindah tab.
        final float[] downX = {0};
        address.setOnTouchListener((v, e) -> {
            if (e.getAction() == MotionEvent.ACTION_DOWN) downX[0] = e.getX();
            if (e.getAction() == MotionEvent.ACTION_UP && Math.abs(e.getX() - downX[0]) > dp(70)) {
                int next = currentTab + (e.getX() < downX[0] ? 1 : -1);
                if (next >= 0 && next < tabs.size()) selectTab(next);
                return true;
            }
            return false;
        });
        bottom.addView(address, new LinearLayout.LayoutParams(0, dp(46), 1f));

        FrameLayout tabWrap = new FrameLayout(this);
        tabWrapView = tabWrap;
        ImageButton tabButton = iconButton(R.drawable.ic_tab_square, "Tab");
        tabButton.setOnClickListener(v -> showTabs());
        tabButton.setOnLongClickListener(v -> { addTab(HOME_URL, true); return true; });
        tabWrap.addView(tabButton, new FrameLayout.LayoutParams(-1, dp(48)));
        tabCountText = text("1", 11, primaryTextColor(), true);
        tabCountText.setGravity(Gravity.CENTER);
        FrameLayout.LayoutParams cp = new FrameLayout.LayoutParams(-1, dp(48), Gravity.CENTER);
        tabWrap.addView(tabCountText, cp);
        bottom.addView(tabWrap, new LinearLayout.LayoutParams(dp(48), dp(48)));

        ImageButton menu = iconButton(R.drawable.ic_menu, "Menu");
        menuButton = menu;
        menu.setOnClickListener(v -> showMenu());
        bottom.addView(menu, new LinearLayout.LayoutParams(dp(44), dp(48)));

        boolean toolbarTop = prefs.getBoolean("toolbar_top", false);
        if (toolbarTop) {
            main.addView(bottom, new LinearLayout.LayoutParams(-1, -2));
            main.addView(progressBar, new LinearLayout.LayoutParams(-1, dp(2)));
            main.addView(webContainer, new LinearLayout.LayoutParams(-1, 0, 1f));
        } else {
            main.addView(webContainer, new LinearLayout.LayoutParams(-1, 0, 1f));
            main.addView(progressBar, new LinearLayout.LayoutParams(-1, dp(2)));
            main.addView(bottom, new LinearLayout.LayoutParams(-1, -2));
        }
        overlay = new FrameLayout(this);
        overlay.setVisibility(View.GONE);
        root.addView(overlay, new FrameLayout.LayoutParams(-1, -1));
        setContentView(root);
    }

    private BrowserTab addTab(String url, boolean select) { return addTab(url, select, false); }
    private BrowserTab addTab(String url, boolean select, boolean incognito) {
        BrowserTab tab = new BrowserTab();
        tab.incognito = incognito;
        tab.url = url;
        tab.web = createWebView(tab);
        tabs.add(tab);
        webContainer.addView(tab.web, new FrameLayout.LayoutParams(-1, -1));
        loadUrl(tab, url);
        if (select) selectTab(tabs.size() - 1); else tab.web.setVisibility(View.GONE);
        saveTabs();
        updateChrome();
        return tab;
    }

    private WebView createWebView(BrowserTab tab) {
        WebView web = new WebView(this);
        web.setBackgroundColor(bgColor());
        if (tab.incognito && WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
            try { WebViewCompat.setProfile(web, "penyamaran"); } catch (Exception ignored) {}
        }
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(prefs.getBoolean("javascript", true));
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setLoadsImagesAutomatically(!prefs.getBoolean("no_images", false) && !prefs.getBoolean("data_saver", false));
        s.setBuiltInZoomControls(true);
        s.setDisplayZoomControls(false);
        s.setSupportZoom(true);
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        s.setTextZoom(prefs.getInt("text_zoom", 100));
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(true);
        s.setJavaScriptCanOpenWindowsAutomatically(!prefs.getBoolean("block_popups", true));
        s.setSupportMultipleWindows(true);
        if (Build.VERSION.SDK_INT >= 26) s.setSafeBrowsingEnabled(true);
        applyUserAgent(web);
        CookieManager.getInstance().setAcceptCookie(prefs.getBoolean("accept_cookies", true));
        CookieManager.getInstance().setAcceptThirdPartyCookies(web, prefs.getBoolean("third_party_cookies", false));

        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                String url = request.getUrl().toString();
                if (handleSpecialUrl(url)) return true;
                if (prefs.getBoolean("https_only", false) && url.startsWith("http://")) { view.loadUrl("https://" + url.substring(7)); return true; }
                if (url.startsWith("http://") || url.startsWith("https://") || url.startsWith("about:") || url.startsWith("data:")) return false;
                try {
                    Intent intent;
                    if (url.startsWith("intent:")) intent = Intent.parseUri(url, Intent.URI_INTENT_SCHEME);
                    else intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
                    intent.addCategory(Intent.CATEGORY_BROWSABLE);
                    startActivity(intent);
                } catch (Exception e) {
                    toast("Tidak ada aplikasi untuk tautan ini");
                }
                return true;
            }

            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                if (prefs.getBoolean("adblock", true) && !siteFlag(tab.url, "adblock_off") && isAdHost(request.getUrl().getHost()) && !isAdWhitelisted(tab.url)) {
                    tab.blockedCount++;
                    return new WebResourceResponse("text/plain", "utf-8", new ByteArrayInputStream(new byte[0]));
                }
                return super.shouldInterceptRequest(view, request);
            }

            @Override
            public void onPageStarted(WebView view, String url, Bitmap favicon) {
                tab.url = url;
                tab.mediaUrls.clear();
                applySiteSettings(tab, url);
                if (isHome(url)) tab.title = "Beranda";
                if (tab == currentTabObj()) updateChrome();
            }

            @Override
            public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                if (request.isForMainFrame()) {
                    String failed = request.getUrl().toString();
                    tab.errorUrl = failed;
                    tab.errorMessage = "Halaman tidak bisa dimuat. Periksa koneksi lalu coba lagi.";
                    if (!isHome(failed) && !failed.startsWith("data:")) showErrorPage(tab, failed, "Halaman tidak bisa dimuat. Periksa koneksi lalu coba lagi.");
                }
            }

            @Override
            public void onReceivedSslError(WebView view, SslErrorHandler handler, SslError error) {
                handler.cancel();
                String failed = error.getUrl();
                tab.errorUrl = failed;
                tab.errorMessage = "Sertifikat keamanan situs tidak valid, jadi halaman diblokir demi keamanan.";
                showErrorPage(tab, failed, tab.errorMessage);
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                tab.url = url;
                String title = view.getTitle();
                if (title != null && !title.trim().isEmpty() && !isHome(url)) tab.title = title;
                if (isHome(url)) tab.title = "Beranda";
                if (!tab.incognito && !isHome(url) && !url.equals(tab.errorUrl) && (url.startsWith("http://") || url.startsWith("https://"))) addHistory(tab.title, url);
                injectPageTools(tab);
                saveTabs();
                if (tab == currentTabObj()) updateChrome();
            }
        });

        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onProgressChanged(WebView view, int progress) {
                if (tab != currentTabObj()) return;
                progressBar.setProgress(progress);
                loading = progress < 100;
                progressBar.setVisibility(loading ? View.VISIBLE : View.GONE);
                if (refreshButton != null) {
                    refreshButton.setImageResource(loading ? R.drawable.ic_close : R.drawable.ic_refresh);
                    refreshButton.setContentDescription(loading ? "Berhenti memuat" : "Muat ulang");
                }
            }

            @Override
            public void onReceivedTitle(WebView view, String title) {
                if (title != null && !title.trim().isEmpty() && !isHome(tab.url)) tab.title = title;
                if (tab == currentTabObj()) updateChrome();
            }

            @Override
            public void onReceivedIcon(WebView view, Bitmap icon) {
                tab.favicon = icon;
                if (tab == currentTabObj()) updateChrome();
            }

            @Override
            public boolean onCreateWindow(WebView view, boolean isDialog, boolean isUserGesture, android.os.Message resultMsg) {
                if (!isUserGesture) return false;
                BrowserTab newTab = addTab(HOME_URL, true);
                WebView.WebViewTransport transport = (WebView.WebViewTransport) resultMsg.obj;
                transport.setWebView(newTab.web);
                resultMsg.sendToTarget();
                return true;
            }

            @Override
            public void onPermissionRequest(PermissionRequest request) {
                String host = request.getOrigin() == null ? "" : request.getOrigin().getHost();
                if (host != null && prefs.getStringSet("site_permissions", new HashSet<>()).contains(host)) request.grant(request.getResources());
                else { pendingPermission = request; showPermissionPrompt(host == null ? "Situs ini" : host, false); }
            }
            @Override public void onShowCustomView(View view, CustomViewCallback callback) {
                customView = view; customViewCallback = callback;
                rootView.addView(view, new FrameLayout.LayoutParams(-1, -1));
                if (toolbarView != null) toolbarView.setVisibility(View.GONE);
            }
            @Override public void onHideCustomView() {
                if (customView != null) rootView.removeView(customView);
                customView = null;
                if (toolbarView != null && !prefs.getBoolean("fullscreen", false)) toolbarView.setVisibility(View.VISIBLE);
                if (customViewCallback != null) customViewCallback.onCustomViewHidden();
                customViewCallback = null;
            }

            @Override
            public void onGeolocationPermissionsShowPrompt(String origin, GeolocationPermissions.Callback callback) {
                String host = Uri.parse(origin).getHost();
                if (host != null && prefs.getStringSet("site_permissions", new HashSet<>()).contains(host)) callback.invoke(origin, true, false);
                else { pendingGeoCallback = callback; pendingGeoOrigin = origin; showPermissionPrompt(host == null ? "Situs ini" : host, true); }
            }

            @Override
            public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback, FileChooserParams params) {
                if (fileCallback != null) fileCallback.onReceiveValue(null);
                fileCallback = callback;
                try {
                    startActivityForResult(params.createIntent(), 42);
                    return true;
                } catch (Exception e) {
                    fileCallback = null;
                    return false;
                }
            }
        });

        web.setDownloadListener((url, userAgent, contentDisposition, mimeType, contentLength) -> startDownload(url, userAgent, contentDisposition, mimeType, contentLength));
        web.setOnLongClickListener(v -> {
            WebView.HitTestResult hit = web.getHitTestResult();
            if (hit != null && hit.getExtra() != null && (hit.getType() == WebView.HitTestResult.SRC_ANCHOR_TYPE || hit.getType() == WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE || hit.getType() == WebView.HitTestResult.IMAGE_TYPE)) {
                showLinkActions(hit.getExtra(), hit.getType() != WebView.HitTestResult.SRC_ANCHOR_TYPE);
                return true;
            }
            return false;
        });
        return web;
    }

    private void applyUserAgent(WebView web) { applyUserAgent(web, null); }
    private void applyUserAgent(WebView web, String pageUrl) {
        String ua = prefs.getString("user_agent", "default");
        if (pageUrl != null && siteFlag(pageUrl, "desktop")) ua = "desktop";
        else if (prefs.getBoolean("desktop", false)) ua = "desktop";
        if ("desktop".equals(ua)) web.getSettings().setUserAgentString(DESKTOP_UA);
        else if ("android".equals(ua)) web.getSettings().setUserAgentString("Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36");
        else if ("iphone".equals(ua)) web.getSettings().setUserAgentString("Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.0 Mobile/15E148 Safari/604.1");
        else if ("custom".equals(ua) && !prefs.getString("user_agent_custom", "").isEmpty()) web.getSettings().setUserAgentString(prefs.getString("user_agent_custom", ""));
        else web.getSettings().setUserAgentString(WebSettings.getDefaultUserAgent(this));
    }
    private String userAgentLabel() { String u=prefs.getString("user_agent","default"); return "desktop".equals(u)?"Komputer":"android".equals(u)?"Android":"iphone".equals(u)?"iPhone":"custom".equals(u)?"Khusus":"Bawaan"; }

    private boolean isAdHost(String host) {
        if (host == null) return false;
        String h = host.toLowerCase(Locale.ROOT);
        for (String ad : AD_HOSTS) if (h.equals(ad) || h.endsWith("." + ad)) return true;
        for (String custom : prefs.getStringSet("ad_custom_hosts", new HashSet<>())) if (h.equals(custom) || h.endsWith("." + custom)) return true;
        return h.startsWith("ads.") || h.startsWith("ad.") || h.contains(".ads.") || h.startsWith("tracker.") || h.startsWith("analytics.");
    }

    private void loadUrl(BrowserTab tab, String url) {
        if (handleSpecialUrl(url)) return;
        if (isHome(url) && !prefs.getString("homepage_url", "").isEmpty()) url = normalizeInput(prefs.getString("homepage_url", ""));
        if (prefs.getBoolean("strip_tracking", true)) url = stripTrackingParams(url);
        if (prefs.getBoolean("https_only", false) && url.startsWith("http://")) url = "https://" + url.substring(7);
        tab.url = url;
        if (prefs.getBoolean("proxy_enabled", false) && !WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE) && !isHome(url)) {
            tab.errorUrl = url; tab.errorMessage = "Proksi aktif tetapi tidak didukung perangkat ini. Halaman tidak dibuka langsung demi keamanan.";
            showErrorPage(tab, url, tab.errorMessage); updateChrome(); return;
        }
        tab.errorUrl = null;
        tab.errorMessage = null;
        if (isHome(url)) {
            tab.title = "Beranda";
            tab.favicon = null;
            tab.web.loadDataWithBaseURL(HOME_URL, homeHtml(), "text/html", "utf-8", HOME_URL);
        } else {
            tab.web.loadUrl(url);
        }
        if (tab == currentTabObj()) updateChrome();
    }

    private String homeLogoHtml() {
        if (homeLogoDataUri == null || homeLogoForDark != darkTheme) {
            homeLogoForDark = darkTheme;
            try (InputStream in = getAssets().open(darkTheme ? "mid-browser-logo-mark.png" : "mid-browser-logo-mark-light.png")) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buffer = new byte[8192];
                int read;
                while ((read = in.read(buffer)) != -1) out.write(buffer, 0, read);
                homeLogoDataUri = "data:image/png;base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP);
            } catch (Exception ignored) {
                homeLogoDataUri = "";
            }
        }
        if (homeLogoDataUri.isEmpty()) return "<div class='logoText'>M</div>";
        return "<img class='logo' src='" + homeLogoDataUri + "' alt='Logo Mid Browser'>";
    }

    private String homeHtml() {
        // Beranda persis referensi pilihan DIMAS: hitam pekat, logo M kecil di tengah atas,
        // pill pencarian tipis, pintasan lingkaran berwarna, ruang kosong besar di bawah.
        String bg = hex(bgColor());
        String text = hex(primaryTextColor());
        String accent = hex(accentColor());
        String circle = darkTheme ? "#1B1B1E" : "#F8FAFC";
        String circleBorder = darkTheme ? "#2A2A2E" : "#E2E8F0";
        String formBg = darkTheme ? "#05070A" : "#FFFFFF";
        String formBorder = darkTheme ? "#2E4A6B" : "#BFDBFE";
        String placeholder = darkTheme ? "#9AA0A6" : "#64748B";
        String logoBg = "transparent";
        String wallpaper = wallpaperDataUri();
        String bodyBg = wallpaper.isEmpty() ? bg : "linear-gradient(rgba(0,0,0,.45),rgba(0,0,0,.62)),url(" + wallpaper + ") center/cover fixed";
        String mic = "<svg viewBox='0 0 24 24' class='tool'><path fill='" + (darkTheme ? "#E8EAED" : "#334155") + "' d='M12 15a3 3 0 0 0 3-3V6a3 3 0 1 0-6 0v6a3 3 0 0 0 3 3zm5-3a5 5 0 0 1-10 0H5a7 7 0 0 0 6 6.92V21h2v-2.08A7 7 0 0 0 19 12h-2z'/></svg>";
        String lens = "<svg viewBox='0 0 24 24' class='tool'><path fill='#4285F4' d='M12 8.5A3.5 3.5 0 1 0 12 15.5 3.5 3.5 0 0 0 12 8.5z'/><path fill='#EA4335' d='M4.5 8.2A9 9 0 0 1 12 3v3.2A5.8 5.8 0 0 0 7.3 9.6z'/><path fill='#FBBC04' d='M19.5 8.2A9 9 0 0 1 21 12h-3.2a5.8 5.8 0 0 0-1.1-3.4z'/><path fill='#34A853' d='M12 21a9 9 0 0 1-7.5-4.2l2.8-1.6A5.8 5.8 0 0 0 12 17.8z'/><circle cx='19.6' cy='17.6' r='1.7' fill='#34A853'/></svg>";
        String search = "<svg viewBox='0 0 24 24' class='mag'><path fill='#2F8CFF' d='M15.5 14h-.79l-.28-.27a6.5 6.5 0 1 0-.7.7l.27.28v.79l5 4.99L20.49 19l-4.99-5zm-6 0A4.5 4.5 0 1 1 14 9.5 4.5 4.5 0 0 1 9.5 14z'/></svg>";
        return "<!doctype html><html lang='id'><head><meta name='viewport' content='width=device-width,initial-scale=1'>"
                + "<style>*{box-sizing:border-box}html,body{height:100%}body{margin:0;background:" + bodyBg + ";color:" + text + ";font-family:sans-serif;padding:11vh 16px 48px;-webkit-tap-highlight-color:transparent}"
                + ".logoWrap{width:104px;height:104px;margin:0 auto 34px;display:flex;align-items:center;justify-content:center;background:" + logoBg + ";border-radius:26px}"
                + ".logo{display:block;width:92px;height:auto;filter:drop-shadow(0 10px 22px rgba(37,99,235,.35))}"
                + ".logoText{font-size:64px;font-weight:800;font-style:italic;color:" + accent + "}"
                + "form{display:flex;align-items:center;height:54px;background:" + formBg + ";border:1px solid " + formBorder + ";border-radius:999px;padding:0 14px 0 17px;box-shadow:0 0 0 1px rgba(47,140,255,.06),0 8px 24px rgba(0,0,0,.35)}"
                + ".mag{width:21px;height:21px;flex:0 0 21px;margin-right:12px}"
                + "input{flex:1;min-width:0;background:transparent;border:0;color:" + text + ";font-size:15.5px;padding:0;outline:none}input::placeholder{color:" + placeholder + "}"
                + ".tools{display:flex;align-items:center;gap:16px;margin-left:10px}.tools a{display:flex}.tool{width:21px;height:21px}"
                + ".grid{display:flex;flex-wrap:wrap;justify-content:center;margin-top:30px}"
                + ".grid a{width:20%;color:" + text + ";text-decoration:none;text-align:center;font-size:12.5px;line-height:1.25;margin-bottom:26px}"
                + ".ico{width:60px;height:60px;margin:0 auto 8px;border-radius:50%;background:" + circle + ";border:1px solid " + circleBorder + ";display:flex;align-items:center;justify-content:center}"
                + ".ico svg{width:34px;height:34px}.ico .initial{font-size:24px;font-weight:700;color:" + accent + "}"
                + "@media(max-width:360px){.ico{width:54px;height:54px}.ico svg{width:30px;height:30px}.grid a{font-size:11.5px}body{padding:9vh 12px 48px}}"
                + "</style></head><body>"
                + "<div class='logoWrap'>" + homeLogoHtml() + "</div>"
                + "<form action='" + searchAction() + "'>" + search
                + "<input name='" + searchParam() + "' placeholder='Cari atau masukkan alamat' autocomplete='off'>"
                + "<span class='tools'><a href='" + HOME_URL + "suara' aria-label='Pencarian suara'>" + mic + "</a>"
                + "<a href='" + HOME_URL + "lensa' aria-label='Pindai QR'>" + lens + "</a></span></form>"
                + "<div class='grid'>" + homeShortcutsHtml() + "</div>"
                + "</body></html>";
    }

    private String shortcutIconHtml(LinkItem item) {
        String title = item.title == null ? "" : item.title;
        String url = item.url == null ? "" : item.url.toLowerCase(Locale.ROOT);
        if (title.equalsIgnoreCase("Google") || url.contains("google.com") && !url.contains("mail") && !url.contains("maps") && !url.contains("news"))
            return "<svg viewBox='0 0 24 24'><path fill='#4285F4' d='M22.56 12.25c0-.78-.07-1.53-.2-2.25H12v4.26h5.92a5.06 5.06 0 0 1-2.2 3.32v2.77h3.57c2.08-1.92 3.27-4.74 3.27-8.1z'/><path fill='#34A853' d='M12 23c2.97 0 5.46-.98 7.28-2.66l-3.57-2.77c-.98.66-2.23 1.06-3.71 1.06-2.86 0-5.29-1.93-6.16-4.53H2.18v2.84A11 11 0 0 0 12 23z'/><path fill='#FBBC05' d='M5.84 14.1a6.6 6.6 0 0 1 0-4.2V7.06H2.18a11 11 0 0 0 0 9.88l3.66-2.84z'/><path fill='#EA4335' d='M12 5.38c1.62 0 3.06.56 4.21 1.64l3.15-3.15A11 11 0 0 0 2.18 7.06l3.66 2.84C6.71 7.31 9.14 5.38 12 5.38z'/></svg>";
        if (title.equalsIgnoreCase("YouTube") || url.contains("youtube."))
            return "<svg viewBox='0 0 24 24'><rect x='1.5' y='5' width='21' height='14.5' rx='4' fill='#FF0000'/><path fill='#fff' d='M10 8.8v6.9l6-3.45z'/></svg>";
        if (title.equalsIgnoreCase("GitHub") || url.contains("github."))
            return "<svg viewBox='0 0 16 16'><path fill='" + (darkTheme ? "#FFFFFF" : "#111827") + "' d='M8 0C3.58 0 0 3.58 0 8c0 3.54 2.29 6.53 5.47 7.59.4.07.55-.17.55-.38 0-.19-.01-.82-.01-1.49-2.01.37-2.53-.49-2.69-.94-.09-.23-.48-.94-.82-1.13-.28-.15-.68-.52-.01-.53.63-.01 1.08.58 1.23.82.72 1.21 1.87.87 2.33.66.07-.52.28-.87.51-1.07-1.78-.2-3.64-.89-3.64-3.95 0-.87.31-1.59.82-2.15-.08-.2-.36-1.02.08-2.12 0 0 .67-.21 2.2.82.64-.18 1.32-.27 2-.27.68 0 1.36.09 2 .27 1.53-1.04 2.2-.82 2.2-.82.44 1.1.16 1.92.08 2.12.51.56.82 1.27.82 2.15 0 3.07-1.87 3.75-3.65 3.95.29.25.54.73.54 1.48 0 1.07-.01 1.93-.01 2.2 0 .21.15.46.55.38A8.01 8.01 0 0 0 16 8c0-4.42-3.58-8-8-8Z'/></svg>";
        if (title.equalsIgnoreCase("Wikipedia") || url.contains("wikipedia."))
            return "<svg viewBox='0 0 24 24'><text x='12' y='18' text-anchor='middle' font-family='Georgia,serif' font-size='19' fill='" + (darkTheme ? "#FFFFFF" : "#111827") + "'>W</text></svg>";
        if (title.equalsIgnoreCase("Spotify") || url.contains("spotify."))
            return "<svg viewBox='0 0 24 24'><circle cx='12' cy='12' r='11' fill='#1DB954'/><path fill='none' stroke='#fff' stroke-width='1.9' stroke-linecap='round' d='M6.2 9.6c3.9-1.15 8-.85 11.5.95M6.7 12.7c3.25-.95 6.6-.65 9.55.8M7.2 15.6c2.6-.75 5.25-.5 7.6.65'/></svg>";
        if (title.equalsIgnoreCase("Gmail") || url.contains("mail.google."))
            return "<svg viewBox='0 0 24 24'><path fill='#4285F4' d='M2 20h3.5v-9.5L2 8z'/><path fill='#34A853' d='M22 20h-3.5v-9.5L22 8z'/><path fill='#FBBC04' d='M18.5 5.2v5.3L22 8V5.6c0-.9-1-1.4-1.7-.9z'/><path fill='#EA4335' d='M5.5 10.5V5.2L12 10l6.5-4.8v5.3L12 15.3z'/><path fill='#C5221F' d='M2 5.6V8l3.5 2.5V5.2L3.7 4.7C3 4.2 2 4.7 2 5.6z'/></svg>";
        if (title.equalsIgnoreCase("Peta") || url.contains("maps.google."))
            return "<svg viewBox='0 0 24 24'><path fill='#EA4335' d='M12 2a7 7 0 0 0-7 7c0 5.2 7 13 7 13s2.2-2.45 4.05-5.2L12 12.6V2z'/><path fill='#FBBC04' d='M19 9a7 7 0 0 0-7-7v10.6l4.05 4.2C17.9 14.2 19 11.4 19 9z'/><path fill='#34A853' d='M12 22s-2.2-2.45-4.05-5.2L12 12.6z'/><path fill='#4285F4' d='M16.05 16.8C14.2 19.55 12 22 12 22v-9.4z'/><circle cx='12' cy='9' r='2.6' fill='#fff'/></svg>";
        if (title.equalsIgnoreCase("Berita") || url.contains("news.google."))
            return "<svg viewBox='0 0 24 24'><rect x='2.5' y='5' width='16' height='14' rx='1.5' fill='#fff'/><rect x='4.5' y='7' width='7' height='4.5' fill='#4285F4'/><path stroke='#9AA0A6' stroke-width='1.4' stroke-linecap='round' d='M13.5 8h3M13.5 10.5h3M4.5 14h12M4.5 16.8h12'/><path fill='#DADCE0' d='M18.5 8.5h2a1 1 0 0 1 1 1V18a2 2 0 0 1-2 2h-1z'/></svg>";
        String initial = title.isEmpty() ? "•" : title.substring(0, 1).toUpperCase(Locale.ROOT);
        return "<span class='initial'>" + escapeHtml(initial) + "</span>";
    }

    private String shortcut(String icon, String label, String url) {
        return "<a href='" + url + "'><div class='ico'>" + icon + "</div>" + label + "</a>";
    }

    private boolean isHome(String url) { return url != null && url.startsWith(HOME_URL); }

    private BrowserTab currentTabObj() {
        return currentTab >= 0 && currentTab < tabs.size() ? tabs.get(currentTab) : null;
    }

    private WebView currentWeb() {
        BrowserTab t = currentTabObj();
        return t == null ? null : t.web;
    }

    private void selectTab(int index) {
        if (index < 0 || index >= tabs.size()) return;
        currentTab = index;
        for (int i = 0; i < tabs.size(); i++) tabs.get(i).web.setVisibility(i == index ? View.VISIBLE : View.GONE);
        tabs.get(index).web.requestFocus();
        updateChrome();
        saveTabs();
    }

    private void closeTab(int index) {
        if (index < 0 || index >= tabs.size()) return;
        if (tabs.get(index).locked) { toast("Tab terkunci"); return; }
        BrowserTab removed = tabs.remove(index);
        if (!removed.incognito && !isHome(removed.url)) { closedTabUrls.add(0, removed.url); while (closedTabUrls.size() > 10) closedTabUrls.remove(closedTabUrls.size()-1); }
        if (removed.incognito && tabs.stream().noneMatch(t -> t.incognito) && WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
            try { androidx.webkit.ProfileStore.getInstance().deleteProfile("penyamaran"); } catch (Exception ignored) {}
        }
        webContainer.removeView(removed.web);
        removed.web.stopLoading();
        removed.web.destroy();
        if (tabs.isEmpty()) {
            currentTab = -1;
            addTab(HOME_URL, true);
            return;
        }
        if (currentTab >= tabs.size()) currentTab = tabs.size() - 1;
        if (index < currentTab) currentTab--;
        selectTab(Math.max(0, currentTab));
    }

    private void updateChrome() {
        BrowserTab t = currentTabObj();
        if (t == null || addressText == null || faviconView == null || backButton == null || forwardButton == null || tabCountText == null) return;
        String url = t.web.getUrl() != null ? t.web.getUrl() : t.url;
        t.url = url;
        boolean home = isHome(url);
        if (addressBar != null) addressBar.setVisibility(home ? View.GONE : View.VISIBLE);
        if (homeButton != null) homeButton.setVisibility(home ? View.VISIBLE : View.GONE);
        if (home) {
            backButton.setLayoutParams(new LinearLayout.LayoutParams(0, dp(50), 1f));
            forwardButton.setLayoutParams(new LinearLayout.LayoutParams(0, dp(50), 1f));
            if (tabWrapView != null) tabWrapView.setLayoutParams(new LinearLayout.LayoutParams(0, dp(50), 1f));
            if (menuButton != null) menuButton.setLayoutParams(new LinearLayout.LayoutParams(0, dp(50), 1f));
        } else {
            backButton.setLayoutParams(new LinearLayout.LayoutParams(dp(44), dp(48)));
            forwardButton.setLayoutParams(new LinearLayout.LayoutParams(dp(44), dp(48)));
            if (tabWrapView != null) tabWrapView.setLayoutParams(new LinearLayout.LayoutParams(dp(48), dp(48)));
            if (menuButton != null) menuButton.setLayoutParams(new LinearLayout.LayoutParams(dp(44), dp(48)));
        }
        if (isHome(url)) {
            addressText.setText(t.incognito ? "Penyamaran" : "Beranda");
            faviconView.setImageResource(t.incognito ? R.drawable.ic_private : R.drawable.ic_home);
            faviconView.setColorFilter(accentColor());
        } else {
            addressText.setText(displayUrl(url));
            if (t.favicon != null) {
                faviconView.setImageBitmap(t.favicon);
                faviconView.clearColorFilter();
            } else {
                faviconView.setImageResource(url != null && url.startsWith("https://") ? R.drawable.ic_lock : R.drawable.ic_globe);
                faviconView.setColorFilter(accentColor());
            }
        }
        if (t.incognito && !isHome(url)) { faviconView.setImageResource(R.drawable.ic_private); faviconView.setColorFilter(accentColor()); }
        backButton.setAlpha(t.web.canGoBack() ? 1f : 0.35f);
        forwardButton.setAlpha(t.web.canGoForward() ? 1f : 0.35f);
        tabCountText.setText(String.valueOf(tabs.size()));
    }

    private String displayUrl(String url) {
        if (url == null) return "";
        try {
            Uri uri = Uri.parse(url);
            String host = uri.getHost();
            if (host != null) return host + (uri.getPath() != null && !uri.getPath().equals("/") ? uri.getPath() : "");
        } catch (Exception ignored) {}
        return url;
    }

    private String normalizeInput(String input) {
        String q = input == null ? "" : input.trim();
        if (q.isEmpty()) return HOME_URL;
        if (q.startsWith("http://") || q.startsWith("https://")) return q;
        boolean looksDomain = !q.contains(" ") && q.contains(".") && !q.startsWith(".") && !q.endsWith(".");
        if (looksDomain) return "https://" + q;
        try {
            return searchUrl(q);
        } catch (Exception e) {
            return searchUrl(q);
        }
    }

    private void showAddressEditor() {
        BrowserTab t = currentTabObj();
        LinearLayout sheet = sheetBase("Alamat atau pencarian");
        EditText input = inputField("Cari atau masukkan alamat");
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        input.setImeOptions(EditorInfo.IME_ACTION_GO);
        if (t != null && !isHome(t.url)) { input.setText(t.url); input.setSelection(input.getText().length()); }
        sheet.addView(input, matchWrap());
        LinearLayout suggestions = new LinearLayout(this); suggestions.setOrientation(LinearLayout.VERTICAL);
        sheet.addView(suggestions, matchWrapTop(8));
        Runnable updateSuggestions = () -> {
            suggestions.removeAllViews();
            String q = input.getText().toString().toLowerCase(Locale.ROOT).trim();
            if (q.isEmpty()) return;
            java.util.LinkedHashMap<String,LinkItem> found = new java.util.LinkedHashMap<>();
            for (LinkItem i: loadItems("bookmarks")) if ((i.title+" "+i.url).toLowerCase(Locale.ROOT).contains(q)) found.put(i.url,i);
            for (LinkItem i: loadItems("history")) if ((i.title+" "+i.url).toLowerCase(Locale.ROOT).contains(q)) found.put(i.url,i);
            int n=0;
            for (LinkItem i: found.values()) {
                if (n++>=6) break;
                suggestions.addView(menuRow(R.drawable.ic_history, i.title.isEmpty()?displayUrl(i.url):i.title, displayUrl(i.url), v->{closeOverlay(); if(currentTabObj()!=null) loadUrl(currentTabObj(),i.url);}), matchWrapTop(6));
            }
        };
        input.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence c,int a,int b,int d){}public void onTextChanged(CharSequence c,int a,int b,int d){}public void afterTextChanged(Editable e){updateSuggestions.run();}});
        LinearLayout actions = row();
        actions.addView(actionButton("Batal", false, v -> closeOverlay()), weightParams());
        actions.addView(actionButton("Buka", true, v -> { String url=normalizeInput(input.getText().toString()); closeOverlay(); if(currentTabObj()!=null) loadUrl(currentTabObj(),url); }), weightParams());
        sheet.addView(actions, matchWrapTop(12));
        input.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_GO || (event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER)) {
                String url=normalizeInput(input.getText().toString()); closeOverlay(); if(currentTabObj()!=null) loadUrl(currentTabObj(),url); return true;
            } return false;
        });
        showOverlay(sheet, true);
        input.requestFocus();
        input.postDelayed(() -> { InputMethodManager imm=(InputMethodManager)getSystemService(INPUT_METHOD_SERVICE); if(imm!=null) imm.showSoftInput(input,InputMethodManager.SHOW_IMPLICIT); },150);
    }

    private void showMenu() {
        BrowserTab t = currentTabObj();
        boolean bookmarked = t != null && isBookmarked(t.url);
        LinearLayout sheet = sheetBase(t != null && !isHome(t.url) ? t.title : "Menu");
        java.util.List<Object[]> actions = new ArrayList<>();
        actions.add(new Object[]{R.drawable.ic_plus, "Tab Baru", (View.OnClickListener) v -> { closeOverlay(); addTab(HOME_URL, true); }});
        actions.add(new Object[]{R.drawable.ic_private, "Tab Penyamaran", (View.OnClickListener) v -> { closeOverlay(); addTab(HOME_URL, true, true); }});
        actions.add(new Object[]{bookmarked ? R.drawable.ic_bookmark_filled : R.drawable.ic_bookmark, bookmarked ? "Tersimpan" : "Penanda", (View.OnClickListener) v -> { toggleBookmark(); showMenu(); }});
        actions.add(new Object[]{R.drawable.ic_history, "Riwayat", (View.OnClickListener) v -> showLinkList(false)});
        actions.add(new Object[]{R.drawable.ic_download, "Unduhan", (View.OnClickListener) v -> showDownloads()});
        actions.add(new Object[]{R.drawable.ic_search, "Temukan di Halaman", (View.OnClickListener) v -> showFind()});
        actions.add(new Object[]{R.drawable.ic_desktop, "Mode Desktop" + (prefs.getBoolean("desktop", false) ? " •" : ""), (View.OnClickListener) v -> toggleDesktop()});
        actions.add(new Object[]{R.drawable.ic_moon, "Mode Malam" + (prefs.getBoolean("page_night", false) ? " •" : ""), (View.OnClickListener) v -> togglePageNight()});
        actions.add(new Object[]{R.drawable.ic_image, "Tanpa Gambar" + (prefs.getBoolean("no_images", false) ? " •" : ""), (View.OnClickListener) v -> toggleNoImages()});
        actions.add(new Object[]{R.drawable.ic_globe, "Proksi" + (prefs.getBoolean("proxy_enabled", false) ? " •" : ""), (View.OnClickListener) v -> showProxySettings()});
        actions.add(new Object[]{R.drawable.ic_theme, "Tema", (View.OnClickListener) v -> showThemeSettings()});
        actions.add(new Object[]{R.drawable.ic_share, "Bagikan", (View.OnClickListener) v -> { closeOverlay(); shareCurrent(); }});
        actions.add(new Object[]{R.drawable.ic_copy, "Salin Tautan", (View.OnClickListener) v -> { closeOverlay(); copyText(t == null ? "" : t.url, "Tautan disalin"); }});
        actions.add(new Object[]{R.drawable.ic_book, "Mode Baca", (View.OnClickListener) v -> showReader()});
        actions.add(new Object[]{R.drawable.ic_media, "Deteksi Media", (View.OnClickListener) v -> showMediaList()});
        actions.add(new Object[]{R.drawable.ic_save, "Simpan Halaman", (View.OnClickListener) v -> { closeOverlay(); savePageOffline(); }});
        actions.add(new Object[]{R.drawable.ic_pdf, "Simpan PDF", (View.OnClickListener) v -> { closeOverlay(); savePdf(); }});
        actions.add(new Object[]{R.drawable.ic_home, "Tambahkan ke Layar Utama", (View.OnClickListener) v -> { closeOverlay(); addToHomeScreen(); }});
        actions.add(new Object[]{R.drawable.ic_shield, "Pengaturan Situs", (View.OnClickListener) v -> showSiteSettings()});
        actions.add(new Object[]{R.drawable.ic_fullscreen, "Layar Penuh" + (prefs.getBoolean("fullscreen", false) ? " •" : ""), (View.OnClickListener) v -> toggleFullscreen()});
        actions.add(new Object[]{R.drawable.ic_settings, "Pengaturan", (View.OnClickListener) v -> showSettings()});
        actions.add(new Object[]{R.drawable.ic_exit, "Keluar", (View.OnClickListener) v -> finish()});
        for (int i = 0; i < actions.size(); i += 4) {
            LinearLayout grid = row();
            for (int j = i; j < Math.min(i + 4, actions.size()); j++) {
                Object[] a = actions.get(j);
                grid.addView(gridAction((Integer) a[0], (String) a[1], (View.OnClickListener) a[2]), weightParams());
            }
            for (int j = Math.min(i + 4, actions.size()); j < i + 4; j++) grid.addView(new View(this), weightParams());
            sheet.addView(grid, i == 0 ? matchWrap() : matchWrapTop(4));
        }
        if (t != null && !isHome(t.url)) sheet.addView(text("Iklan diblokir di tab ini: " + t.blockedCount, 12, mutedColor(), false), matchWrapTop(12));
        showOverlay(sheet, true);
    }

    private void showTabs() { showTabs(false, ""); }
    private void showTabs(boolean incognitoOnly, String query) {
        LinearLayout sheet = sheetBase("Tab");
        LinearLayout toggle = row();
        toggle.addView(actionButton("Biasa", !incognitoOnly, v -> showTabs(false, query)), weightParams());
        toggle.addView(actionButton("Penyamaran", incognitoOnly, v -> showTabs(true, query)), weightParams());
        sheet.addView(toggle, matchWrap());
        EditText search = inputField("Cari tab");
        search.setText(query);
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence c, int a, int b, int d) {}
            public void onTextChanged(CharSequence c, int a, int b, int d) {}
            public void afterTextChanged(Editable e) { if (!e.toString().equals(query)) showTabs(incognitoOnly, e.toString()); }
        });
        sheet.addView(search, matchWrapTop(10));
        LinearLayout actions = row();
        actions.addView(actionButton("＋ Tab Baru", true, v -> { closeOverlay(); addTab(HOME_URL, true, incognitoOnly); }), weightParams());
        if (!closedTabUrls.isEmpty()) actions.addView(actionButton("Pulihkan Tab", false, v -> { closeOverlay(); addTab(closedTabUrls.remove(0), true); }), weightParams());
        sheet.addView(actions, matchWrapTop(10));
        String q = query.toLowerCase(Locale.ROOT);
        int shown = 0;
        for (int i = 0; i < tabs.size(); i++) {
            final int index = i;
            BrowserTab tab = tabs.get(i);
            if (tab.incognito != incognitoOnly) continue;
            if (!q.isEmpty() && !(tab.title + " " + tab.url + " " + tab.group).toLowerCase(Locale.ROOT).contains(q)) continue;
            shown++;
            LinearLayout card = row();
            card.setPadding(dp(12), dp(10), dp(6), dp(10));
            card.setBackground(round(index == currentTab ? selectedCardColor() : cardColor(), 20, index == currentTab ? accentColor() : borderColor(), 1));
            ImageView icon = new ImageView(this);
            if (tab.favicon != null) icon.setImageBitmap(tab.favicon);
            else { icon.setImageResource(tab.incognito ? R.drawable.ic_private : R.drawable.ic_globe); icon.setColorFilter(accentColor()); }
            card.addView(icon, new LinearLayout.LayoutParams(dp(24), dp(24)));
            LinearLayout labels = new LinearLayout(this); labels.setOrientation(LinearLayout.VERTICAL);
            TextView title = text((tab.locked ? "🔒 " : "") + (tab.title == null || tab.title.isEmpty() ? "Tab" : tab.title), 15, primaryTextColor(), index == currentTab);
            title.setSingleLine(true); title.setEllipsize(android.text.TextUtils.TruncateAt.END);
            String sub = (tab.group == null || tab.group.isEmpty() ? "" : tab.group + " • ") + (isHome(tab.url) ? "Beranda" : displayUrl(tab.url));
            TextView url = text(sub, 12, mutedColor(), false); url.setSingleLine(true); url.setEllipsize(android.text.TextUtils.TruncateAt.END);
            labels.addView(title); labels.addView(url);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f); lp.leftMargin = dp(10);
            card.addView(labels, lp);
            ImageButton lock = iconButton(R.drawable.ic_lock, tab.locked ? "Buka kunci tab" : "Kunci tab");
            lock.setColorFilter(tab.locked ? accentColor() : mutedColor());
            lock.setOnClickListener(v -> { tab.locked = !tab.locked; saveTabs(); showTabs(incognitoOnly, query); });
            card.addView(lock, new LinearLayout.LayoutParams(dp(40), dp(42)));
            ImageButton close = iconButton(R.drawable.ic_close, "Tutup tab");
            close.setOnClickListener(v -> { closeTab(index); showTabs(incognitoOnly, query); });
            card.addView(close, new LinearLayout.LayoutParams(dp(40), dp(42)));
            card.setOnClickListener(v -> { selectTab(index); closeOverlay(); });
            card.setOnLongClickListener(v -> { showTabGroupEditor(index, incognitoOnly, query); return true; });
            sheet.addView(card, matchWrapTop(10));
        }
        if (shown == 0) sheet.addView(text(incognitoOnly ? "Belum ada tab penyamaran" : "Tidak ada tab yang cocok", 14, mutedColor(), false), matchWrapTop(18));
        sheet.addView(text("Tekan lama tab untuk mengatur grup.", 12, mutedColor(), false), matchWrapTop(12));
        showOverlay(sheet, true);
    }

    private void showLinkList(boolean bookmarks) { showLinkList(bookmarks, ""); }
    private void showLinkList(boolean bookmarks, String query) {
        String key = bookmarks ? "bookmarks" : "history";
        List<LinkItem> items = loadItems(key);
        LinearLayout sheet = sheetBase(bookmarks ? "Penanda" : "Riwayat");
        EditText search = inputField(bookmarks ? "Cari penanda" : "Cari riwayat");
        search.setText(query);
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence c,int a,int b,int d){}
            public void onTextChanged(CharSequence c,int a,int b,int d){}
            public void afterTextChanged(Editable e){ if(!e.toString().equals(query)) showLinkList(bookmarks,e.toString()); }
        });
        sheet.addView(search, matchWrap());
        if (bookmarks) {
            LinearLayout row = row();
            row.addView(actionButton("Ekspor", false, v -> exportBookmarks()), weightParams());
            row.addView(actionButton("Impor", false, v -> importBookmarks()), weightParams());
            sheet.addView(row, matchWrapTop(10));
        }
        String q = query.toLowerCase(Locale.ROOT);
        String lastFolder = null; int shown=0;
        for (LinkItem item : items) {
            if (!q.isEmpty() && !(item.title+" "+item.url+" "+item.folder).toLowerCase(Locale.ROOT).contains(q)) continue;
            shown++;
            if (bookmarks && !item.folder.equals(lastFolder)) {
                lastFolder = item.folder;
                sheet.addView(text("📁 " + lastFolder, 13, accentColor(), true), matchWrapTop(16));
            }
            LinearLayout card = row();
            card.setPadding(dp(12), dp(10), dp(6), dp(10));
            card.setBackground(round(cardColor(), 20, borderColor(), 1));
            ImageView icon = new ImageView(this);
            icon.setImageResource(bookmarks ? R.drawable.ic_bookmark : R.drawable.ic_history);
            icon.setColorFilter(accentColor());
            card.addView(icon, new LinearLayout.LayoutParams(dp(24), dp(24)));
            LinearLayout labels = new LinearLayout(this); labels.setOrientation(LinearLayout.VERTICAL);
            TextView title = text(item.title == null || item.title.isEmpty() ? displayUrl(item.url) : item.title, 15, primaryTextColor(), false);
            title.setSingleLine(true); title.setEllipsize(android.text.TextUtils.TruncateAt.END);
            TextView url = text(displayUrl(item.url), 12, mutedColor(), false);
            url.setSingleLine(true); url.setEllipsize(android.text.TextUtils.TruncateAt.END);
            labels.addView(title); labels.addView(url);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f); lp.leftMargin = dp(10);
            card.addView(labels, lp);
            if (bookmarks) {
                ImageButton edit = iconButton(R.drawable.ic_edit, "Ubah penanda");
                edit.setOnClickListener(v -> showBookmarkEditor(item));
                card.addView(edit, new LinearLayout.LayoutParams(dp(40), dp(42)));
            }
            ImageButton delete = iconButton(R.drawable.ic_trash, "Hapus");
            delete.setOnClickListener(v -> { removeItem(key, item.url); showLinkList(bookmarks, query); });
            card.addView(delete, new LinearLayout.LayoutParams(dp(40), dp(42)));
            card.setOnClickListener(v -> { closeOverlay(); if (currentTabObj() != null) loadUrl(currentTabObj(), item.url); });
            card.setOnLongClickListener(v -> { showLinkActions(item.url, false); return true; });
            sheet.addView(card, matchWrapTop(10));
        }
        if (shown == 0) sheet.addView(text(bookmarks ? "Belum ada penanda" : "Belum ada riwayat", 15, mutedColor(), false), matchWrapTop(22));
        if (!bookmarks && !items.isEmpty()) sheet.addView(actionButton("Hapus semua riwayat", false, v -> { prefs.edit().remove("history").apply(); showLinkList(false); }), matchWrapTop(14));
        showOverlay(sheet, true);
    }

    private void showSettings() {
        LinearLayout sheet = sheetBase("Pengaturan");
        sheet.addView(sectionTitle("Umum"), matchWrap());
        sheet.addView(menuRow(R.drawable.ic_search, "Mesin pencari", searchEngineName(), v -> showSearchEngineSettings()), matchWrapTop(8));
        sheet.addView(menuRow(R.drawable.ic_home, "Halaman awal", prefs.getString("homepage_url", "").isEmpty() ? "Mid Browser" : prefs.getString("homepage_url", ""), v -> showHomepageSettings()), matchWrapTop(8));
        sheet.addView(menuRow(R.drawable.ic_home, "Pintasan beranda", "Tambah, ubah, hapus, urutkan", v -> showShortcutSettings()), matchWrapTop(8));
        sheet.addView(menuRow(R.drawable.ic_image, "Wallpaper beranda", new File(getFilesDir(), "wallpaper.jpg").exists() ? "Khusus" : "Bawaan", v -> showWallpaperSettings()), matchWrapTop(8));
        sheet.addView(menuRow(R.drawable.ic_globe, "Agen pengguna", userAgentLabel(), v -> showUserAgentSettings()), matchWrapTop(8));
        sheet.addView(toggleRow(R.drawable.ic_desktop, "Mode Desktop", "Minta tampilan komputer dari situs", prefs.getBoolean("desktop", false), checked -> { prefs.edit().putBoolean("desktop", checked).apply(); refreshWebSettings(true); }), matchWrapTop(8));

        sheet.addView(sectionTitle("Tampilan"), matchWrapTop(20));
        sheet.addView(menuRow(R.drawable.ic_theme, "Tema", themeModeLabel(), v -> showThemeSettings()), matchWrapTop(8));
        sheet.addView(menuRow(R.drawable.ic_theme, "Warna aksen", accentLabel(), v -> showAccentSettings()), matchWrapTop(8));
        sheet.addView(menuRow(R.drawable.ic_search, "Ukuran teks", prefs.getInt("text_zoom", 100) + "%", v -> cycleTextZoom()), matchWrapTop(8));
        sheet.addView(toggleRow(R.drawable.ic_moon, "Mode Malam halaman", "Gelapkan halaman web", prefs.getBoolean("page_night", false), checked -> { prefs.edit().putBoolean("page_night", checked).apply(); if (currentWeb()!=null) currentWeb().reload(); }), matchWrapTop(8));
        sheet.addView(toggleRow(R.drawable.ic_menu, "Bilah alat di atas", "Pindahkan bilah alat ke atas", prefs.getBoolean("toolbar_top", false), checked -> { prefs.edit().putBoolean("toolbar_top", checked).apply(); rebuildUiPreservingTabs(); showSettings(); }), matchWrapTop(8));
        sheet.addView(menuRow(R.drawable.ic_fullscreen, "Orientasi", orientationLabel(), v -> cycleOrientation()), matchWrapTop(8));

        sheet.addView(sectionTitle("Privasi & Keamanan"), matchWrapTop(20));
        sheet.addView(toggleRow(R.drawable.ic_shield, "Blokir Iklan", "Blokir alamat iklan dan pelacak umum", prefs.getBoolean("adblock", true), checked -> { prefs.edit().putBoolean("adblock", checked).apply(); if (currentWeb()!=null) currentWeb().reload(); }), matchWrapTop(8));
        sheet.addView(menuRow(R.drawable.ic_shield, "Filter iklan khusus", prefs.getStringSet("ad_custom_hosts", new HashSet<>()).size() + " alamat", v -> showAdFilterSettings()), matchWrapTop(8));
        sheet.addView(toggleRow(R.drawable.ic_lock, "HTTPS saja", "Naikkan alamat HTTP ke HTTPS", prefs.getBoolean("https_only", false), checked -> prefs.edit().putBoolean("https_only", checked).apply()), matchWrapTop(8));
        sheet.addView(toggleRow(R.drawable.ic_shield, "Hapus parameter pelacakan", "Bersihkan utm dan pengenal klik", prefs.getBoolean("strip_tracking", true), checked -> prefs.edit().putBoolean("strip_tracking", checked).apply()), matchWrapTop(8));
        sheet.addView(toggleRow(R.drawable.ic_lock, "Terima kuki", "Izinkan situs menyimpan kuki", prefs.getBoolean("accept_cookies", true), checked -> { prefs.edit().putBoolean("accept_cookies", checked).apply(); CookieManager.getInstance().setAcceptCookie(checked); }), matchWrapTop(8));
        sheet.addView(toggleRow(R.drawable.ic_lock, "Kuki pihak ketiga", "Mati secara bawaan untuk privasi", prefs.getBoolean("third_party_cookies", false), checked -> { prefs.edit().putBoolean("third_party_cookies", checked).apply(); for (BrowserTab tab:tabs) CookieManager.getInstance().setAcceptThirdPartyCookies(tab.web, checked); }), matchWrapTop(8));
        sheet.addView(menuRow(R.drawable.ic_trash, "Hapus Data", "Riwayat, kuki, dan singgahan terpisah", v -> showClearConfirm()), matchWrapTop(8));

        sheet.addView(sectionTitle("Jaringan & Proksi"), matchWrapTop(20));
        sheet.addView(menuRow(R.drawable.ic_globe, "Proksi", proxySummary(), v -> showProxySettings()), matchWrapTop(8));
        sheet.addView(toggleRow(R.drawable.ic_data, "Hemat data", "Tanpa gambar dan blokir iklan", prefs.getBoolean("data_saver", false), checked -> { prefs.edit().putBoolean("data_saver", checked).apply(); refreshWebSettings(true); }), matchWrapTop(8));
        sheet.addView(toggleRow(R.drawable.ic_image, "Tanpa gambar", "Jangan muat gambar halaman", prefs.getBoolean("no_images", false), checked -> { prefs.edit().putBoolean("no_images", checked).apply(); refreshWebSettings(true); }), matchWrapTop(8));

        sheet.addView(sectionTitle("Unduhan"), matchWrapTop(20));
        sheet.addView(menuRow(R.drawable.ic_download, "Lihat unduhan", "", v -> showDownloads()), matchWrapTop(8));

        sheet.addView(sectionTitle("Lanjutan"), matchWrapTop(20));
        sheet.addView(toggleRow(R.drawable.ic_code, "JavaScript", "Izinkan skrip halaman web", prefs.getBoolean("javascript", true), checked -> { prefs.edit().putBoolean("javascript", checked).apply(); refreshWebSettings(true); }), matchWrapTop(8));
        sheet.addView(toggleRow(R.drawable.ic_shield, "Blokir jendela sembulan", "Blokir tab yang dibuka tanpa ketukan", prefs.getBoolean("block_popups", true), checked -> { prefs.edit().putBoolean("block_popups", checked).apply(); refreshWebSettings(false); }), matchWrapTop(8));
        sheet.addView(menuRow(R.drawable.ic_code, "Skrip pengguna", loadScripts().size() + " skrip", v -> showScripts()), matchWrapTop(8));
        sheet.addView(menuRow(R.drawable.ic_save, "Cadangan pengaturan", "Ekspor atau impor", v -> showBackupSettings()), matchWrapTop(8));
        sheet.addView(menuRow(R.drawable.ic_qr, "Pindai QR", "Pakai pemindai perangkat bila ada", v -> scanQr()), matchWrapTop(8));

        sheet.addView(sectionTitle("Tentang"), matchWrapTop(20));
        sheet.addView(menuRow(R.drawable.ic_info, "Info", "Versi 1.0.1", v -> showInfo()), matchWrapTop(8));
        showOverlay(sheet, true);
    }

    private void showThemeSettings() {
        LinearLayout sheet = sheetBase("Tema");
        sheet.addView(themeOption(R.drawable.ic_moon, "Gelap", "Hitam elegan dengan aksen biru", "dark"), matchWrap());
        sheet.addView(themeOption(R.drawable.ic_moon, "Hitam AMOLED", "Hitam pekat hemat layar", "amoled"), matchWrapTop(10));
        sheet.addView(themeOption(R.drawable.ic_theme, "Biru Malam", "Biru gelap premium", "blue"), matchWrapTop(10));
        sheet.addView(themeOption(R.drawable.ic_sun, "Terang", "Putih bersih dengan aksen biru", "light"), matchWrapTop(10));
        sheet.addView(themeOption(R.drawable.ic_theme, "Ikuti Sistem", "Berubah mengikuti tema perangkat", "system"), matchWrapTop(10));
        showOverlay(sheet, true);
    }

    private LinearLayout themeOption(int iconRes, String label, String subtitle, String mode) {
        boolean selected = mode.equals(themeMode());
        LinearLayout row = row();
        row.setPadding(dp(14), dp(13), dp(10), dp(13));
        row.setBackground(round(selected ? selectedCardColor() : cardColor(), 20, selected ? BLUE : borderColor(), 1));
        row.setContentDescription("Tema " + label);
        ImageView icon = new ImageView(this);
        icon.setImageResource(iconRes);
        icon.setColorFilter(accentColor());
        row.addView(icon, new LinearLayout.LayoutParams(dp(25), dp(25)));
        LinearLayout labels = new LinearLayout(this);
        labels.setOrientation(LinearLayout.VERTICAL);
        labels.addView(text(label, 15, primaryTextColor(), selected));
        labels.addView(text(subtitle, 12, mutedColor(), false));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
        lp.leftMargin = dp(12);
        row.addView(labels, lp);
        if (selected) {
            ImageView check = new ImageView(this);
            check.setImageResource(R.drawable.ic_check);
            check.setColorFilter(accentColor());
            row.addView(check, new LinearLayout.LayoutParams(dp(24), dp(24)));
        }
        row.setOnClickListener(v -> setThemeMode(mode));
        return row;
    }

    private void showInfo() {
        LinearLayout sheet = sheetBase("Info");
        TextView name = text("Mid Browser Lite", 22, primaryTextColor(), true);
        sheet.addView(name, matchWrap());
        sheet.addView(text("Versi 1.0.1", 14, mutedColor(), false), matchWrapTop(4));
        sheet.addView(text("Peramban Android ringan untuk jelajah cepat dan hemat sumber daya.", 15, primaryTextColor(), false), matchWrapTop(16));
        sheet.addView(text("Generated by Dimas", 15, accentColor(), true), matchWrapTop(20));
        showOverlay(sheet, true);
    }

    private void showClearConfirm() {
        LinearLayout sheet = sheetBase("Hapus Data");
        sheet.addView(text("Pilih data yang dihapus. Penanda tidak ikut terhapus.", 14, mutedColor(), false), matchWrap());
        sheet.addView(actionButton("Hapus riwayat", false, v -> { prefs.edit().remove("history").apply(); for(BrowserTab t:tabs)t.web.clearHistory(); toast("Riwayat dihapus"); showClearConfirm(); }), matchWrapTop(12));
        sheet.addView(actionButton("Hapus kuki", false, v -> { CookieManager.getInstance().removeAllCookies(null); CookieManager.getInstance().flush(); toast("Kuki dihapus"); showClearConfirm(); }), matchWrapTop(10));
        sheet.addView(actionButton("Hapus singgahan", false, v -> { for(BrowserTab t:tabs)t.web.clearCache(true); toast("Singgahan dihapus"); showClearConfirm(); }), matchWrapTop(10));
        sheet.addView(actionButton("Hapus data formulir", false, v -> { for(BrowserTab t:tabs)t.web.clearFormData(); toast("Data formulir dihapus"); showClearConfirm(); }), matchWrapTop(10));
        sheet.addView(actionButton("Hapus semuanya", true, v -> {
            prefs.edit().remove("history").apply(); CookieManager.getInstance().removeAllCookies(null); CookieManager.getInstance().flush();
            for(BrowserTab t:tabs){t.web.clearCache(true);t.web.clearHistory();t.web.clearFormData();}
            closeOverlay(); toast("Data dihapus");
        }), matchWrapTop(14));
        showOverlay(sheet, true);
    }

    private void showProxySettings() {
        boolean supported = WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE);
        LinearLayout sheet = sheetBase("Proksi");
        TextView status = text(supported ? proxyStatus : "Proksi tidak didukung oleh mesin peramban di perangkat ini", 14, supported ? mutedColor() : accentColor(), false);
        status.setPadding(dp(12), dp(10), dp(12), dp(10));
        status.setBackground(round(cardColor(), 20, borderColor(), 1));
        sheet.addView(status, matchWrap());
        sheet.addView(sectionTitle("Profil tersimpan"), matchWrapTop(14));
        java.util.List<JSONObject> profiles = loadProxyProfiles();
        if (profiles.isEmpty()) sheet.addView(text("Belum ada profil. Isi di bawah lalu simpan sebagai profil.", 13, mutedColor(), false), matchWrapTop(6));
        for (JSONObject prof : profiles) {
            String name = prof.optString("name", "Profil");
            String desc = prof.optString("scheme") + "://" + prof.optString("host") + ":" + prof.optString("port");
            LinearLayout prow = row();
            prow.setPadding(dp(12),dp(10),dp(6),dp(10)); prow.setBackground(round(cardColor(),20,borderColor(),1));
            LinearLayout labels=new LinearLayout(this); labels.setOrientation(LinearLayout.VERTICAL);
            labels.addView(text(name,15,primaryTextColor(),true)); labels.addView(text(desc,12,mutedColor(),false));
            prow.addView(labels,new LinearLayout.LayoutParams(0,-2,1f));
            prow.addView(actionButton("Pakai", true, v -> {
                prefs.edit().putBoolean("proxy_enabled",true).putString("proxy_scheme",prof.optString("scheme","http")).putString("proxy_host",prof.optString("host")).putString("proxy_port",prof.optString("port")).putString("proxy_bypass",prof.optString("bypass","")).apply();
                applyProxyFromPrefs(true); showProxySettings();
            }), new LinearLayout.LayoutParams(dp(82),-2));
            ImageButton del=iconButton(R.drawable.ic_trash,"Hapus profil");
            del.setOnClickListener(v->{ profiles.remove(prof); saveProxyProfiles(profiles); showProxySettings(); });
            prow.addView(del,new LinearLayout.LayoutParams(dp(42),dp(42)));
            sheet.addView(prow, matchWrapTop(8));
        }
        sheet.addView(sectionTitle("Atur proksi"), matchWrapTop(16));

        Switch enabled = new Switch(this);
        enabled.setText("Gunakan proksi");
        enabled.setTextColor(primaryTextColor());
        enabled.setTextSize(16);
        enabled.setChecked(prefs.getBoolean("proxy_enabled", false));
        enabled.setEnabled(supported);
        enabled.setThumbTintList(android.content.res.ColorStateList.valueOf(accentColor()));
        enabled.setTrackTintList(android.content.res.ColorStateList.valueOf(borderColor()));
        sheet.addView(enabled, matchWrapTop(14));

        String[] selectedScheme = {prefs.getString("proxy_scheme", "http")};
        LinearLayout chips = row();
        String[] schemes = {"http", "https", "socks5"};
        TextView[] chipViews = new TextView[schemes.length];
        for (int i = 0; i < schemes.length; i++) {
            final String scheme = schemes[i];
            TextView chip = text(scheme.toUpperCase(Locale.ROOT), 14, primaryTextColor(), true);
            chip.setGravity(Gravity.CENTER);
            chip.setPadding(0, dp(11), 0, dp(11));
            chipViews[i] = chip;
            chip.setOnClickListener(v -> {
                selectedScheme[0] = scheme;
                paintSchemeChips(chipViews, schemes, selectedScheme[0]);
            });
            LinearLayout.LayoutParams p = weightParams();
            if (i > 0) p.leftMargin = dp(8);
            chips.addView(chip, p);
        }
        paintSchemeChips(chipViews, schemes, selectedScheme[0]);
        sheet.addView(chips, matchWrapTop(12));

        EditText host = inputField("Alamat proksi, contoh 127.0.0.1");
        host.setText(prefs.getString("proxy_host", ""));
        host.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        sheet.addView(host, matchWrapTop(12));

        EditText port = inputField("Porta, contoh 8080");
        port.setText(prefs.getString("proxy_port", ""));
        port.setInputType(InputType.TYPE_CLASS_NUMBER);
        sheet.addView(port, matchWrapTop(10));
        EditText bypass = inputField("Lewati alamat, pisah koma. Contoh localhost,*.lokal");
        bypass.setText(prefs.getString("proxy_bypass", "localhost,127.0.0.1"));
        sheet.addView(bypass, matchWrapTop(10));
        EditText profileName = inputField("Nama profil, contoh Kantor");
        sheet.addView(profileName, matchWrapTop(10));

        sheet.addView(text("Proksi hanya berlaku untuk halaman di peramban ini. Proksi dengan nama pengguna dan kata sandi belum didukung.", 13, mutedColor(), false), matchWrapTop(12));

        sheet.addView(actionButton("Tes Koneksi", false, v -> testProxyConnection(host.getText().toString().trim(), port.getText().toString().trim())), matchWrapTop(14));
        sheet.addView(actionButton("Simpan sebagai profil", false, v -> {
            String h=host.getText().toString().trim(), pp=port.getText().toString().trim(), nm=profileName.getText().toString().trim();
            if (nm.isEmpty() || h.isEmpty() || pp.isEmpty()) { toast("Isi nama profil, alamat, dan porta"); return; }
            try { JSONObject o=new JSONObject(); o.put("name",nm); o.put("scheme",selectedScheme[0]); o.put("host",h); o.put("port",pp); o.put("bypass",bypass.getText().toString().trim());
                java.util.List<JSONObject> list=loadProxyProfiles(); list.removeIf(x->nm.equals(x.optString("name"))); list.add(o); saveProxyProfiles(list); toast("Profil proksi disimpan"); showProxySettings();
            } catch(Exception e){ toast("Profil gagal disimpan"); }
        }), matchWrapTop(10));
        LinearLayout actions = row();
        actions.addView(actionButton("Batal", false, v -> showSettings()), weightParams());
        actions.addView(actionButton("Simpan", true, v -> {
            String h = host.getText().toString().trim();
            String p = port.getText().toString().trim();
            if (enabled.isChecked()) {
                int portNum;
                try { portNum = Integer.parseInt(p); } catch (Exception e) { toast("Porta proksi tidak valid"); return; }
                if (h.isEmpty() || h.contains(" ") || h.contains("://") || h.contains("/") || portNum < 1 || portNum > 65535) {
                    toast("Alamat atau porta proksi tidak valid");
                    return;
                }
            }
            prefs.edit()
                    .putBoolean("proxy_enabled", enabled.isChecked())
                    .putString("proxy_scheme", selectedScheme[0])
                    .putString("proxy_host", h)
                    .putString("proxy_port", p)
                    .putString("proxy_bypass", bypass.getText().toString().trim())
                    .apply();
            applyProxyFromPrefs(true);
            closeOverlay();
        }), weightParams());
        sheet.addView(actions, matchWrapTop(16));
        showOverlay(sheet, true);
    }

    private void paintSchemeChips(TextView[] chips, String[] schemes, String selected) {
        for (int i = 0; i < chips.length; i++) {
            boolean active = schemes[i].equals(selected);
            chips[i].setBackground(round(active ? BLUE : cardColor(), 999, active ? BLUE : borderColor(), 1));
            chips[i].setTextColor(active ? Color.WHITE : primaryTextColor());
        }
    }

    private String proxySummary() {
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE)) return "Tidak didukung";
        if (!prefs.getBoolean("proxy_enabled", false)) return "Mati";
        return prefs.getString("proxy_scheme", "http") + "://" + prefs.getString("proxy_host", "") + ":" + prefs.getString("proxy_port", "");
    }

    private void applyProxyFromPrefs(boolean notify) {
        boolean supported = WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE);
        if (!supported) {
            proxyStatus = "Proksi tidak didukung oleh mesin peramban di perangkat ini";
            if (notify) toast(proxyStatus);
            return;
        }
        if (!prefs.getBoolean("proxy_enabled", false)) {
            ProxyController.getInstance().clearProxyOverride(Executors.newSingleThreadExecutor(), () -> runOnUiThread(() -> {
                proxyStatus = "Proksi mati";
                if (notify) toast(proxyStatus);
            }));
            return;
        }
        String rule = prefs.getString("proxy_scheme", "http") + "://" + prefs.getString("proxy_host", "") + ":" + prefs.getString("proxy_port", "");
        try {
            ProxyConfig.Builder builder = new ProxyConfig.Builder().addProxyRule(rule);
            for (String b : prefs.getString("proxy_bypass", "localhost,127.0.0.1").split(",")) {
                String hostPattern = b.trim();
                if (!hostPattern.isEmpty()) { try { builder.addDirect(hostPattern); } catch (Exception ignored) {} }
            }
            ProxyConfig config = builder.build();
            ProxyController.getInstance().setProxyOverride(config, Executors.newSingleThreadExecutor(), () -> runOnUiThread(() -> {
                proxyStatus = "Proksi aktif: " + rule;
                if (notify) {
                    toast(proxyStatus);
                    if (currentWeb() != null) currentWeb().reload();
                }
            }));
        } catch (Exception e) {
            proxyStatus = "Proksi gagal diterapkan";
            if (notify) toast(proxyStatus);
        }
    }

    private void showFind() {
        LinearLayout sheet = sheetBase("Cari di halaman");
        EditText input = inputField("Kata yang dicari");
        TextView count = text("", 13, mutedColor(), false);
        sheet.addView(input, matchWrap());
        sheet.addView(count, matchWrapTop(8));
        if (currentWeb() != null) {
            currentWeb().setFindListener((activeMatchOrdinal, numberOfMatches, isDoneCounting) -> {
                if (isDoneCounting) count.setText(numberOfMatches == 0 ? "Tidak ditemukan" : (activeMatchOrdinal + 1) + " dari " + numberOfMatches);
            });
        }
        LinearLayout actions = row();
        actions.addView(actionButton("Cari", true, v -> {
            String q = input.getText().toString().trim();
            if (!q.isEmpty() && currentWeb() != null) currentWeb().findAllAsync(q);
        }), weightParams());
        actions.addView(actionButton("Sebelumnya", false, v -> { if (currentWeb() != null) currentWeb().findNext(false); }), weightParams());
        actions.addView(actionButton("Berikutnya", false, v -> { if (currentWeb() != null) currentWeb().findNext(true); }), weightParams());
        sheet.addView(actions, matchWrapTop(12));
        sheet.addView(actionButton("Tutup", false, v -> {
            if (currentWeb() != null) currentWeb().clearMatches();
            closeOverlay();
        }), matchWrapTop(10));
        showOverlay(sheet, true);
        input.requestFocus();
    }

    private void toggleBookmark() {
        BrowserTab t = currentTabObj();
        if (t == null || isHome(t.url)) { toast("Beranda tidak perlu dipenandai"); return; }
        if (isBookmarked(t.url)) {
            removeItem("bookmarks", t.url);
            toast("Penanda dihapus");
        } else {
            List<LinkItem> items = loadItems("bookmarks");
            items.add(0, new LinkItem(t.title, t.url, System.currentTimeMillis()));
            saveItems("bookmarks", items);
            toast("Penanda disimpan");
        }
    }

    private boolean isBookmarked(String url) {
        if (url == null) return false;
        for (LinkItem item : loadItems("bookmarks")) if (url.equals(item.url)) return true;
        return false;
    }

    private void shareCurrent() {
        BrowserTab t = currentTabObj();
        if (t == null || isHome(t.url)) { toast("Tidak ada halaman untuk dibagikan"); return; }
        Intent intent = new Intent(Intent.ACTION_SEND);
        intent.setType("text/plain");
        intent.putExtra(Intent.EXTRA_SUBJECT, t.title);
        intent.putExtra(Intent.EXTRA_TEXT, t.url);
        startActivity(Intent.createChooser(intent, "Bagikan"));
    }

    private void startDownload(String url, String userAgent, String contentDisposition, String mimeType) {
        startDownload(url, userAgent, contentDisposition, mimeType, -1);
    }

    // Konfirmasi dulu sebelum mengunduh, jangan langsung download.
    private void startDownload(String url, String userAgent, String contentDisposition, String mimeType, long contentLength) {
        if (url == null || url.isEmpty()) { toast("Tautan unduhan tidak valid"); return; }
        String fileName = cleanDownloadName(URLUtil.guessFileName(url, contentDisposition, mimeType));
        String host = hostOf(url);
        LinearLayout sheet = sheetBase("Unduh berkas?");
        sheet.addView(text(fileName, 16, primaryTextColor(), true), matchWrapTop(4));
        sheet.addView(text("Ukuran: " + (contentLength > 0 ? formatBytes(contentLength) : "tidak diketahui"), 13, mutedColor(), false), matchWrapTop(8));
        if (host != null && !host.isEmpty()) sheet.addView(text("Dari: " + host, 13, mutedColor(), false), matchWrapTop(4));
        sheet.addView(text("Berkas akan disimpan di folder Unduhan.", 13, mutedColor(), false), matchWrapTop(4));
        LinearLayout actions = row();
        actions.addView(actionButton("Batal", false, v -> closeOverlay()), weightParams());
        actions.addView(actionButton("Unduh", true, v -> { closeOverlay(); enqueueDownload(url, userAgent, contentDisposition, mimeType); }), weightParams());
        sheet.addView(actions, matchWrapTop(18));
        showOverlay(sheet, true);
    }

    private String formatBytes(long bytes) {
        if (bytes < 1024) return bytes + " B";
        String[] units = {"KB", "MB", "GB"};
        double value = bytes;
        int unit = -1;
        while (value >= 1024 && unit < units.length - 1) { value /= 1024; unit++; }
        return String.format(Locale.ROOT, value >= 100 ? "%.0f %s" : "%.1f %s", value, units[unit]);
    }

    private String cleanDownloadName(String name) {
        String clean = name == null || name.trim().isEmpty() ? "unduhan" : name.trim().replaceAll("[\\\\/:*?\"<>|]", "_");
        return clean.length() > 120 ? clean.substring(0, 120) : clean;
    }

    // Enqueue + cek tabrakan nama di background, jangan blokir UI thread.
    private void enqueueDownload(String url, String userAgent, String contentDisposition, String mimeType) {
        String cookie = CookieManager.getInstance().getCookie(url);
        Executors.newSingleThreadExecutor().execute(() -> {
            try {
                String fileName = safeDownloadName(URLUtil.guessFileName(url, contentDisposition, mimeType));
                DownloadManager.Request request = new DownloadManager.Request(Uri.parse(url));
                request.setTitle(fileName);
                request.setDescription("Mengunduh dari Mid Browser Lite");
                request.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
                request.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName);
                String type = mimeType;
                if (fileName.toLowerCase(Locale.ROOT).endsWith(".apk")) type = "application/vnd.android.package-archive";
                if (type != null && !type.isEmpty()) request.setMimeType(type);
                if (userAgent != null) request.addRequestHeader("User-Agent", userAgent);
                if (cookie != null) request.addRequestHeader("Cookie", cookie);
                DownloadManager manager = (DownloadManager) getSystemService(DOWNLOAD_SERVICE);
                if (manager == null) throw new IllegalStateException("no manager");
                long id = manager.enqueue(request);
                Set<String> ids = new HashSet<>(prefs.getStringSet("download_ids", new HashSet<>()));
                ids.add(String.valueOf(id));
                prefs.edit().putStringSet("download_ids", ids).apply();
                runOnUiThread(() -> toast("Unduhan dimulai"));
            } catch (Exception e) {
                runOnUiThread(() -> toast("Unduhan gagal dimulai"));
            }
        });
    }

    private void addHistory(String title, String url) {
        List<LinkItem> items = loadItems("history");
        if (!items.isEmpty() && url.equals(items.get(0).url)) {
            items.get(0).title = title;
            items.get(0).time = System.currentTimeMillis();
        } else {
            items.removeIf(item -> url.equals(item.url));
            items.add(0, new LinkItem(title, url, System.currentTimeMillis()));
        }
        while (items.size() > 200) items.remove(items.size() - 1);
        saveItems("history", items);
    }

    private List<LinkItem> loadItems(String key) {
        List<LinkItem> result = new ArrayList<>();
        try {
            JSONArray array = new JSONArray(prefs.getString(key, "[]"));
            for (int i = 0; i < array.length(); i++) {
                JSONObject o = array.getJSONObject(i);
                result.add(new LinkItem(o.optString("title"), o.optString("url"), o.optLong("time"), o.optString("folder", "Umum")));
            }
        } catch (JSONException ignored) {}
        return result;
    }

    private void saveItems(String key, List<LinkItem> items) {
        JSONArray array = new JSONArray();
        try {
            for (LinkItem item : items) {
                JSONObject o = new JSONObject();
                o.put("title", item.title);
                o.put("url", item.url);
                o.put("time", item.time);
                o.put("folder", item.folder == null ? "Umum" : item.folder);
                array.put(o);
            }
        } catch (JSONException ignored) {}
        prefs.edit().putString(key, array.toString()).apply();
    }

    private void removeItem(String key, String url) {
        List<LinkItem> items = loadItems(key);
        items.removeIf(item -> url != null && url.equals(item.url));
        saveItems(key, items);
    }

    private void saveTabs() {
        if (prefs == null || tabs.isEmpty()) return;
        JSONArray array = new JSONArray();
        try {
            for (BrowserTab tab : tabs) {
                if (tab.incognito) continue;
                JSONObject o = new JSONObject();
                o.put("url", tab.url == null ? HOME_URL : tab.url);
                o.put("title", tab.title == null ? "" : tab.title);
                o.put("group", tab.group == null ? "" : tab.group);
                o.put("locked", tab.locked);
                array.put(o);
            }
        } catch (JSONException ignored) {}
        prefs.edit().putString("tabs", array.toString()).putInt("current_tab", currentTab).apply();
    }

    private void restoreTabs() {
        try {
            JSONArray array = new JSONArray(prefs.getString("tabs", "[]"));
            int savedCurrent = prefs.getInt("current_tab", 0);
            for (int i = 0; i < array.length() && i < 20; i++) {
                JSONObject o = array.optJSONObject(i);
                String url = o != null ? o.optString("url", HOME_URL) : array.optString(i, HOME_URL);
                BrowserTab tab = addTab(url == null || url.isEmpty() ? HOME_URL : url, false);
                if (o != null && !o.optString("title").isEmpty()) tab.title = o.optString("title");
                if (o != null) { tab.group = o.optString("group", ""); tab.locked = o.optBoolean("locked", false); }
            }
            if (!tabs.isEmpty()) selectTab(Math.max(0, Math.min(savedCurrent, tabs.size() - 1)));
        } catch (JSONException ignored) {}
    }


    private String searchEngineName() {
        String e = prefs.getString("search_engine", "google");
        return e.equals("duckduckgo") ? "DuckDuckGo" : e.equals("bing") ? "Bing" : e.equals("brave") ? "Brave" : e.equals("yandex") ? "Yandex" : e.equals("custom") ? (prefs.getString("search_custom_name","Khusus").isEmpty()?"Khusus":prefs.getString("search_custom_name","Khusus")) : "Google";
    }

    private String searchAction() {
        String e = prefs.getString("search_engine", "google");
        if (e.equals("custom")) { String tpl=prefs.getString("search_custom_url",""); int q=tpl.indexOf("%s"); return q>0?tpl.substring(0,q):"https://www.google.com/search"; }
        return e.equals("duckduckgo") ? "https://duckduckgo.com/" : e.equals("bing") ? "https://www.bing.com/search" : e.equals("brave") ? "https://search.brave.com/search" : e.equals("yandex") ? "https://yandex.com/search/" : "https://www.google.com/search";
    }

    private String searchParam() {
        String e=prefs.getString("search_engine","google");
        if ("yandex".equals(e)) return "text";
        if ("custom".equals(e)) {
            String tpl=prefs.getString("search_custom_url","");
            java.util.regex.Matcher m=java.util.regex.Pattern.compile("[?&]([^=&]+)=%s").matcher(tpl);
            if(m.find()) return m.group(1);
        }
        return "q";
    }
    private String searchUrl(String q) {
        String encoded;
        try { encoded = URLEncoder.encode(q, StandardCharsets.UTF_8.name()); }
        catch (Exception e) { encoded = Uri.encode(q); }
        String e = prefs.getString("search_engine", "google");
        if (e.equals("custom")) return prefs.getString("search_custom_url","https://www.google.com/search?q=%s").replace("%s",encoded);
        if (e.equals("duckduckgo")) return "https://duckduckgo.com/?q=" + encoded;
        if (e.equals("bing")) return "https://www.bing.com/search?q=" + encoded;
        if (e.equals("brave")) return "https://search.brave.com/search?q=" + encoded;
        if (e.equals("yandex")) return "https://yandex.com/search/?text=" + encoded;
        return "https://www.google.com/search?q=" + encoded;
    }

    private String escapeHtml(String value) {
        if (value == null) return "";
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&#39;");
    }

    private String homeRecentHtml() {
        List<LinkItem> recent = loadItems("history");
        List<LinkItem> favorites = loadItems("bookmarks");
        StringBuilder html = new StringBuilder();
        if (!favorites.isEmpty()) {
            html.append("<h2>Penanda favorit</h2>");
            for (int i = 0; i < Math.min(4, favorites.size()); i++) html.append(homeLink(favorites.get(i)));
        }
        if (!recent.isEmpty()) {
            html.append("<h2>Halaman terakhir</h2>");
            for (int i = 0; i < Math.min(5, recent.size()); i++) html.append(homeLink(recent.get(i)));
        }
        return html.toString();
    }

    private String homeLink(LinkItem item) {
        String title = item.title == null || item.title.isEmpty() ? displayUrl(item.url) : item.title;
        return "<a class='recent' href='" + escapeHtml(item.url) + "'><div class='ric'>◎</div><div style='min-width:0'>"
                + "<div class='rt'>" + escapeHtml(title) + "</div>"
                + "<div class='ru'>" + escapeHtml(displayUrl(item.url)) + "</div></div></a>";
    }

    private boolean isAdWhitelisted(String pageUrl) {
        if (pageUrl == null) return false;
        String host = Uri.parse(pageUrl).getHost();
        if (host == null) return false;
        return prefs.getStringSet("ad_whitelist", new HashSet<>()).contains(host.toLowerCase(Locale.ROOT));
    }

    private void toggleAdWhitelist(String pageUrl) {
        String host = pageUrl == null ? null : Uri.parse(pageUrl).getHost();
        if (host == null) return;
        Set<String> set = new HashSet<>(prefs.getStringSet("ad_whitelist", new HashSet<>()));
        String key = host.toLowerCase(Locale.ROOT);
        if (set.contains(key)) set.remove(key); else set.add(key);
        prefs.edit().putStringSet("ad_whitelist", set).apply();
    }

    private void showErrorPage(BrowserTab tab, String failedUrl, String message) {
        String html = "<!doctype html><html lang='id'><head><meta name='viewport' content='width=device-width,initial-scale=1'>"
                + "<style>body{margin:0;background:" + hex(bgColor()) + ";color:" + hex(primaryTextColor()) + ";font-family:sans-serif;padding:72px 28px;text-align:center}"
                + ".ico{width:72px;height:72px;margin:0 auto 24px;border-radius:50%;background:" + hex(cardColor()) + ";border:1px solid " + hex(borderColor()) + ";display:flex;align-items:center;justify-content:center;font-size:34px;color:" + hex(accentColor()) + "}"
                + "p{color:" + hex(mutedColor()) + ";line-height:1.55}a{display:inline-block;margin-top:22px;background:#2563EB;color:white;text-decoration:none;padding:13px 26px;border-radius:999px;font-weight:700}</style></head><body>"
                + "<div class='ico'>!</div><h1 style='font-weight:500'>Halaman tidak termuat</h1><p>" + escapeHtml(message) + "</p>"
                + "<a href='" + escapeHtml(failedUrl) + "'>Coba Lagi</a></body></html>";
        tab.web.loadDataWithBaseURL(failedUrl, html, "text/html", "utf-8", failedUrl);
    }

    private String safeDownloadName(String name) {
        String clean = cleanDownloadName(name);
        try {
            java.io.File dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
            java.io.File file = new java.io.File(dir, clean);
            if (file.exists()) {
                int dot = clean.lastIndexOf('.');
                String base = dot > 0 ? clean.substring(0, dot) : clean;
                String ext = dot > 0 ? clean.substring(dot) : "";
                int n = 1;
                while (new java.io.File(dir, base + " (" + n + ")" + ext).exists()) n++;
                clean = base + " (" + n + ")" + ext;
            }
        } catch (Exception ignored) {}
        return clean;
    }

    private TextView sectionTitle(String title) {
        TextView t = text(title, 13, accentColor(), true);
        t.setLetterSpacing(0.08f);
        return t;
    }
    private void refreshWebSettings(boolean reload) {
        for (BrowserTab tab : tabs) {
            WebSettings st = tab.web.getSettings();
            st.setJavaScriptEnabled(prefs.getBoolean("javascript", true) && !siteFlag(tab.url, "js_off"));
            st.setLoadsImagesAutomatically(!prefs.getBoolean("no_images", false) && !prefs.getBoolean("data_saver", false) && !siteFlag(tab.url, "images_off"));
            st.setJavaScriptCanOpenWindowsAutomatically(!prefs.getBoolean("block_popups", true));
            st.setTextZoom(prefs.getInt("text_zoom", 100));
            applyUserAgent(tab.web, tab.url);
            CookieManager.getInstance().setAcceptThirdPartyCookies(tab.web, prefs.getBoolean("third_party_cookies", false) || siteFlag(tab.url, "cookies_on"));
        }
        if (reload && currentWeb() != null && !isHome(currentTabObj().url)) currentWeb().reload();
    }
    private void toggleDesktop() {
        boolean next = !prefs.getBoolean("desktop", false);
        prefs.edit().putBoolean("desktop", next).apply(); refreshWebSettings(true); closeOverlay();
        toast(next ? "Mode Desktop aktif" : "Mode Desktop mati");
    }
    private void toggleNoImages() {
        boolean next = !prefs.getBoolean("no_images", false);
        prefs.edit().putBoolean("no_images", next).apply(); refreshWebSettings(true); closeOverlay();
        toast(next ? "Tanpa Gambar aktif" : "Gambar ditampilkan");
    }
    private void togglePageNight() {
        boolean next = !prefs.getBoolean("page_night", false);
        prefs.edit().putBoolean("page_night", next).apply(); closeOverlay();
        if (currentWeb() != null) currentWeb().reload();
        toast(next ? "Mode Malam aktif" : "Mode Malam mati");
    }
    private void toggleFullscreen() {
        boolean next = !prefs.getBoolean("fullscreen", false);
        prefs.edit().putBoolean("fullscreen", next).apply();
        if (toolbarView != null) toolbarView.setVisibility(next ? View.GONE : View.VISIBLE);
        closeOverlay(); toast(next ? "Layar penuh aktif. Tekan Kembali untuk menampilkan bilah alat." : "Layar penuh mati");
    }
    private void cycleTextZoom() {
        int cur = prefs.getInt("text_zoom", 100);
        int next = cur >= 150 ? 80 : cur + 10;
        prefs.edit().putInt("text_zoom", next).apply(); refreshWebSettings(false); showSettings();
    }
    private String orientationLabel() { String o=prefs.getString("orientation","auto"); return "portrait".equals(o)?"Potret":"landscape".equals(o)?"Lanskap":"Otomatis"; }
    private void cycleOrientation() {
        String o=prefs.getString("orientation","auto");
        String next="auto".equals(o)?"portrait":"portrait".equals(o)?"landscape":"auto";
        prefs.edit().putString("orientation",next).apply(); applyOrientation(); showSettings();
    }
    private void applyOrientation() {
        String o=prefs.getString("orientation","auto");
        setRequestedOrientation("portrait".equals(o)?ActivityInfo.SCREEN_ORIENTATION_PORTRAIT:"landscape".equals(o)?ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE:ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);
    }
    private boolean handleSpecialUrl(String url) {
        if (url == null) return false;
        if (url.startsWith(HOME_URL + "atur-pintasan")) { runOnUiThread(this::showShortcutSettings); return true; }
        if (url.startsWith(HOME_URL + "tambah-pintasan")) { runOnUiThread(() -> showShortcutEditor(null)); return true; }
        if (url.startsWith(HOME_URL + "suara")) { runOnUiThread(this::voiceSearch); return true; }
        if (url.startsWith(HOME_URL + "lensa")) { runOnUiThread(this::scanQr); return true; }
        return false;
    }
    private String stripTrackingParams(String url) {
        if (url == null || !url.contains("?")) return url;
        try {
            Uri uri = Uri.parse(url);
            Uri.Builder b = uri.buildUpon().clearQuery();
            for (String name : uri.getQueryParameterNames()) {
                String n = name.toLowerCase(Locale.ROOT);
                if (n.startsWith("utm_") || n.equals("fbclid") || n.equals("gclid") || n.equals("msclkid") || n.equals("mc_cid") || n.equals("mc_eid") || n.equals("igshid")) continue;
                for (String val : uri.getQueryParameters(name)) b.appendQueryParameter(name, val);
            }
            return b.build().toString();
        } catch (Exception e) { return url; }
    }
    private String hostOf(String url) { try { String h=Uri.parse(url).getHost(); return h==null?"":h.toLowerCase(Locale.ROOT); } catch(Exception e){ return ""; } }
    private boolean siteFlag(String url, String flag) {
        String host=hostOf(url); if(host.isEmpty()) return false;
        return prefs.getStringSet("site_"+flag, new HashSet<>()).contains(host);
    }
    private void setSiteFlag(String url, String flag, boolean on) {
        String host=hostOf(url); if(host.isEmpty()) return;
        Set<String> set=new HashSet<>(prefs.getStringSet("site_"+flag,new HashSet<>()));
        if(on) set.add(host); else set.remove(host);
        prefs.edit().putStringSet("site_"+flag,set).apply();
    }
    private void applySiteSettings(BrowserTab tab, String url) {
        WebSettings st=tab.web.getSettings();
        st.setJavaScriptEnabled(prefs.getBoolean("javascript",true) && !siteFlag(url,"js_off"));
        st.setLoadsImagesAutomatically(!prefs.getBoolean("no_images",false) && !prefs.getBoolean("data_saver",false) && !siteFlag(url,"images_off"));
        applyUserAgent(tab.web,url);
        CookieManager.getInstance().setAcceptThirdPartyCookies(tab.web,prefs.getBoolean("third_party_cookies",false)||siteFlag(url,"cookies_on"));
    }
    private void showSiteSettings() {
        BrowserTab t=currentTabObj();
        LinearLayout sheet=sheetBase("Pengaturan Situs");
        if (t==null || isHome(t.url)) { sheet.addView(text("Buka situs dulu untuk mengatur situs ini.",15,mutedColor(),false),matchWrap()); showOverlay(sheet,true); return; }
        sheet.addView(text(hostOf(t.url),14,accentColor(),true),matchWrap());
        sheet.addView(toggleRow(R.drawable.ic_shield,"Blokir iklan di situs ini","Matikan bila login atau halaman rusak",!siteFlag(t.url,"adblock_off"),c->{setSiteFlag(t.url,"adblock_off",!c); if(currentWeb()!=null)currentWeb().reload();}),matchWrapTop(10));
        sheet.addView(toggleRow(R.drawable.ic_desktop,"Mode Desktop situs ini","Agen pengguna komputer untuk situs ini",siteFlag(t.url,"desktop"),c->{setSiteFlag(t.url,"desktop",c); refreshWebSettings(true);}),matchWrapTop(10));
        sheet.addView(toggleRow(R.drawable.ic_code,"JavaScript situs ini","Matikan untuk halaman yang berat",!siteFlag(t.url,"js_off"),c->{setSiteFlag(t.url,"js_off",!c); refreshWebSettings(true);}),matchWrapTop(10));
        sheet.addView(toggleRow(R.drawable.ic_image,"Gambar situs ini","Matikan untuk hemat data",!siteFlag(t.url,"images_off"),c->{setSiteFlag(t.url,"images_off",!c); refreshWebSettings(true);}),matchWrapTop(10));
        sheet.addView(toggleRow(R.drawable.ic_lock,"Kuki pihak ketiga situs ini","Izinkan hanya untuk situs ini",siteFlag(t.url,"cookies_on"),c->{setSiteFlag(t.url,"cookies_on",c); refreshWebSettings(true);}),matchWrapTop(10));
        sheet.addView(actionButton("Hapus data situs ini",false,v->{
            String host=hostOf(t.url);
            CookieManager.getInstance().setCookie(t.url,"");
            t.web.clearCache(true); t.web.clearHistory(); t.web.clearFormData();
            List<LinkItem> h=loadItems("history"); h.removeIf(i->host.equals(hostOf(i.url))); saveItems("history",h);
            toast("Data situs ini dihapus"); closeOverlay();
        }),matchWrapTop(14));
        showOverlay(sheet,true);
    }
    private void showPermissionPrompt(String host, boolean geo) {
        LinearLayout sheet=sheetBase("Izin Situs");
        sheet.addView(text(host+" meminta izin "+(geo?"lokasi":"kamera/mikrofon")+".",15,primaryTextColor(),false),matchWrap());
        LinearLayout actions=row();
        actions.addView(actionButton("Tolak",false,v->{ resolvePermission(false); closeOverlay(); }),weightParams());
        actions.addView(actionButton("Izinkan",true,v->{ resolvePermission(true); closeOverlay(); }),weightParams());
        sheet.addView(actions,matchWrapTop(16));
        sheet.addView(actionButton("Izinkan dan ingat",false,v->{
            Set<String> set=new HashSet<>(prefs.getStringSet("site_permissions",new HashSet<>())); set.add(host);
            prefs.edit().putStringSet("site_permissions",set).apply(); resolvePermission(true); closeOverlay();
        }),matchWrapTop(10));
        showOverlay(sheet,true);
    }
    private void resolvePermission(boolean allow) {
        if (pendingPermission!=null) { if(allow) pendingPermission.grant(pendingPermission.getResources()); else pendingPermission.deny(); pendingPermission=null; }
        if (pendingGeoCallback!=null) { pendingGeoCallback.invoke(pendingGeoOrigin,allow,false); pendingGeoCallback=null; pendingGeoOrigin=null; }
    }
    private void injectPageTools(BrowserTab tab) {
        if (isHome(tab.url)) return;
        String js="(function(){try{var out=[];document.querySelectorAll('video,audio,source').forEach(function(e){var u=e.currentSrc||e.src;if(u&&out.indexOf(u)<0)out.push(u)});return JSON.stringify(out.slice(0,30));}catch(e){return '[]'}})()";
        tab.web.evaluateJavascript(js, value -> {
            try {
                String clean=value==null?"[]":value;
                if(clean.startsWith("\"")) clean=new JSONArray("["+clean+"]").getString(0);
                JSONArray arr=new JSONArray(clean); tab.mediaUrls.clear();
                for(int i=0;i<arr.length();i++) tab.mediaUrls.add(arr.getString(i));
            } catch(Exception ignored){}
        });
        if (prefs.getBoolean("page_night",false)) {
            tab.web.evaluateJavascript("(function(){var s=document.createElement('style');s.textContent='html{filter:invert(1) hue-rotate(180deg);background:#000}img,video,canvas,picture{filter:invert(1) hue-rotate(180deg)}';document.documentElement.appendChild(s)})()",null);
        }
        for (JSONObject script : loadScripts()) {
            if (script.optBoolean("enabled",true)) tab.web.evaluateJavascript(script.optString("code",""),null);
        }
    }
    private void copyText(String value, String message) {
        if (value==null||value.isEmpty()) { toast("Tidak ada yang disalin"); return; }
        ClipboardManager cm=(ClipboardManager)getSystemService(CLIPBOARD_SERVICE);
        if(cm!=null) cm.setPrimaryClip(ClipData.newPlainText("Mid Browser",value));
        toast(message);
    }
    private void showLinkActions(String url, boolean image) {
        LinearLayout sheet=sheetBase(image?"Gambar":"Tautan");
        sheet.addView(text(displayUrl(url),13,mutedColor(),false),matchWrap());
        sheet.addView(menuRow(R.drawable.ic_plus,"Buka di tab baru","",v->{closeOverlay();addTab(url,true);}),matchWrapTop(10));
        sheet.addView(menuRow(R.drawable.ic_private,"Buka di tab penyamaran","",v->{closeOverlay();addTab(url,true,true);}),matchWrapTop(8));
        sheet.addView(menuRow(R.drawable.ic_copy,"Salin tautan","",v->{closeOverlay();copyText(url,"Tautan disalin");}),matchWrapTop(8));
        sheet.addView(menuRow(R.drawable.ic_download,image?"Unduh gambar":"Unduh tautan","",v->{closeOverlay();startDownload(url,null,null,image?"image/*":null);}),matchWrapTop(8));
        sheet.addView(menuRow(R.drawable.ic_share,"Bagikan","",v->{closeOverlay();Intent i=new Intent(Intent.ACTION_SEND);i.setType("text/plain");i.putExtra(Intent.EXTRA_TEXT,url);startActivity(Intent.createChooser(i,"Bagikan"));}),matchWrapTop(8));
        showOverlay(sheet,true);
    }
    private void showTabGroupEditor(int index, boolean incognitoOnly, String query) {
        BrowserTab tab=tabs.get(index);
        LinearLayout sheet=sheetBase("Grup Tab");
        EditText input=inputField("Nama grup, kosongkan untuk tanpa grup"); input.setText(tab.group);
        sheet.addView(input,matchWrap());
        LinearLayout actions=row();
        actions.addView(actionButton("Batal",false,v->showTabs(incognitoOnly,query)),weightParams());
        actions.addView(actionButton("Simpan",true,v->{tab.group=input.getText().toString().trim();saveTabs();showTabs(incognitoOnly,query);}),weightParams());
        sheet.addView(actions,matchWrapTop(12)); showOverlay(sheet,true);
    }
    // Pintasan beranda
    private List<LinkItem> loadShortcuts() {
        if (!prefs.contains("shortcuts")) {
            List<LinkItem> d=new ArrayList<>();
            d.add(new LinkItem("Google","https://www.google.com",0)); d.add(new LinkItem("YouTube","https://m.youtube.com",0));
            d.add(new LinkItem("GitHub","https://github.com",0)); d.add(new LinkItem("Wikipedia","https://id.wikipedia.org",0));
            d.add(new LinkItem("Spotify","https://open.spotify.com",0)); d.add(new LinkItem("Gmail","https://mail.google.com",0));
            d.add(new LinkItem("Peta","https://maps.google.com",0)); d.add(new LinkItem("Berita","https://news.google.com",0));
            return d;
        }
        return loadItems("shortcuts");
    }
    private String homeShortcutsHtml() {
        StringBuilder h=new StringBuilder();
        for (LinkItem i: loadShortcuts()) {
            h.append(shortcut(shortcutIconHtml(i),escapeHtml(i.title),escapeHtml(i.url)));
        }
        String plusColor = darkTheme ? "#FFFFFF" : "#111827";
        h.append(shortcut("<svg viewBox='0 0 24 24'><path d='M12 5v14M5 12h14' fill='none' stroke='"+plusColor+"' stroke-width='1.8' stroke-linecap='round'/></svg>","Tambah",HOME_URL+"tambah-pintasan"));
        return h.toString();
    }
    private void reloadHomeTabs() { for(BrowserTab t:tabs) if(isHome(t.url)) loadUrl(t,HOME_URL); }
    private void showShortcutSettings() {
        List<LinkItem> items=loadShortcuts();
        LinearLayout sheet=sheetBase("Pintasan Beranda");
        sheet.addView(actionButton("＋ Tambah pintasan",true,v->showShortcutEditor(null)),matchWrap());
        for(int i=0;i<items.size();i++){
            final int index=i; LinkItem item=items.get(i);
            LinearLayout card=row(); card.setPadding(dp(12),dp(10),dp(6),dp(10)); card.setBackground(round(cardColor(),20,borderColor(),1));
            LinearLayout labels=new LinearLayout(this); labels.setOrientation(LinearLayout.VERTICAL);
            labels.addView(text(item.title,15,primaryTextColor(),false)); labels.addView(text(displayUrl(item.url),12,mutedColor(),false));
            card.addView(labels,new LinearLayout.LayoutParams(0,-2,1f));
            ImageButton up=iconButton(R.drawable.ic_back,"Naik"); up.setRotation(90); up.setOnClickListener(v->{if(index>0){items.remove(index);items.add(index-1,item);saveItems("shortcuts",items);reloadHomeTabs();showShortcutSettings();}});
            card.addView(up,new LinearLayout.LayoutParams(dp(38),dp(42)));
            ImageButton edit=iconButton(R.drawable.ic_edit,"Ubah"); edit.setOnClickListener(v->showShortcutEditor(item)); card.addView(edit,new LinearLayout.LayoutParams(dp(38),dp(42)));
            ImageButton del=iconButton(R.drawable.ic_trash,"Hapus"); del.setOnClickListener(v->{items.remove(index);saveItems("shortcuts",items);reloadHomeTabs();showShortcutSettings();}); card.addView(del,new LinearLayout.LayoutParams(dp(38),dp(42)));
            sheet.addView(card,matchWrapTop(10));
        }
        sheet.addView(actionButton("Atur ulang bawaan",false,v->{prefs.edit().remove("shortcuts").apply();reloadHomeTabs();showShortcutSettings();}),matchWrapTop(14));
        showOverlay(sheet,true);
    }
    private void showShortcutEditor(LinkItem existing) {
        LinearLayout sheet=sheetBase(existing==null?"Tambah Pintasan":"Ubah Pintasan");
        EditText name=inputField("Nama"); EditText url=inputField("Alamat situs");
        if(existing!=null){name.setText(existing.title);url.setText(existing.url);}
        sheet.addView(name,matchWrap()); sheet.addView(url,matchWrapTop(10));
        LinearLayout actions=row();
        actions.addView(actionButton("Batal",false,v->showShortcutSettings()),weightParams());
        actions.addView(actionButton("Simpan",true,v->{
            String n=name.getText().toString().trim(), u=normalizeInput(url.getText().toString());
            if(n.isEmpty()||url.getText().toString().trim().isEmpty()){toast("Isi nama dan alamat");return;}
            List<LinkItem> items=loadShortcuts();
            if(existing==null) items.add(new LinkItem(n,u,System.currentTimeMillis()));
            else for(LinkItem i:items) if(i.url.equals(existing.url)&&i.title.equals(existing.title)){i.title=n;i.url=u;break;}
            saveItems("shortcuts",items); reloadHomeTabs(); showShortcutSettings();
        }),weightParams());
        sheet.addView(actions,matchWrapTop(12)); showOverlay(sheet,true);
    }
    private String wallpaperDataUri() {
        File f=new File(getFilesDir(),"wallpaper.jpg"); if(!f.exists()) { wallpaperCache=null; wallpaperCacheStamp=-1; return ""; }
        long stamp=f.lastModified()*31+f.length();
        if(wallpaperCache!=null && wallpaperCacheStamp==stamp) return wallpaperCache;
        try { byte[] bytes=java.nio.file.Files.readAllBytes(f.toPath()); wallpaperCache="data:image/jpeg;base64,"+Base64.encodeToString(bytes,Base64.NO_WRAP); wallpaperCacheStamp=stamp; return wallpaperCache; }
        catch(Exception e){return "";}
    }
    private void showWallpaperSettings() {
        LinearLayout sheet=sheetBase("Wallpaper Beranda");
        sheet.addView(actionButton("Pilih gambar",true,v->{Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.setType("image/*");startActivityForResult(i,77);}),matchWrap());
        sheet.addView(actionButton("Hapus wallpaper",false,v->{new File(getFilesDir(),"wallpaper.jpg").delete();reloadHomeTabs();showSettings();}),matchWrapTop(10));
        showOverlay(sheet,true);
    }
    private void showHomepageSettings() {
        LinearLayout sheet=sheetBase("Halaman Awal");
        EditText input=inputField("Kosongkan untuk beranda Mid Browser"); input.setText(prefs.getString("homepage_url",""));
        sheet.addView(input,matchWrap());
        LinearLayout actions=row();
        actions.addView(actionButton("Bawaan",false,v->{prefs.edit().remove("homepage_url").apply();showSettings();}),weightParams());
        actions.addView(actionButton("Simpan",true,v->{prefs.edit().putString("homepage_url",input.getText().toString().trim()).apply();showSettings();}),weightParams());
        sheet.addView(actions,matchWrapTop(12)); showOverlay(sheet,true);
    }
    private void showSearchEngineSettings() {
        LinearLayout sheet=sheetBase("Mesin Pencari");
        String[][] engines={{"google","Google"},{"duckduckgo","DuckDuckGo"},{"bing","Bing"},{"brave","Brave"},{"yandex","Yandex"}};
        for(String[] e:engines) sheet.addView(menuRow(R.drawable.ic_search,e[1],e[0].equals(prefs.getString("search_engine","google"))?"Dipakai":"",v->{prefs.edit().putString("search_engine",e[0]).apply();reloadHomeTabs();showSettings();}),matchWrapTop(8));
        sheet.addView(sectionTitle("Khusus"),matchWrapTop(16));
        EditText name=inputField("Nama mesin pencari"); name.setText(prefs.getString("search_custom_name",""));
        EditText tpl=inputField("Alamat dengan %s, contoh https://contoh.com/cari?q=%s"); tpl.setText(prefs.getString("search_custom_url",""));
        sheet.addView(name,matchWrapTop(8)); sheet.addView(tpl,matchWrapTop(8));
        sheet.addView(actionButton("Simpan dan pakai khusus",true,v->{
            if(!tpl.getText().toString().contains("%s")){toast("Alamat harus berisi %s");return;}
            prefs.edit().putString("search_engine","custom").putString("search_custom_name",name.getText().toString().trim()).putString("search_custom_url",tpl.getText().toString().trim()).apply();
            reloadHomeTabs(); showSettings();
        }),matchWrapTop(10));
        showOverlay(sheet,true);
    }
    private void showUserAgentSettings() {
        LinearLayout sheet=sheetBase("Agen Pengguna");
        String[][] uas={{"default","Bawaan"},{"desktop","Komputer"},{"android","Android"},{"iphone","iPhone"}};
        for(String[] u:uas) sheet.addView(menuRow(R.drawable.ic_globe,u[1],u[0].equals(prefs.getString("user_agent","default"))?"Dipakai":"",v->{prefs.edit().putString("user_agent",u[0]).apply();refreshWebSettings(true);showSettings();}),matchWrapTop(8));
        EditText custom=inputField("Agen pengguna khusus"); custom.setText(prefs.getString("user_agent_custom",""));
        sheet.addView(custom,matchWrapTop(12));
        sheet.addView(actionButton("Simpan khusus",true,v->{prefs.edit().putString("user_agent","custom").putString("user_agent_custom",custom.getText().toString().trim()).apply();refreshWebSettings(true);showSettings();}),matchWrapTop(10));
        showOverlay(sheet,true);
    }
    private void showAccentSettings() {
        LinearLayout sheet=sheetBase("Warna Aksen");
        String[][] colors={{"blue","Biru"},{"cyan","Sian"},{"violet","Ungu"},{"green","Hijau"}};
        for(String[] c:colors) sheet.addView(menuRow(R.drawable.ic_theme,c[1],c[0].equals(prefs.getString("accent","blue"))?"Dipakai":"",v->{prefs.edit().putString("accent",c[0]).apply();rebuildUiPreservingTabs();showSettings();}),matchWrapTop(8));
        showOverlay(sheet,true);
    }
    private void showAdFilterSettings() {
        LinearLayout sheet=sheetBase("Filter Iklan Khusus");
        sheet.addView(text("Satu alamat per baris, contoh iklan.contoh.com",13,mutedColor(),false),matchWrap());
        EditText input=new EditText(this); input.setTextColor(primaryTextColor()); input.setHintTextColor(mutedColor());
        input.setHint("iklan.contoh.com"); input.setMinLines(5); input.setGravity(Gravity.TOP);
        input.setPadding(dp(16),dp(14),dp(16),dp(14)); input.setBackground(round(surfaceColor(),20,borderColor(),1));
        input.setText(String.join("\n",prefs.getStringSet("ad_custom_hosts",new HashSet<>())));
        sheet.addView(input,matchWrapTop(10));
        sheet.addView(actionButton("Simpan",true,v->{
            Set<String> set=new HashSet<>(); for(String line:input.getText().toString().split("\\n")){String h=line.trim().toLowerCase(Locale.ROOT);if(!h.isEmpty())set.add(h);}
            prefs.edit().putStringSet("ad_custom_hosts",set).apply(); toast("Filter disimpan"); showSettings();
        }),matchWrapTop(12));
        showOverlay(sheet,true);
    }
    private void showBookmarkEditor(LinkItem item) {
        LinearLayout sheet=sheetBase("Ubah Penanda");
        EditText title=inputField("Judul"); title.setText(item.title);
        EditText url=inputField("Alamat"); url.setText(item.url);
        EditText folder=inputField("Folder"); folder.setText(item.folder);
        sheet.addView(title,matchWrap()); sheet.addView(url,matchWrapTop(10)); sheet.addView(folder,matchWrapTop(10));
        LinearLayout actions=row();
        actions.addView(actionButton("Batal",false,v->showLinkList(true)),weightParams());
        actions.addView(actionButton("Simpan",true,v->{
            List<LinkItem> items=loadItems("bookmarks");
            for(LinkItem i:items) if(i.url.equals(item.url)){i.title=title.getText().toString().trim();i.url=normalizeInput(url.getText().toString());i.folder=folder.getText().toString().trim().isEmpty()?"Umum":folder.getText().toString().trim();}
            saveItems("bookmarks",items); showLinkList(true);
        }),weightParams());
        sheet.addView(actions,matchWrapTop(12)); showOverlay(sheet,true);
    }
    private void exportBookmarks() {
        Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT); i.addCategory(Intent.CATEGORY_OPENABLE); i.setType("application/json"); i.putExtra(Intent.EXTRA_TITLE,"penanda-mid-browser.json");
        pendingImportKind=1; startActivityForResult(i,88);
    }
    private void importBookmarks() {
        Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT); i.addCategory(Intent.CATEGORY_OPENABLE); i.setType("*/*");
        pendingImportKind=2; startActivityForResult(i,88);
    }
    private void showBackupSettings() {
        LinearLayout sheet=sheetBase("Cadangan Pengaturan");
        sheet.addView(text("Cadangan berisi pengaturan, penanda, pintasan, dan profil proksi. Kata sandi tidak disimpan.",14,mutedColor(),false),matchWrap());
        sheet.addView(actionButton("Ekspor cadangan",true,v->{Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.setType("application/json");i.putExtra(Intent.EXTRA_TITLE,"cadangan-mid-browser.json");pendingImportKind=3;startActivityForResult(i,88);}),matchWrapTop(12));
        sheet.addView(actionButton("Impor cadangan",false,v->{Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.setType("*/*");pendingImportKind=4;startActivityForResult(i,88);}),matchWrapTop(10));
        showOverlay(sheet,true);
    }
    private String backupJson() {
        try { JSONObject o=new JSONObject();
            for(java.util.Map.Entry<String,?> e:prefs.getAll().entrySet()){
                Object v=e.getValue();
                if(v instanceof Set) o.put(e.getKey(),new JSONArray((Set<?>)v));
                else o.put(e.getKey(),v);
            }
            return o.toString(2);
        } catch(Exception e){return "{}";}
    }
    private void restoreBackup(String json) {
        try { JSONObject o=new JSONObject(json); SharedPreferences.Editor ed=prefs.edit();
            java.util.Iterator<String> keys=o.keys();
            while(keys.hasNext()){String k=keys.next();Object v=o.get(k);
                if(v instanceof Boolean)ed.putBoolean(k,(Boolean)v);
                else if(v instanceof Integer)ed.putInt(k,(Integer)v);
                else if(v instanceof Long)ed.putLong(k,(Long)v);
                else if(v instanceof JSONArray){Set<String> set=new HashSet<>();JSONArray a=(JSONArray)v;for(int i=0;i<a.length();i++)set.add(a.optString(i));ed.putStringSet(k,set);}
                else ed.putString(k,String.valueOf(v));
            }
            ed.apply(); darkTheme=resolveDarkTheme(); rebuildUiPreservingTabs(); applyProxyFromPrefs(false); toast("Cadangan dipulihkan");
        } catch(Exception e){toast("Berkas cadangan tidak valid");}
    }
    private static class DownloadItem {
        long id; String title; int status; long done; long total; String mime; String localUri;
    }

    // Query DownloadManager di background: query tanpa filter + bangun kartu
    // di UI thread adalah penyebab ANR ("tidak menanggapi") saat menu unduhan dibuka.
    private void showDownloads() {
        LinearLayout sheet=sheetBase("Unduhan");
        sheet.addView(text("Memuat unduhan\u2026",15,mutedColor(),false),matchWrapTop(16));
        showOverlay(sheet,true);
        Executors.newSingleThreadExecutor().execute(() -> {
            List<DownloadItem> items=new ArrayList<>();
            DownloadManager manager=(DownloadManager)getSystemService(DOWNLOAD_SERVICE);
            if(manager!=null){
                try(Cursor c=manager.query(new DownloadManager.Query())){
                    int idCol=c.getColumnIndexOrThrow(DownloadManager.COLUMN_ID);
                    int titleCol=c.getColumnIndex(DownloadManager.COLUMN_TITLE);
                    int statusCol=c.getColumnIndex(DownloadManager.COLUMN_STATUS);
                    int doneCol=c.getColumnIndex(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR);
                    int totalCol=c.getColumnIndex(DownloadManager.COLUMN_TOTAL_SIZE_BYTES);
                    int mimeCol=c.getColumnIndex(DownloadManager.COLUMN_MEDIA_TYPE);
                    int uriCol=c.getColumnIndex(DownloadManager.COLUMN_LOCAL_URI);
                    while(c.moveToNext() && items.size()<200){
                        DownloadItem item=new DownloadItem();
                        item.id=c.getLong(idCol);
                        item.title=titleCol>=0?c.getString(titleCol):null;
                        item.status=statusCol>=0?c.getInt(statusCol):0;
                        item.done=doneCol>=0?c.getLong(doneCol):0;
                        item.total=totalCol>=0?c.getLong(totalCol):-1;
                        item.mime=mimeCol>=0?c.getString(mimeCol):null;
                        item.localUri=uriCol>=0?c.getString(uriCol):null;
                        items.add(item);
                    }
                }catch(Exception ignored){}
            }
            // Terbaru dulu, batasi yang ditampilkan supaya UI tetap ringan.
            java.util.Collections.reverse(items);
            if(items.size()>50) items=new ArrayList<>(items.subList(0,50));
            final List<DownloadItem> shown=items;
            runOnUiThread(() -> { if(!isFinishing()) renderDownloads(shown); });
        });
    }

    private void renderDownloads(List<DownloadItem> items) {
        LinearLayout sheet=sheetBase("Unduhan");
        for(DownloadItem item:items){
            String statusText=item.status==DownloadManager.STATUS_SUCCESSFUL?"Selesai":item.status==DownloadManager.STATUS_RUNNING?"Mengunduh "+(item.total>0?(item.done*100/item.total)+"%":""):item.status==DownloadManager.STATUS_PAUSED?"Jeda":item.status==DownloadManager.STATUS_FAILED?"Gagal":"Menunggu";
            LinearLayout card=row();card.setPadding(dp(12),dp(10),dp(6),dp(10));card.setBackground(round(cardColor(),20,borderColor(),1));
            LinearLayout labels=new LinearLayout(this);labels.setOrientation(LinearLayout.VERTICAL);
            TextView tt=text(item.title==null?"Unduhan":item.title,15,primaryTextColor(),false);tt.setSingleLine(true);tt.setEllipsize(android.text.TextUtils.TruncateAt.END);
            labels.addView(tt);labels.addView(text(statusText,12,mutedColor(),false));
            card.addView(labels,new LinearLayout.LayoutParams(0,-2,1f));
            ImageButton del=iconButton(R.drawable.ic_trash,"Hapus unduhan");
            del.setOnClickListener(v->{
                Executors.newSingleThreadExecutor().execute(() -> {
                    DownloadManager manager=(DownloadManager)getSystemService(DOWNLOAD_SERVICE);
                    if(manager!=null) manager.remove(item.id);
                    runOnUiThread(this::showDownloads);
                });
            });
            card.addView(del,new LinearLayout.LayoutParams(dp(42),dp(42)));
            card.setOnClickListener(v->openDownload(item));
            sheet.addView(card,matchWrapTop(10));
        }
        if(items.isEmpty())sheet.addView(text("Belum ada unduhan",15,mutedColor(),false),matchWrapTop(20));
        sheet.addView(text("Ketuk unduhan yang selesai untuk membukanya. Jeda dan lanjut mengikuti pengelola unduhan Android.",12,mutedColor(),false),matchWrapTop(12));
        showOverlay(sheet,true);
    }

    private void openDownload(DownloadItem item) {
        if(item.status!=DownloadManager.STATUS_SUCCESSFUL){ toast("Unduhan belum selesai"); return; }
        Executors.newSingleThreadExecutor().execute(() -> {
            DownloadManager manager=(DownloadManager)getSystemService(DOWNLOAD_SERVICE);
            Uri uri=null;
            if(manager!=null){ try{ uri=manager.getUriForDownloadedFile(item.id); }catch(Exception ignored){} }
            if(uri==null && item.localUri!=null && !item.localUri.isEmpty()) uri=Uri.parse(item.localUri);
            final Uri target=uri;
            runOnUiThread(() -> {
                if(target==null){ toast("Unduhan tidak bisa dibuka"); return; }
                String name=item.title==null?"":item.title.toLowerCase(Locale.ROOT);
                String type=item.mime;
                if(name.endsWith(".apk") || "application/vnd.android.package-archive".equals(type)) type="application/vnd.android.package-archive";
                if(type==null || type.isEmpty() || "application/octet-stream".equals(type)){
                    String guessed=android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(android.webkit.MimeTypeMap.getFileExtensionFromUrl(name));
                    type=guessed==null?"*/*":guessed;
                }
                Intent intent=new Intent(Intent.ACTION_VIEW);
                intent.setDataAndType(target,type);
                intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                intent.setClipData(ClipData.newRawUri("",target));
                try{ startActivity(intent); }
                catch(Exception e){
                    try{ startActivity(Intent.createChooser(intent,"Buka dengan")); }
                    catch(Exception e2){ toast("Tidak ada aplikasi untuk membuka berkas ini"); }
                }
            });
        });
    }
    private void showReader() {
        BrowserTab t=currentTabObj(); if(t==null||isHome(t.url)){toast("Buka halaman dulu");return;}
        closeOverlay();
        t.web.evaluateJavascript("(function(){var a=document.querySelector('article')||document.body;return a.innerText.slice(0,30000)})()",value->{
            String body=value==null?"":value;
            try{body=new JSONArray("["+body+"]").getString(0);}catch(Exception ignored){}
            String html="<!doctype html><html lang='id'><head><meta name='viewport' content='width=device-width,initial-scale=1'><style>body{margin:0;background:"+hex(bgColor())+";color:"+hex(primaryTextColor())+";font-family:serif;padding:28px 22px 90px;line-height:1.75;font-size:18px}h1{font-family:sans-serif;font-size:24px;line-height:1.3}</style></head><body><h1>"+escapeHtml(t.title)+"</h1><div>"+escapeHtml(body).replace("\n","<br>")+"</div></body></html>";
            t.web.loadDataWithBaseURL(t.url,html,"text/html","utf-8",t.url);
        });
    }
    private void showMediaList() {
        BrowserTab t=currentTabObj(); LinearLayout sheet=sheetBase("Deteksi Media");
        if(t==null||t.mediaUrls.isEmpty())sheet.addView(text("Tidak ada media terdeteksi di halaman ini",15,mutedColor(),false),matchWrap());
        else for(String url:t.mediaUrls)sheet.addView(menuRow(R.drawable.ic_media,displayUrl(url),"Unduh",v->{closeOverlay();startDownload(url,null,null,null);}),matchWrapTop(8));
        showOverlay(sheet,true);
    }
    private void savePageOffline() {
        BrowserTab t=currentTabObj(); if(t==null||isHome(t.url)){toast("Buka halaman dulu");return;}
        File dir=new File(getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS),"halaman"); dir.mkdirs();
        String name=(t.title==null?"halaman":t.title).replaceAll("[\\\\/:*?\"<>|]","_");
        File out=new File(dir,name+".mht");
        t.web.saveWebArchive(out.getAbsolutePath(),false,path->toast(path==null?"Halaman gagal disimpan":"Halaman disimpan untuk luring"));
    }
    private void savePdf() {
        BrowserTab t=currentTabObj(); if(t==null||isHome(t.url)){toast("Buka halaman dulu");return;}
        PrintManager pm=(PrintManager)getSystemService(PRINT_SERVICE);
        if(pm==null){toast("Cetak tidak tersedia");return;}
        PrintDocumentAdapter adapter=t.web.createPrintDocumentAdapter(t.title==null?"Mid Browser":t.title);
        pm.print(t.title==null?"Mid Browser":t.title,adapter,new PrintAttributes.Builder().build());
    }
    private void addToHomeScreen() {
        BrowserTab t=currentTabObj(); if(t==null||isHome(t.url)){toast("Buka situs dulu");return;}
        if(Build.VERSION.SDK_INT>=26){
            ShortcutManager sm=getSystemService(ShortcutManager.class);
            if(sm!=null&&sm.isRequestPinShortcutSupported()){
                Intent intent=new Intent(Intent.ACTION_VIEW,Uri.parse(t.url)); intent.setPackage(getPackageName());
                ShortcutInfo info=new ShortcutInfo.Builder(this,"situs-"+Math.abs(t.url.hashCode()))
                    .setShortLabel(t.title==null?displayUrl(t.url):t.title)
                    .setIcon(Icon.createWithResource(this,R.mipmap.ic_launcher))
                    .setIntent(intent).build();
                sm.requestPinShortcut(info,null); return;
            }
        }
        toast("Layar utama tidak mendukung pintasan");
    }
    private void voiceSearch() {
        try {
            Intent i = new Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            i.putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                    android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            i.putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE, "id-ID");
            i.putExtra(android.speech.RecognizerIntent.EXTRA_PROMPT, "Cari atau masukkan alamat");
            startActivityForResult(i, 98);
        } catch (Exception e) { toast("Pencarian suara tidak tersedia di perangkat ini"); }
    }
    private void scanQr() {
        try {
            Intent i=new Intent("com.google.zxing.client.android.SCAN");
            i.putExtra("SCAN_MODE","QR_CODE_MODE");
            startActivityForResult(i,99);
        } catch(Exception e){ toast("Pemindai QR tidak tersedia di perangkat ini"); }
    }
    private List<JSONObject> loadScripts() {
        List<JSONObject> out=new ArrayList<>();
        try{JSONArray a=new JSONArray(prefs.getString("user_scripts","[]"));for(int i=0;i<a.length();i++)out.add(a.getJSONObject(i));}catch(Exception ignored){}
        return out;
    }
    private void saveScripts(List<JSONObject> list){JSONArray a=new JSONArray();for(JSONObject o:list)a.put(o);prefs.edit().putString("user_scripts",a.toString()).apply();}
    private void showScripts() {
        LinearLayout sheet=sheetBase("Skrip Pengguna");
        sheet.addView(text("Hanya jalankan skrip buatanmu sendiri atau dari sumber tepercaya.",13,mutedColor(),false),matchWrap());
        sheet.addView(actionButton("＋ Tambah skrip",true,v->showScriptEditor(null)),matchWrapTop(10));
        List<JSONObject> scripts=loadScripts();
        for(JSONObject sc:scripts){
            LinearLayout card=row();card.setPadding(dp(12),dp(10),dp(6),dp(10));card.setBackground(round(cardColor(),20,borderColor(),1));
            LinearLayout labels=new LinearLayout(this);labels.setOrientation(LinearLayout.VERTICAL);
            labels.addView(text(sc.optString("name","Skrip"),15,primaryTextColor(),false));
            labels.addView(text(sc.optBoolean("enabled",true)?"Aktif":"Mati",12,mutedColor(),false));
            card.addView(labels,new LinearLayout.LayoutParams(0,-2,1f));
            ImageButton edit=iconButton(R.drawable.ic_edit,"Ubah skrip");edit.setOnClickListener(v->showScriptEditor(sc));card.addView(edit,new LinearLayout.LayoutParams(dp(40),dp(42)));
            ImageButton del=iconButton(R.drawable.ic_trash,"Hapus skrip");del.setOnClickListener(v->{scripts.remove(sc);saveScripts(scripts);showScripts();});card.addView(del,new LinearLayout.LayoutParams(dp(40),dp(42)));
            sheet.addView(card,matchWrapTop(10));
        }
        showOverlay(sheet,true);
    }
    private void showScriptEditor(JSONObject existing) {
        LinearLayout sheet=sheetBase(existing==null?"Tambah Skrip":"Ubah Skrip");
        EditText name=inputField("Nama skrip"); if(existing!=null)name.setText(existing.optString("name"));
        EditText code=new EditText(this); code.setTextColor(primaryTextColor()); code.setHintTextColor(mutedColor()); code.setHint("Kode JavaScript");
        code.setMinLines(6); code.setGravity(Gravity.TOP); code.setPadding(dp(16),dp(14),dp(16),dp(14));
        code.setBackground(round(surfaceColor(),20,borderColor(),1)); if(existing!=null)code.setText(existing.optString("code"));
        Switch enabled=new Switch(this); enabled.setText("Aktif"); enabled.setTextColor(primaryTextColor());
        enabled.setChecked(existing==null||existing.optBoolean("enabled",true));
        sheet.addView(name,matchWrap()); sheet.addView(code,matchWrapTop(10)); sheet.addView(enabled,matchWrapTop(10));
        LinearLayout actions=row();
        actions.addView(actionButton("Batal",false,v->showScripts()),weightParams());
        actions.addView(actionButton("Simpan",true,v->{
            try{JSONObject o=existing==null?new JSONObject():existing;o.put("name",name.getText().toString().trim().isEmpty()?"Skrip":name.getText().toString().trim());o.put("code",code.getText().toString());o.put("enabled",enabled.isChecked());
            List<JSONObject> list=loadScripts(); if(existing==null)list.add(o); else {list.removeIf(x->x.optString("name").equals(existing.optString("name")));list.add(o);}
            saveScripts(list); showScripts();}catch(Exception e){toast("Skrip gagal disimpan");}
        }),weightParams());
        sheet.addView(actions,matchWrapTop(12)); showOverlay(sheet,true);
    }
    private List<JSONObject> loadProxyProfiles() {
        List<JSONObject> out=new ArrayList<>();
        try{JSONArray a=new JSONArray(prefs.getString("proxy_profiles","[]"));for(int i=0;i<a.length();i++)out.add(a.getJSONObject(i));}catch(Exception ignored){}
        return out;
    }
    private void saveProxyProfiles(List<JSONObject> list){JSONArray a=new JSONArray();for(JSONObject o:list)a.put(o);prefs.edit().putString("proxy_profiles",a.toString()).apply();}
    private void testProxyConnection(String host, String portText) {
        int port; try{port=Integer.parseInt(portText);}catch(Exception e){toast("Porta proksi tidak valid");return;}
        if(host.isEmpty()){toast("Isi alamat proksi dulu");return;}
        toast("Menguji koneksi proksi…");
        new Thread(()->{
            String result;
            try(Socket socket=new Socket()){socket.connect(new InetSocketAddress(host,port),5000);result="Proksi terhubung: "+host+":"+port;}
            catch(Exception e){result="Proksi tidak terhubung: "+host+":"+port;}
            String msg=result; runOnUiThread(()->toast(msg));
        }).start();
    }

    private LinearLayout sheetBase(String title) {
        LinearLayout sheet = new LinearLayout(this);
        sheet.setOrientation(LinearLayout.VERTICAL);
        sheet.setPadding(dp(22), dp(12), dp(22), dp(24));
        sheet.setBackground(roundTop(surfaceColor(), 32));
        View handle = new View(this);
        handle.setBackground(round(handleColor(), 4, handleColor(), 0));
        LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(dp(44), dp(5));
        hp.gravity = Gravity.CENTER_HORIZONTAL;
        hp.bottomMargin = dp(14);
        sheet.addView(handle, hp);
        LinearLayout header = row();
        TextView titleView = text(title, 20, primaryTextColor(), false);
        titleView.setSingleLine(true);
        titleView.setEllipsize(android.text.TextUtils.TruncateAt.END);
        header.addView(titleView, new LinearLayout.LayoutParams(0, -2, 1f));
        ImageButton close = iconButton(R.drawable.ic_close, "Tutup");
        close.setOnClickListener(v -> closeOverlay());
        header.addView(close, new LinearLayout.LayoutParams(dp(42), dp(42)));
        sheet.addView(header, matchWrap());
        return sheet;
    }

    private void showOverlay(LinearLayout sheet, boolean scrollable) {
        overlay.removeAllViews();
        overlay.setVisibility(View.VISIBLE);
        View dim = new View(this);
        dim.setBackgroundColor(darkTheme ? Color.argb(190, 0, 0, 0) : Color.argb(105, 15, 23, 42));
        dim.setOnClickListener(v -> closeOverlay());
        overlay.addView(dim, new FrameLayout.LayoutParams(-1, -1));

        View content = sheet;
        if (scrollable) {
            ScrollView scroll = new ScrollView(this);
            scroll.setFillViewport(false);
            scroll.addView(sheet, new ScrollView.LayoutParams(-1, -2));
            content = scroll;
        }
        int maxHeight = (int) (getResources().getDisplayMetrics().heightPixels * 0.82f);
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        final View contentView = content;
        contentView.setLayoutParams(p);
        overlay.addView(contentView, p);
        contentView.post(() -> {
            if (contentView.getHeight() > maxHeight) {
                FrameLayout.LayoutParams fixed = new FrameLayout.LayoutParams(-1, maxHeight, Gravity.BOTTOM);
                contentView.setLayoutParams(fixed);
            }
        });
    }

    private void closeOverlay() {
        overlay.removeAllViews();
        overlay.setVisibility(View.GONE);
        hideKeyboard();
    }

    private void hideKeyboard() {
        View focus = getCurrentFocus();
        if (focus != null) {
            InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
            if (imm != null) imm.hideSoftInputFromWindow(focus.getWindowToken(), 0);
        }
    }

    private LinearLayout gridAction(int iconRes, String label, View.OnClickListener listener) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setPadding(dp(2), dp(8), dp(2), dp(8));
        box.setContentDescription(label);
        FrameLayout circle = new FrameLayout(this);
        circle.setBackground(round(cardColor(), 999, borderColor(), 1));
        ImageView icon = new ImageView(this);
        icon.setImageResource(iconRes);
        icon.setColorFilter(primaryTextColor());
        FrameLayout.LayoutParams ip = new FrameLayout.LayoutParams(dp(25), dp(25), Gravity.CENTER);
        circle.addView(icon, ip);
        box.addView(circle, new LinearLayout.LayoutParams(dp(54), dp(54)));
        TextView text = text(label, 11, secondaryTextColor(), false);
        text.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(-1, -2);
        tp.topMargin = dp(7);
        box.addView(text, tp);
        box.setOnClickListener(listener);
        return box;
    }

    private LinearLayout menuRow(int iconRes, String label, String value, View.OnClickListener listener) {
        LinearLayout row = row();
        row.setPadding(dp(14), dp(14), dp(14), dp(14));
        row.setBackground(round(cardColor(), 20, borderColor(), 1));
        ImageView icon = new ImageView(this);
        icon.setImageResource(iconRes);
        icon.setColorFilter(accentColor());
        row.addView(icon, new LinearLayout.LayoutParams(dp(24), dp(24)));
        TextView text = text(label, 15, primaryTextColor(), false);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0, -2, 1f);
        tp.leftMargin = dp(12);
        row.addView(text, tp);
        if (value != null && !value.isEmpty()) {
            TextView v = text(value, 13, mutedColor(), false);
            v.setSingleLine(true);
            v.setEllipsize(android.text.TextUtils.TruncateAt.END);
            row.addView(v, new LinearLayout.LayoutParams(-2, -2));
        }
        row.setOnClickListener(listener);
        return row;
    }

    private interface ToggleListener { void onChanged(boolean checked); }

    private LinearLayout toggleRow(int iconRes, String label, String subtitle, boolean checked, ToggleListener listener) {
        LinearLayout row = row();
        row.setPadding(dp(14), dp(12), dp(14), dp(12));
        row.setBackground(round(cardColor(), 20, borderColor(), 1));
        ImageView icon = new ImageView(this);
        icon.setImageResource(iconRes);
        icon.setColorFilter(accentColor());
        row.addView(icon, new LinearLayout.LayoutParams(dp(24), dp(24)));
        LinearLayout labels = new LinearLayout(this);
        labels.setOrientation(LinearLayout.VERTICAL);
        labels.addView(text(label, 15, primaryTextColor(), false));
        labels.addView(text(subtitle, 12, mutedColor(), false));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
        lp.leftMargin = dp(12);
        row.addView(labels, lp);
        Switch sw = new Switch(this);
        sw.setThumbTintList(android.content.res.ColorStateList.valueOf(accentColor()));
        sw.setTrackTintList(android.content.res.ColorStateList.valueOf(borderColor()));
        sw.setChecked(checked);
        sw.setOnCheckedChangeListener((button, isChecked) -> listener.onChanged(isChecked));
        row.addView(sw, new LinearLayout.LayoutParams(-2, -2));
        row.setOnClickListener(v -> sw.setChecked(!sw.isChecked()));
        return row;
    }

    private TextView actionButton(String label, boolean primary, View.OnClickListener listener) {
        TextView button = text(label, 15, primary ? Color.WHITE : primaryTextColor(), true);
        button.setGravity(Gravity.CENTER);
        button.setPadding(dp(14), dp(14), dp(14), dp(14));
        button.setBackground(round(primary ? BLUE : cardColor(), 999, primary ? BLUE : borderColor(), 1));
        button.setOnClickListener(listener);
        return button;
    }

    private EditText inputField(String hint) {
        EditText input = new EditText(this);
        input.setHint(hint);
        input.setHintTextColor(mutedColor());
        input.setTextColor(primaryTextColor());
        input.setTextSize(16);
        input.setSingleLine(true);
        input.setPadding(dp(18), dp(14), dp(18), dp(14));
        input.setBackground(round(surfaceColor(), 999, borderColor(), 1));
        return input;
    }

    private ImageButton iconButton(int res, String description) {
        ImageButton button = new ImageButton(this);
        button.setImageResource(res);
        button.setColorFilter(primaryTextColor());
        button.setBackgroundColor(Color.TRANSPARENT);
        button.setContentDescription(description);
        button.setPadding(dp(10), dp(10), dp(10), dp(10));
        button.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        return button;
    }

    private TextView text(String value, int sp, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        view.setTextColor(color);
        view.setTypeface(Typeface.create("sans-serif", bold ? Typeface.BOLD : Typeface.NORMAL));
        if (sp >= 20) view.setLetterSpacing(0.02f);
        return view;
    }

    private LinearLayout row() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        return row;
    }

    private LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(-1, -2);
    }

    private LinearLayout.LayoutParams matchWrapTop(int topDp) {
        LinearLayout.LayoutParams p = matchWrap();
        p.topMargin = dp(topDp);
        return p;
    }

    private LinearLayout.LayoutParams weightParams() {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1f);
        p.leftMargin = dp(4);
        p.rightMargin = dp(4);
        return p;
    }

    private GradientDrawable round(int color, int radiusDp, int strokeColor, int strokeDp) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(radiusDp));
        if (strokeDp > 0) drawable.setStroke(dp(strokeDp), strokeColor);
        return drawable;
    }

    private GradientDrawable roundTop(int color, int radiusDp) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        float r = dp(radiusDp);
        drawable.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
        return drawable;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == 42 && fileCallback != null) {
            Uri[] result = WebChromeClient.FileChooserParams.parseResult(resultCode, data);
            fileCallback.onReceiveValue(result);
            fileCallback = null;
        }
        if (requestCode == 77 && resultCode == RESULT_OK && data != null && data.getData() != null) {
            try (InputStream in = getContentResolver().openInputStream(data.getData())) {
                Bitmap bmp = BitmapFactory.decodeStream(in);
                if (bmp != null) {
                    int max = 1080; float scale = Math.min(1f, (float) max / Math.max(bmp.getWidth(), bmp.getHeight()));
                    Bitmap scaled = Bitmap.createScaledBitmap(bmp, Math.max(1,(int)(bmp.getWidth()*scale)), Math.max(1,(int)(bmp.getHeight()*scale)), true);
                    try (FileOutputStream out = new FileOutputStream(new File(getFilesDir(), "wallpaper.jpg"))) { scaled.compress(Bitmap.CompressFormat.JPEG, 82, out); }
                    reloadHomeTabs(); toast("Wallpaper disimpan"); showSettings();
                }
            } catch (Exception e) { toast("Wallpaper gagal disimpan"); }
        }
        if (requestCode == 88 && resultCode == RESULT_OK && data != null && data.getData() != null) {
            try {
                if (pendingImportKind == 1 || pendingImportKind == 3) {
                    String content = pendingImportKind == 1 ? prefs.getString("bookmarks", "[]") : backupJson();
                    try (OutputStream out = getContentResolver().openOutputStream(data.getData())) { out.write(content.getBytes(StandardCharsets.UTF_8)); }
                    toast("Berkas diekspor");
                } else {
                    String content;
                    try (InputStream in = getContentResolver().openInputStream(data.getData())) {
                        ByteArrayOutputStream out = new ByteArrayOutputStream(); byte[] buf=new byte[8192]; int r;
                        while ((r=in.read(buf))!=-1) out.write(buf,0,r);
                        content = out.toString("UTF-8");
                    }
                    if (pendingImportKind == 2) {
                        JSONArray arr = new JSONArray(content); List<LinkItem> items = loadItems("bookmarks");
                        for (int i=0;i<arr.length();i++){JSONObject o=arr.getJSONObject(i);String u=o.optString("url");if(!u.isEmpty()&&!isBookmarked(u))items.add(new LinkItem(o.optString("title"),u,o.optLong("time",System.currentTimeMillis()),o.optString("folder","Umum")));}
                        saveItems("bookmarks", items); toast("Penanda diimpor"); showLinkList(true);
                    } else if (pendingImportKind == 4) restoreBackup(content);
                }
            } catch (Exception e) { toast("Berkas tidak bisa diproses"); }
            pendingImportKind = 0;
        }
        if (requestCode == 98 && resultCode == RESULT_OK && data != null) {
            java.util.ArrayList<String> heard = data.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS);
            if (heard != null && !heard.isEmpty() && currentTabObj() != null) loadUrl(currentTabObj(), normalizeInput(heard.get(0)));
        }
        if (requestCode == 99 && resultCode == RESULT_OK && data != null) {
            String contents = data.getStringExtra("SCAN_RESULT");
            if (contents != null && currentTabObj() != null) loadUrl(currentTabObj(), normalizeInput(contents));
        }
    }

    @Override
    public void onBackPressed() {
        if (customView != null) { if (customViewCallback != null) customViewCallback.onCustomViewHidden(); return; }
        if (prefs.getBoolean("fullscreen", false)) { prefs.edit().putBoolean("fullscreen", false).apply(); if (toolbarView != null) toolbarView.setVisibility(View.VISIBLE); return; }
        if (overlay != null && overlay.getVisibility() == View.VISIBLE) {
            closeOverlay();
            return;
        }
        WebView web = currentWeb();
        if (web != null && web.canGoBack()) web.goBack();
        else super.onBackPressed();
    }

    @Override
    protected void onPause() {
        saveTabs();
        for (BrowserTab tab : tabs) tab.web.onPause();
        super.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (webContainer == null || rootView == null) buildUi();
        if (tabs.isEmpty()) addTab(HOME_URL, true);
        else if (webContainer.getChildCount() == 0) rebuildUiPreservingTabs();
        for (BrowserTab tab : tabs) tab.web.onResume();
        if (rootView != null) rootView.setVisibility(View.VISIBLE);
        updateChrome();
    }

    @Override
    protected void onDestroy() {
        saveTabs();
        for (BrowserTab tab : tabs) {
            webContainer.removeView(tab.web);
            tab.web.destroy();
        }
        tabs.clear();
        super.onDestroy();
    }
}
