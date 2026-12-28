package store.freshkartbyarrays.arrays;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.ProgressDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.net.NetworkInfo;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Message;
import android.provider.Settings;
import android.view.DisplayCutout;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.webkit.CookieManager;
import android.webkit.PermissionRequest;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.HashMap;
import java.util.Map;

public class MainActivity extends Activity implements SensorEventListener {
    private static final String START_URL = "https://meter.freshkartbyarrays.store/out-of-office/";
    private static final String INTERNAL_HOST = "meter.freshkartbyarrays.store";
    private static final String GITHUB_REPO = "5ourav-dev/arrays-app";
    private static final String GITHUB_RELEASES_API = "https://api.github.com/repos/" + GITHUB_REPO + "/releases/latest";
    private static final int FILE_CHOOSER_REQ = 1001;
    private static final int INSTALL_PERM_REQ = 1002;
    private static final int CAMERA_PERM_REQ = 1003;

    private WebView webView;
    private ValueCallback<Uri[]> filePathCallback;
    private PermissionRequest pendingWebPermission;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private boolean pendingInstallAfterPermission = false;
    private int cutoutLeftDp = 0;
    private int cutoutRightDp = 0;
    private int cutoutTopDp = 0;
    private int cutoutBottomDp = 0;
    private SensorManager sensorManager;
    private Sensor tiltSensor;
    private float smoothGx = 0f;
    private float smoothGy = 0f;
    private long lastGyroPushMs = 0L;

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);

        Window win = getWindow();
        win.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
        win.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
        win.setStatusBarColor(Color.parseColor("#14100b"));
        win.setNavigationBarColor(Color.parseColor("#14100b"));
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            WindowManager.LayoutParams lp = win.getAttributes();
            lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            win.setAttributes(lp);
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            win.setDecorFitsSystemWindows(false);
        }

        FrameLayout rootContainer = new FrameLayout(this);
        rootContainer.setBackgroundColor(Color.parseColor("#14100b"));

        rootContainer.setOnApplyWindowInsetsListener((v, insets) -> {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                DisplayCutout cutout = insets.getDisplayCutout();
                if (cutout != null) {
                    float d = getResources().getDisplayMetrics().density;
                    cutoutLeftDp = Math.round(cutout.getSafeInsetLeft() / d);
                    cutoutRightDp = Math.round(cutout.getSafeInsetRight() / d);
                    cutoutTopDp = Math.round(cutout.getSafeInsetTop() / d);
                    cutoutBottomDp = Math.round(cutout.getSafeInsetBottom() / d);
                    if (webView != null) {
                        injectMobileScaleStyles(webView);
                    }
                }
            }
            return insets;
        });

        webView = new WebView(this);
        webView.setBackgroundColor(Color.parseColor("#14100b"));
        webView.setOverScrollMode(View.OVER_SCROLL_NEVER);
        rootContainer.addView(webView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
        ));
        setContentView(rootContainer);
        applyImmersiveMode();

        WebSettings s = webView.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(true);
        s.setSupportMultipleWindows(true);
        s.setJavaScriptCanOpenWindowsAutomatically(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(true);
        applyCacheMode();
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE);
        s.setBuiltInZoomControls(false);
        s.setDisplayZoomControls(false);
        s.setTextZoom(100);

        sensorManager = (SensorManager) getSystemService(SENSOR_SERVICE);
        if (sensorManager != null) {
            tiltSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
        }

        CookieManager cm = CookieManager.getInstance();
        cm.setAcceptCookie(true);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            cm.setAcceptThirdPartyCookies(webView, true);
        }

        webView.addJavascriptInterface(new Object() {
            @android.webkit.JavascriptInterface
            public void signInWithGoogle() {
                mainHandler.post(() -> NativeGoogleAuth.signIn(MainActivity.this, new NativeGoogleAuth.Callback() {
                    @Override
                    public void onSuccess(String idToken) {
                        String safe = JSONObject.quote(idToken);
                        webView.evaluateJavascript(
                                "window.__onNativeGoogleToken && window.__onNativeGoogleToken(" + safe + ");",
                                null
                        );
                    }

                    @Override
                    public void onError(String message) {
                        String safe = JSONObject.quote(message);
                        webView.evaluateJavascript(
                                "window.__onNativeGoogleError && window.__onNativeGoogleError(" + safe + ");",
                                null
                        );
                    }
                }));
            }

            @android.webkit.JavascriptInterface
            public void createPasskey(String requestJson) {
                mainHandler.post(() -> NativeGoogleAuth.createPasskey(MainActivity.this, requestJson, new NativeGoogleAuth.Callback() {
                    @Override
                    public void onSuccess(String responseJson) {
                        String safe = JSONObject.quote(responseJson);
                        webView.evaluateJavascript(
                                "window.__onNativePasskeyCreated && window.__onNativePasskeyCreated(" + safe + ");",
                                null
                        );
                    }

                    @Override
                    public void onError(String message) {
                        String safe = JSONObject.quote(message);
                        webView.evaluateJavascript(
                                "window.__onNativePasskeyError && window.__onNativePasskeyError(" + safe + ");",
                                null
                        );
                    }
                }));
            }

            @android.webkit.JavascriptInterface
            public void signInWithPasskey(String requestJson) {
                mainHandler.post(() -> NativeGoogleAuth.signInWithPasskey(MainActivity.this, requestJson, new NativeGoogleAuth.Callback() {
                    @Override
                    public void onSuccess(String responseJson) {
                        String safe = JSONObject.quote(responseJson);
                        webView.evaluateJavascript(
                                "window.__onNativePasskeyAuth && window.__onNativePasskeyAuth(" + safe + ");",
                                null
                        );
                    }

                    @Override
                    public void onError(String message) {
                        String safe = JSONObject.quote(message);
                        webView.evaluateJavascript(
                                "window.__onNativePasskeyError && window.__onNativePasskeyError(" + safe + ");",
                                null
                        );
                    }
                }));
            }
        }, "ArraysNativeAuth");

        // Native Android notification channel & JS bridge for all live updates
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            android.app.NotificationManager nm = (android.app.NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            if (nm != null) {
                android.app.NotificationChannel ch = new android.app.NotificationChannel(
                        "arrays_updates",
                        "Arrays' Updates",
                        android.app.NotificationManager.IMPORTANCE_HIGH
                );
                ch.setDescription("Chat replies, project updates, support alerts & app releases");
                nm.createNotificationChannel(ch);
            }
        }
        if (Build.VERSION.SDK_INT >= 33 &&
                checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 1004);
        }
        webView.addJavascriptInterface(new Object() {
            @android.webkit.JavascriptInterface
            public void show(String title, String body) {
                mainHandler.post(() -> {
                    android.app.NotificationManager nm = (android.app.NotificationManager) getSystemService(NOTIFICATION_SERVICE);
                    if (nm == null) return;
                    Intent open = new Intent(MainActivity.this, MainActivity.class);
                    open.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
                    android.app.PendingIntent pi = android.app.PendingIntent.getActivity(
                            MainActivity.this,
                            0,
                            open,
                            Build.VERSION.SDK_INT >= Build.VERSION_CODES.M
                                    ? android.app.PendingIntent.FLAG_IMMUTABLE | android.app.PendingIntent.FLAG_UPDATE_CURRENT
                                    : android.app.PendingIntent.FLAG_UPDATE_CURRENT
                    );
                    android.app.Notification.Builder nb = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                            ? new android.app.Notification.Builder(MainActivity.this, "arrays_updates")
                            : new android.app.Notification.Builder(MainActivity.this);
                    nb.setSmallIcon(R.mipmap.ic_launcher)
                            .setContentTitle(title == null || title.isEmpty() ? "Arrays' Update" : title)
                            .setContentText(body == null ? "" : body)
                            .setAutoCancel(true)
                            .setContentIntent(pi);
                    nm.notify((int) (System.currentTimeMillis() & 0x7fffffff), nb.build());
                });
            }
        }, "ArraysNotify");

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return handleUri(request.getUrl());
            }

            @SuppressWarnings("deprecation")
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, String url) {
                return handleUri(Uri.parse(url));
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                super.onPageFinished(view, url);
                if (url != null && url.contains(INTERNAL_HOST) && !url.contains("/admin.php") && !url.contains("/portal.php") && !url.contains("/device-login.php")) {
                    injectMobileScaleStyles(view);
                }
            }

            @Override
            public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                if (request.isForMainFrame()) {
                    showOfflinePage();
                }
            }

            private boolean handleUri(Uri uri) {
                if (uri == null) return false;
                String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase();
                if ("http".equals(scheme) || "https".equals(scheme)) {
                    String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase();
                    if (INTERNAL_HOST.equals(host)) {
                        return false;
                    }
                }
                try {
                    Intent intent = new Intent(Intent.ACTION_VIEW, uri);
                    startActivity(intent);
                    return true;
                } catch (ActivityNotFoundException ignored) {
                    return true;
                }
            }
        });

        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onPermissionRequest(final PermissionRequest request) {
                mainHandler.post(() -> {
                    boolean wantsVideo = false;
                    for (String r : request.getResources()) {
                        if (PermissionRequest.RESOURCE_VIDEO_CAPTURE.equals(r)) {
                            wantsVideo = true;
                            break;
                        }
                    }
                    if (!wantsVideo) {
                        request.grant(request.getResources());
                        return;
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M &&
                            checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
                        pendingWebPermission = request;
                        requestPermissions(new String[]{Manifest.permission.CAMERA}, CAMERA_PERM_REQ);
                    } else {
                        request.grant(request.getResources());
                    }
                });
            }

            @Override
            public boolean onCreateWindow(WebView view, boolean isDialog, boolean isUserGesture, Message resultMsg) {
                WebView temp = new WebView(view.getContext());
                temp.setWebViewClient(new WebViewClient() {
                    @Override
                    public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest req) {
                        Uri u = req.getUrl();
                        String host = u != null && u.getHost() != null ? u.getHost().toLowerCase() : "";
                        if (INTERNAL_HOST.equals(host)) {
                            webView.loadUrl(u.toString());
                        } else if (u != null) {
                            try {
                                startActivity(new Intent(Intent.ACTION_VIEW, u));
                            } catch (ActivityNotFoundException ignored) {}
                        }
                        return true;
                    }
                });
                WebView.WebViewTransport transport = (WebView.WebViewTransport) resultMsg.obj;
                transport.setWebView(temp);
                resultMsg.sendToTarget();
                return true;
            }

            @Override
            public boolean onShowFileChooser(WebView wv, ValueCallback<Uri[]> cb, FileChooserParams params) {
                if (filePathCallback != null) {
                    filePathCallback.onReceiveValue(null);
                }
                filePathCallback = cb;
                try {
                    startActivityForResult(params.createIntent(), FILE_CHOOSER_REQ);
                    return true;
                } catch (ActivityNotFoundException e) {
                    filePathCallback = null;
                    return false;
                }
            }
        });

        String deepUrl = extractDeepLinkUrl(getIntent());
        if (deepUrl != null) {
            loadNoCache(deepUrl);
        } else if (savedInstanceState != null) {
            webView.restoreState(savedInstanceState);
        } else {
            loadNoCache(START_URL);
        }

        checkForGithubUpdate();
    }

    private void loadNoCache(String url) {
        if (webView == null || url == null) return;
        Map<String, String> headers = new HashMap<>();
        headers.put("Cache-Control", "no-cache, no-store, must-revalidate");
        headers.put("Pragma", "no-cache");
        headers.put("Expires", "0");
        webView.loadUrl(url, headers);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        String deepUrl = extractDeepLinkUrl(intent);
        if (deepUrl != null && webView != null) {
            webView.loadUrl(deepUrl);
        }
    }

    private String extractDeepLinkUrl(Intent intent) {
        if (intent == null || !Intent.ACTION_VIEW.equals(intent.getAction())) return null;
        Uri data = intent.getData();
        if (data == null) return null;
        String host = data.getHost() == null ? "" : data.getHost().toLowerCase();
        if (INTERNAL_HOST.equals(host)) {
            return data.toString();
        }
        return null;
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        if (requestCode == CAMERA_PERM_REQ && pendingWebPermission != null) {
            PermissionRequest req = pendingWebPermission;
            pendingWebPermission = null;
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                req.grant(req.getResources());
            } else {
                req.deny();
                Toast.makeText(this, "Camera permission is needed to scan QR codes.", Toast.LENGTH_LONG).show();
            }
            return;
        }
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
    }

    private void checkForGithubUpdate() {
        new Thread(() -> {
            HttpURLConnection conn = null;
            try {
                URL url = new URL(GITHUB_RELEASES_API);
                conn = (HttpURLConnection) url.openConnection();
                conn.setRequestMethod("GET");
                conn.setConnectTimeout(6000);
                conn.setReadTimeout(6000);
                conn.setRequestProperty("Accept", "application/vnd.github+json");
                conn.setRequestProperty("User-Agent", "ArraysApp/" + getCurrentVersionName());
                if (conn.getResponseCode() != 200) return;

                BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream()));
                StringBuilder sb = new StringBuilder();
                String line;
                while ((line = br.readLine()) != null) sb.append(line);
                br.close();

                JSONObject rel = new JSONObject(sb.toString());
                String tag = rel.optString("tag_name", "").trim();
                String notes = rel.optString("body", "").trim();
                String current = getCurrentVersionName();
                if (tag.isEmpty() || !isNewerVersion(tag, current)) return;

                JSONArray assets = rel.optJSONArray("assets");
                String apkUrl = null;
                if (assets != null) {
                    for (int i = 0; i < assets.length(); i++) {
                        JSONObject a = assets.optJSONObject(i);
                        if (a == null) continue;
                        String name = a.optString("name", "").toLowerCase();
                        if (name.endsWith(".apk")) {
                            apkUrl = a.optString("browser_download_url", "");
                            break;
                        }
                    }
                }
                if (apkUrl == null || apkUrl.isEmpty()) return;

                final String fTag = tag;
                final String fUrl = apkUrl;
                final String fNotes = notes.isEmpty() ? "A newer version of Arrays' is ready to install." : notes;
                mainHandler.post(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    new AlertDialog.Builder(this)
                            .setTitle("Update Available (" + fTag + ")")
                            .setMessage("Current: v" + current + "\n\n" + fNotes)
                            .setPositiveButton("Update Now", (d, w) -> downloadAndInstallApk(fUrl, fTag))
                            .setNegativeButton("Later", null)
                            .show();
                });
            } catch (Exception ignored) {
                // Silent fail when offline
            } finally {
                if (conn != null) conn.disconnect();
            }
        }).start();
    }

    private String getCurrentVersionName() {
        try {
            PackageInfo pi = getPackageManager().getPackageInfo(getPackageName(), 0);
            return pi.versionName == null ? "0.0.0" : pi.versionName;
        } catch (Exception e) {
            return "0.0.0";
        }
    }

    private boolean isNewerVersion(String remoteTag, String localVer) {
        int[] r = parseVersion(remoteTag);
        int[] l = parseVersion(localVer);
        for (int i = 0; i < 3; i++) {
            if (r[i] > l[i]) return true;
            if (r[i] < l[i]) return false;
        }
        return false;
    }

    private int[] parseVersion(String raw) {
        String clean = raw.replaceAll("^[^0-9]*", "").split("[^0-9.]")[0];
        String[] parts = clean.split("\\.");
        int[] out = new int[]{0, 0, 0};
        for (int i = 0; i < Math.min(3, parts.length); i++) {
            try {
                out[i] = Integer.parseInt(parts[i]);
            } catch (NumberFormatException ignored) {}
        }
        return out;
    }

    @SuppressWarnings("deprecation")
    private void downloadAndInstallApk(String downloadUrl, String tag) {
        ProgressDialog pd = new ProgressDialog(this);
        pd.setTitle("Downloading " + tag);
        pd.setMessage("Installing directly inside app…");
        pd.setProgressStyle(ProgressDialog.STYLE_HORIZONTAL);
        pd.setMax(100);
        pd.setCancelable(false);
        pd.show();

        new Thread(() -> {
            HttpURLConnection conn = null;
            try {
                URL url = new URL(downloadUrl);
                conn = (HttpURLConnection) url.openConnection();
                conn.setInstanceFollowRedirects(true);
                conn.setConnectTimeout(15000);
                conn.setReadTimeout(30000);
                conn.setRequestProperty("User-Agent", "ArraysApp/" + getCurrentVersionName());
                if (conn.getResponseCode() != 200) {
                    throw new Exception("HTTP " + conn.getResponseCode());
                }

                int total = conn.getContentLength();
                File outFile = UpdateProvider.getUpdateFile(this);
                try (InputStream in = conn.getInputStream();
                     FileOutputStream out = new FileOutputStream(outFile)) {
                    byte[] buf = new byte[8192];
                    int read;
                    long done = 0;
                    while ((read = in.read(buf)) != -1) {
                        out.write(buf, 0, read);
                        done += read;
                        if (total > 0) {
                            final int pct = (int) Math.min(100, (done * 100L) / total);
                            mainHandler.post(() -> pd.setProgress(pct));
                        }
                    }
                    out.flush();
                }

                mainHandler.post(() -> {
                    pd.dismiss();
                    triggerApkInstall();
                });
            } catch (Exception e) {
                mainHandler.post(() -> {
                    pd.dismiss();
                    Toast.makeText(this, "Update download failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
                });
            } finally {
                if (conn != null) conn.disconnect();
            }
        }).start();
    }

    private void triggerApkInstall() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !getPackageManager().canRequestPackageInstalls()) {
            pendingInstallAfterPermission = true;
            Toast.makeText(this, "Allow \"Install unknown apps\" for Arrays' to finish updating.", Toast.LENGTH_LONG).show();
            Intent perm = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + getPackageName()));
            startActivityForResult(perm, INSTALL_PERM_REQ);
            return;
        }
        Intent install = new Intent(Intent.ACTION_VIEW);
        install.setDataAndType(UpdateProvider.getUpdateUri(), "application/vnd.android.package-archive");
        install.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
        startActivity(install);
    }

    private boolean isNetworkAvailable() {
        ConnectivityManager cm = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
        if (cm == null) return true;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            android.net.Network net = cm.getActiveNetwork();
            if (net == null) return false;
            NetworkCapabilities caps = cm.getNetworkCapabilities(net);
            return caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
        }
        NetworkInfo info = cm.getActiveNetworkInfo();
        return info != null && info.isConnected();
    }

    private void applyCacheMode() {
        if (webView == null) return;
        webView.getSettings().setCacheMode(
                isNetworkAvailable() ? WebSettings.LOAD_DEFAULT : WebSettings.LOAD_CACHE_ELSE_NETWORK
        );
    }

    private void showOfflinePage() {
        String html = "<!doctype html><html><head><meta charset='utf-8'>"
                + "<meta name='viewport' content='width=device-width,initial-scale=1'>"
                + "<style>body{margin:0;min-height:100vh;display:flex;align-items:center;justify-content:center;"
                + "background:#17100c;color:#f3e3d3;font-family:monospace;text-align:center;padding:24px;}"
                + ".box{background:#221711;border:2px solid #f3e3d3;box-shadow:5px 5px 0 #c68b59;padding:28px 24px;max-width:360px;}"
                + "h1{margin:0 0 10px;font-size:22px;}p{opacity:.82;font-size:13px;line-height:1.5;}"
                + "a{display:inline-block;margin-top:16px;padding:10px 20px;background:#f3e3d3;color:#17100c;"
                + "text-decoration:none;font-weight:700;border:2px solid #f3e3d3;}</style></head>"
                + "<body><div class='box'><h1>Arrays' · Offline</h1>"
                + "<p>No internet connection right now. Cached pages work automatically after your first online visit.</p>"
                + "<a href='" + START_URL + "'>Retry</a></div>"
                + "<script>window.addEventListener('online',function(){location.href='" + START_URL + "';});</script>"
                + "</body></html>";
        webView.loadDataWithBaseURL(START_URL, html, "text/html", "UTF-8", null);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        if (requestCode == INSTALL_PERM_REQ && pendingInstallAfterPermission) {
            pendingInstallAfterPermission = false;
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || getPackageManager().canRequestPackageInstalls()) {
                triggerApkInstall();
            }
            return;
        }
        if (requestCode == FILE_CHOOSER_REQ && filePathCallback != null) {
            Uri[] results = WebChromeClient.FileChooserParams.parseResult(resultCode, data);
            filePathCallback.onReceiveValue(results);
            filePathCallback = null;
            return;
        }
        super.onActivityResult(requestCode, resultCode, data);
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        webView.saveState(outState);
    }

    private void injectMobileScaleStyles(WebView view) {
        int padL = Math.max(22, cutoutLeftDp + 10);
        int padR = Math.max(22, cutoutRightDp + 10);
        int padT = Math.max(2, cutoutTopDp);
        int padB = Math.max(10, cutoutBottomDp + 6);
        String css =
                ".dt-bar{height:calc(30px + " + padT + "px)!important;font-size:17px!important;line-height:28px!important;padding:" + padT + "px " + padR + "px 0 " + padL + "px!important;box-sizing:border-box!important;}"
                + ".dt-menu>button{padding:0 9px!important;font-size:17px!important;}"
                + ".dt-win:not(.arrays-modal-win){max-height:calc(100% - " + (padB + 58) + "px)!important;}"
                + ".dt-win .dt-body{overflow-y:auto!important;}"
                + ".dt-title{font-size:14px!important;min-height:20px!important;line-height:20px!important;}"
                + ".msg h1,.msg h2,.msg .m-head,.c-head h1,.c-head{font-size:clamp(16px,2.1vw,26px)!important;line-height:1.1!important;overflow-wrap:break-word!important;word-break:break-word!important;max-width:100%!important;}"
                + ".dt-icon{top:auto!important;bottom:" + padB + "px!important;transform:none!important;margin-left:" + padL + "px!important;width:62px!important;gap:1px!important;}"
                + ".dt-icon svg{width:26px!important;height:26px!important;}"
                + ".dt-icon span{font-size:11px!important;line-height:1.05!important;white-space:nowrap!important;}"
                + "#arrays-yt-player{transform:none!important;right:" + padR + "px!important;bottom:" + padB + "px!important;max-width:min(320px,42vw)!important;}"
                + "#arrays-yt-player:not(.minimized){width:min(320px,42vw)!important;}"
                + "#arrays-yt-player .yt-bar{padding:2px 6px!important;font-size:11px!important;}"
                + "#arrays-yt-player .yt-body{padding:2px 6px!important;}"
                + ".arrays-modal-close{min-width:26px!important;min-height:24px!important;font-size:13px!important;}";
        String js = "(function(){"
                + "function apply(){"
                + "  var h = document.querySelector('[data-standalone]');"
                + "  if(!h || !h.shadowRoot) return false;"
                + "  var sr = h.shadowRoot;"
                + "  var st = sr.getElementById('arrays-apk-scale');"
                + "  if(!st){ st = document.createElement('style'); st.id = 'arrays-apk-scale'; sr.appendChild(st); }"
                + "  st.textContent = " + JSONObject.quote(css) + ";"
                + "  if(!window.__arraysDockGuard){"
                + "    window.__arraysDockGuard=true;"
                + "    setInterval(function(){"
                + "      var hh=document.querySelector('[data-standalone]');"
                + "      if(!hh||!hh.shadowRoot) return;"
                + "      var d=hh.shadowRoot.querySelector('.dt-desk');"
                + "      if(!d) return;"
                + "      var maxB=d.clientHeight-" + (padB + 50) + ";"
                + "      var ws=d.querySelectorAll('.dt-win:not(.arrays-modal-win)');"
                + "      for(var i=0;i<ws.length;i++){"
                + "        var w=ws[i];"
                + "        var t=w.offsetTop;"
                + "        var avail=maxB-t;"
                + "        if(avail>80 && w.offsetHeight>avail){ w.style.height=avail+'px'; }"
                + "      }"
                + "    },500);"
                + "  }"
                + "  return true;"
                + "}"
                + "if(!apply()){var t=setInterval(function(){if(apply())clearInterval(t);},300);setTimeout(function(){clearInterval(t);},12000);}"
                + "})();";
        view.evaluateJavascript(js, null);
    }

    @SuppressWarnings("deprecation")
    private void applyImmersiveMode() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            WindowInsetsController ctrl = getWindow().getInsetsController();
            if (ctrl != null) {
                ctrl.hide(WindowInsets.Type.statusBars() | WindowInsets.Type.navigationBars());
                ctrl.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            }
        }
        View decor = getWindow().getDecorView();
        decor.setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                        | View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            applyImmersiveMode();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        applyCacheMode();
        if (sensorManager != null && tiltSensor != null) {
            sensorManager.registerListener(this, tiltSensor, SensorManager.SENSOR_DELAY_GAME);
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (sensorManager != null) {
            sensorManager.unregisterListener(this);
        }
        CookieManager.getInstance().flush();
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        if (event == null || webView == null || event.values == null || event.values.length < 2) return;
        long now = System.currentTimeMillis();
        if (now - lastGyroPushMs < 33L) return; // ~30 Hz smooth parallax
        lastGyroPushMs = now;

        // In sensorLandscape, axis Y drives horizontal tilt and X drives vertical tilt
        float rawX = Math.max(-6f, Math.min(6f, event.values[1])) / 6f;
        float rawY = Math.max(-6f, Math.min(6f, event.values[0] - 4.5f)) / 6f;
        smoothGx = smoothGx * 0.78f + rawX * 0.22f;
        smoothGy = smoothGy * 0.78f + rawY * 0.22f;

        final float nx = 0.5f + smoothGx * 0.42f;
        final float ny = 0.5f + smoothGy * 0.42f;
        String js = "(function(){var h=document.querySelector('[data-standalone]');if(!h||!h.shadowRoot)return;"
                + "var dl=h.shadowRoot.querySelector('.desktop-layer');if(dl&&dl.classList.contains('show'))return;"
                + "var cx=Math.round(window.innerWidth*" + nx + ");var cy=Math.round(window.innerHeight*" + ny + ");"
                + "var target=h.shadowRoot.querySelector('.room')||h.shadowRoot.querySelector('.scene3d')||window;"
                + "var ev=new PointerEvent('pointermove',{clientX:cx,clientY:cy,bubbles:true,cancelable:true,pointerType:'mouse'});"
                + "target.dispatchEvent(ev);})();";
        webView.evaluateJavascript(js, null);
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {}

    @Override
    public void onBackPressed() {
        if (webView != null && webView.canGoBack()) {
            webView.goBack();
        } else {
            super.onBackPressed();
        }
    }
}
