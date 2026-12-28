package com.shuye.reader;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.DownloadManager;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsetsController;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.Iterator;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.json.JSONObject;

public class MainActivity extends Activity {

    /** 虚拟来源：页面跑在 https://reader.local/ 上，IndexedDB / localStorage 才有稳定的同源空间 */
    private static final String HOST = "reader.local";
    private static final String START_URL = "https://" + HOST + "/index.html";
    private static final int REQ_FILE = 1001;
    private static final int PAPER = 0xFFF5ECD9;

    private WebView web;
    private ValueCallback<Uri[]> fileCallback;
    private static final ExecutorService NET = Executors.newFixedThreadPool(4);
    private boolean handlingBack = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        Window w = getWindow();
        w.setStatusBarColor(PAPER);
        w.setNavigationBarColor(PAPER);
        w.getDecorView().setBackgroundColor(PAPER);
        applySystemBars(PAPER);

        web = new WebView(this);
        web.setBackgroundColor(PAPER);
        web.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        setContentView(web);

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setAllowFileAccess(true);
        s.setAllowContentAccess(true);
        s.setSupportZoom(false);
        s.setBuiltInZoomControls(false);
        s.setDisplayZoomControls(false);
        s.setUseWideViewPort(true);          // 让页面自己的 <meta viewport> 生效
        s.setTextZoom(100);                  // 不受系统字体缩放影响，阅读字号由页面自己管
        s.setLoadsImagesAutomatically(true);
        s.setMediaPlaybackRequiresUserGesture(true);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        }

        web.addJavascriptInterface(new Bridge(), "AndroidReader");

        web.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                Uri u = request.getUrl();
                if (u != null && HOST.equals(u.getHost())) {
                    String path = u.getPath();
                    if (path == null || path.equals("/")) path = "/index.html";
                    return serveAsset(path);
                }
                // 页面不访问外网，其他请求一律回 404，保证离线可用
                return textResponse(404, "not found");
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri u = request.getUrl();
                if (u != null && HOST.equals(u.getHost())) return false;
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, u));
                } catch (Exception ignored) {
                }
                return true;
            }
        });

        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback,
                                             FileChooserParams params) {
                if (fileCallback != null) {
                    fileCallback.onReceiveValue(null);
                    fileCallback = null;
                }
                fileCallback = callback;
                boolean wantImage = false;
                String[] accept = params.getAcceptTypes();
                if (accept != null) {
                    for (String a : accept) {
                        if (a != null && a.toLowerCase().contains("image")) { wantImage = true; break; }
                    }
                }
                boolean multiple = params.getMode() == FileChooserParams.MODE_OPEN_MULTIPLE;
                Intent i;
                if (wantImage) {
                    // 相册 / 系统图片选择器（GET_CONTENT 才会出现「图库、相册」入口，可多选）
                    i = new Intent(Intent.ACTION_GET_CONTENT);
                    i.addCategory(Intent.CATEGORY_OPENABLE);
                    i.setType("image/*");
                    if (multiple) i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
                } else {
                    i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                    i.addCategory(Intent.CATEGORY_OPENABLE);
                    i.setType("*/*");
                    if (multiple) i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
                }
                try {
                    startActivityForResult(Intent.createChooser(i, wantImage ? "选择封面图片" : "选择 TXT 小说"), REQ_FILE);
                } catch (Exception e) {
                    fileCallback = null;
                    callback.onReceiveValue(null);
                    return false;
                }
                return true;
            }
        });

        if (savedInstanceState != null) {
            web.restoreState(savedInstanceState);
        } else {
            web.loadUrl(START_URL);
        }
    }

    /* ---------------- 资源服务 ---------------- */

    private WebResourceResponse serveAsset(String path) {
        String name = path.startsWith("/") ? path.substring(1) : path;
        // 只允许读 assets 里的白名单文件，防止路径穿越
        if (name.contains("..") || !(name.equals("index.html") || name.matches("seed-[a-z0-9]+\\.txt"))) {
            return textResponse(404, "not found");
        }
        try {
            InputStream in = getAssets().open(name);
            String mime = name.endsWith(".html") ? "text/html" : "text/plain";
            return new WebResourceResponse(mime, "utf-8", in);
        } catch (IOException e) {
            return textResponse(404, "not found");
        }
    }

    private WebResourceResponse textResponse(int code, String body) {
        if (Build.VERSION.SDK_INT >= 21) {
            // 状态行里的 reason phrase 用默认值
            return new WebResourceResponse("text/plain", "utf-8", code, "OK",
                    null, new ByteArrayInputStream(body.getBytes(StandardCharsets.UTF_8)));
        }
        return new WebResourceResponse("text/plain", "utf-8",
                new ByteArrayInputStream(body.getBytes(StandardCharsets.UTF_8)));
    }

    /* ---------------- 选文件回调 ---------------- */

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        if (requestCode == REQ_FILE) {
            Uri[] results = null;
            if (resultCode == Activity.RESULT_OK && data != null) {
                if (data.getClipData() != null) {
                    int n = data.getClipData().getItemCount();
                    if (n > 0) {
                        results = new Uri[n];
                        for (int i = 0; i < n; i++) {
                            results[i] = data.getClipData().getItemAt(i).getUri();
                        }
                    }
                } else if (data.getData() != null) {
                    results = new Uri[]{data.getData()};
                }
            }
            if (fileCallback != null) {
                fileCallback.onReceiveValue(results);
                fileCallback = null;
            }
            return;
        }
        super.onActivityResult(requestCode, resultCode, data);
    }

    /* ---------------- 返回键 ---------------- */

    @Override
    public void onBackPressed() {
        if (handlingBack) return;
        handlingBack = true;
        web.evaluateJavascript(
                "(function(){try{return !!(window.onAndroidBack&&window.onAndroidBack())}catch(e){return false}})()",
                new ValueCallback<String>() {
                    @Override
                    public void onReceiveValue(String value) {
                        handlingBack = false;
                        if (!"true".equals(value)) finish();
                    }
                });
    }

    /* ---------------- 状态栏 / 导航栏配色 ---------------- */

    private void applySystemBars(final int color) {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                Window w = getWindow();
                w.setStatusBarColor(color);
                w.setNavigationBarColor(color);
                boolean darkBg = luminance(color) < 0.55;
                View decor = w.getDecorView();
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    Api30.setBars(w, darkBg);
                } else {
                    int flags = decor.getSystemUiVisibility();
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                        if (darkBg) flags &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
                        else flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        if (darkBg) flags &= ~View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
                        else flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
                    }
                    decor.setSystemUiVisibility(flags);
                }
            }
        });
    }

    /** 只在 Android 11+ 才会被加载，单独成类避免旧系统解析到新 API */
    private static class Api30 {
        static void setBars(Window w, boolean darkBg) {
            WindowInsetsController c = w.getInsetsController();
            if (c != null) {
                int light = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                        | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                c.setSystemBarsAppearance(darkBg ? 0 : light, light);
            }
        }
    }

    private static double luminance(int c) {
        double r = Color.red(c) / 255.0, g = Color.green(c) / 255.0, b = Color.blue(c) / 255.0;
        return 0.299 * r + 0.587 * g + 0.114 * b;
    }

    /** 给页面用的桥：只做状态栏配色和版本号，不暴露文件/网络能力 */
    public class Bridge {
        @JavascriptInterface
        public String version() {
            return "1.0";
        }

        /** 当前安装包的版本："versionName|versionCode" */
        @JavascriptInterface
        public String appVersion() {
            try {
                PackageInfo pi = getPackageManager().getPackageInfo(getPackageName(), 0);
                return pi.versionName + "|" + pi.versionCode;
            } catch (Exception e) {
                return "0|0";
            }
        }

        /** 用系统下载器下载更新 APK，完成后点通知栏即可安装（会自动引导允许安装未知来源） */
        @JavascriptInterface
        public void downloadApk(final String url, final String name) {
            try {
                final String fname = (name == null || name.length() == 0 ? "TXTReader-update" : name).replaceAll("[^A-Za-z0-9._-]", "_") + ".apk";
                DownloadManager dm = (DownloadManager) getSystemService(DOWNLOAD_SERVICE);
                DownloadManager.Request req = new DownloadManager.Request(Uri.parse(url));
                req.setMimeType("application/vnd.android.package-archive");
                req.setTitle(name == null || name.length() == 0 ? "TXT阅读器 更新" : name);
                req.setDescription("下载完成后点击通知安装");
                req.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
                req.setDestinationInExternalFilesDir(MainActivity.this, Environment.DIRECTORY_DOWNLOADS, fname);
                dm.enqueue(req);
                toast("已开始下载更新包，完成后点通知栏安装");
            } catch (Exception e) {
                toast("下载更新失败：" + e.getMessage());
            }
        }

        @JavascriptInterface
        public void setTheme(String hex) {
            try {
                int c = Color.parseColor(hex);
                applySystemBars(c);
            } catch (Exception ignored) {
            }
        }

        /** 异步联网：结果通过 window.__nativeHttp(id, status, text, err) 回调，避免 WebView 的 CORS 限制 */
        @JavascriptInterface
        public void httpGet(final String id, final String url, final String headersJson, final String body) {
            NET.execute(new Runnable() {
                @Override
                public void run() {
                    int code = 0;
                    String text = "";
                    String err = "";
                    HttpURLConnection conn = null;
                    try {
                        URL u = new URL(url);
                        conn = (HttpURLConnection) u.openConnection();
                        conn.setInstanceFollowRedirects(true);
                        conn.setConnectTimeout(15000);
                        conn.setReadTimeout(20000);
                        conn.setRequestMethod(body == null ? "GET" : "POST");
                        conn.setRequestProperty("User-Agent",
                                "Mozilla/5.0 (Linux; Android 13; Pixel 6) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Mobile Safari/537.36");
                        conn.setRequestProperty("Accept", "text/html,application/xhtml+xml,application/json;q=0.9,*/*;q=0.8");
                        conn.setRequestProperty("Accept-Language", "zh-CN,zh;q=0.9");
                        if (headersJson != null && headersJson.length() > 0) {
                            try {
                                JSONObject h = new JSONObject(headersJson);
                                Iterator<String> it = h.keys();
                                while (it.hasNext()) {
                                    String k = it.next();
                                    conn.setRequestProperty(k, h.getString(k));
                                }
                            } catch (Exception ignored) {
                            }
                        }
                        if (body != null) {
                            conn.setDoOutput(true);
                            conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");
                            OutputStream os = conn.getOutputStream();
                            os.write(body.getBytes(StandardCharsets.UTF_8));
                            os.close();
                        }
                        code = conn.getResponseCode();
                        InputStream in = code >= 400 ? conn.getErrorStream() : conn.getInputStream();
                        ByteArrayOutputStream bo = new ByteArrayOutputStream();
                        if (in != null) {
                            byte[] buf = new byte[8192];
                            int n;
                            while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
                            in.close();
                        }
                        byte[] data = bo.toByteArray();
                        String charset = null;
                        String ct = conn.getContentType();
                        if (ct != null) {
                            Matcher m = Pattern.compile("charset=([\\w-]+)", Pattern.CASE_INSENSITIVE).matcher(ct);
                            if (m.find()) charset = m.group(1);
                        }
                        if (charset == null) {
                            String head = new String(data, 0, Math.min(data.length, 2048), StandardCharsets.ISO_8859_1);
                            Matcher m = Pattern.compile("charset=[\"']?([\\w-]+)", Pattern.CASE_INSENSITIVE).matcher(head);
                            if (m.find()) charset = m.group(1);
                        }
                        if (charset == null) charset = "utf-8";
                        try {
                            text = new String(data, Charset.forName(charset));
                        } catch (Exception e) {
                            text = new String(data, StandardCharsets.UTF_8);
                        }
                    } catch (Throwable t) {
                        err = String.valueOf(t.getMessage());
                    } finally {
                        if (conn != null) conn.disconnect();
                    }
                    final int fcode = code;
                    final String ftext = text;
                    final String ferr = err;
                    final WebView wv = web;
                    if (wv == null) return;
                    wv.post(new Runnable() {
                        @Override
                        public void run() {
                            String js = "window.__nativeHttp && window.__nativeHttp(" + JSONObject.quote(id) + "," + fcode + ","
                                    + JSONObject.quote(ftext) + "," + JSONObject.quote(ferr) + ")";
                            wv.evaluateJavascript(js, null);
                        }
                    });
                }
            });
        }

        @JavascriptInterface
        public void toast(final String msg) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    new AlertDialog.Builder(MainActivity.this)
                            .setMessage(msg)
                            .setPositiveButton("知道了", new DialogInterface.OnClickListener() {
                                @Override
                                public void onClick(DialogInterface d, int which) {
                                    d.dismiss();
                                }
                            }).show();
                }
            });
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        web.saveState(outState);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (web != null) web.onResume();
    }

    @Override
    protected void onPause() {
        if (web != null) {
            web.evaluateJavascript("(function(){try{saveProgress()}catch(e){}})()", null);
            web.onPause();
        }
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        if (web != null) {
            web.destroy();
            web = null;
        }
        super.onDestroy();
    }
}