package io.github.jjjjcg.ezbookkeeping;

import android.annotation.SuppressLint;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ShortcutInfo;
import android.content.pm.ShortcutManager;
import java.util.Collections;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.net.Uri;
import android.net.http.SslError;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.webkit.*;
import android.widget.*;
import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import java.io.ByteArrayInputStream;

public final class MainActivity extends Ui {
    private final Handler main = new Handler(Looper.getMainLooper());
    private WifiMonitor monitor;
    private SharedPreferences prefs;
    private boolean switchPending;
    private String lastOverviewFailure;
    private FrameLayout content;
    private WebView web;
    private boolean activeLan, targetLan, fallback, opening, failed;
    private String base, lastSsid = "";
    private ValueCallback<Uri[]> upload;
    private Downloads downloads;

    private final ActivityResultLauncher<Intent> setup = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(), result -> {
                if (!prefs.contains("external")) { finish(); return; }
                if (result.getResultCode() == RESULT_OK) {
                    fallback = false;
                    disposeWeb();
                    base = null;
                    lastSsid = "";
                }
            });
    private final ActivityResultLauncher<Intent> files = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(), result -> {
                if (upload == null) return;
                Uri[] uris = WebChromeClient.FileChooserParams.parseResult(result.getResultCode(),result.getData());
                if (uris != null) for (Uri uri : uris) {
                    if (uri == null || !"content".equals(uri.getScheme())) { uris = null; break; }
                }
                ValueCallback<Uri[]> cb = upload;
                upload = null;
                cb.onReceiveValue(uris);
            });

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences("settings", MODE_PRIVATE);
        monitor = new WifiMonitor(this);
        downloads = new Downloads(this);
        installShortcut();
        content = new FrameLayout(this);
        root.addView(content,new LinearLayout.LayoutParams(-1,0,1f));
        getOnBackPressedDispatcher().addCallback(this,new OnBackPressedCallback(true) {
            @Override public void handleOnBackPressed() {
                if (!failed && web != null && web.canGoBack()) web.goBack();
                else moveTaskToBack(true);
            }
        });
        if (!prefs.contains("external")) {
            if (state == null) configure();
        } else if (state == null && manageRequested(getIntent())) {
            options();
        }
    }

    private static final String MANAGE = "io.github.jjjjcg.ezbookkeeping.MANAGE";

    // A dynamic shortcut reuses the current task so opening details preserves the web session.
    private void installShortcut() {
        ShortcutManager shortcuts = getSystemService(ShortcutManager.class);
        if (shortcuts == null) return;
        try {
            if (!shortcuts.getDynamicShortcuts().isEmpty()) return;
            Intent manage = new Intent(this,MainActivity.class).setAction(MANAGE)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            ShortcutInfo item = new ShortcutInfo.Builder(this,"connection")
                    .setShortLabel(getString(R.string.manage))
                    .setIcon(android.graphics.drawable.Icon.createWithResource(this,R.mipmap.ic_launcher))
                    .setIntent(manage).build();
            shortcuts.addDynamicShortcuts(Collections.singletonList(item));
        } catch (RuntimeException unavailable) {
            // Launchers may disable shortcuts. Startup and error recovery do not depend on them.
        }
    }

    private boolean manageRequested(Intent intent) {
        return MANAGE.equals(intent.getAction());
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (manageRequested(intent) && prefs.contains("external")) options();
    }

    private void configure() { setup.launch(new Intent(this,SettingsActivity.class)); }
    private String external() { return prefs.getString("external",""); }
    private String local() { return prefs.getString("local",""); }
    private boolean auto() { return prefs.getBoolean("enabled",false); }

    @Override protected void onResume() {
        super.onResume();
        if (web != null) web.onResume();
        if (!prefs.contains("external")) return;
        if (auto()) monitor.start(this::route); else route("");
    }

    private void route(String ssid) {
        boolean matched = Routes.useLocal(auto(),local(),prefs.getString("ssid",""),ssid);
        lastSsid = ssid;
        if (!matched) fallback = false;
        targetLan = matched && !fallback;
        if (base == null) { open(targetLan); return; }
        if (targetLan == activeLan) { switchPending = false; return; }
        if (failed || opening || web == null) { open(targetLan); return; }
        if (!Routes.home(base,web.getUrl())) { deferSwitch(); return; }
        // A login or modal may share the root URL. Do not discard an active form.
        WebView checked = web;
        String checkedUrl = web.getUrl();
        checked.evaluateJavascript("!!document.querySelector('input:focus,textarea:focus,[contenteditable=true]:focus,.modal-in,.login-screen-opened,.sheet-modal-in,.popup-in')",
                busy -> {
                    if (web != checked || targetLan == activeLan) return;
                    if ("false".equals(busy) && checkedUrl.equals(web.getUrl())) open(targetLan);
                    else deferSwitch();
                });
    }

    private void deferSwitch() {
        if (!switchPending) {
            Toast.makeText(this, "网络已变化，返回账本首页后自动切换", Toast.LENGTH_SHORT).show();
        }
        switchPending = true;
    }

    private void recordOverviewError(WebView view, WebResourceRequest req, String reason) {
        if (view != web || !Routes.sameOrigin(base,req.getUrl().toString())) return;
        String path = req.getUrl().getPath();
        if (path != null && (path.endsWith("/transactions/amounts.json")
                || path.endsWith("/transactions/amounts/daily.json"))) {
            // Keep only the failure code for this WebView, never URLs, parameters or response data.
            lastOverviewFailure = (activeLan ? "内网" : "外网") + " · " + reason;
        }
    }

    private void options() {
        String[] items = {"修改连接设置", "重新连接", "清理网页缓存并重新打开", "在浏览器打开站点"};
        new AlertDialog.Builder(this).setTitle("连接管理").setItems(items,(d,which) -> {
            if (which == 0) configure();
            else if (which == 1) reconnect();
            else if (which == 2) confirmClear();
            else if (base != null) browser(Uri.parse(base));
        }).setNeutralButton("连接详情",(d,w) -> details()).setNegativeButton("关闭",null).show();
    }

    private void details() {
        String s = !auto() ? "未启用内网切换" :
                !WifiMonitor.granted(this) ? "请开启精确位置权限" :
                lastSsid.isEmpty() ? "未识别到 Wi-Fi，请检查系统定位和网络连接" :
                "当前 Wi-Fi  ·  " + lastSsid;
        var pkg = WebView.getCurrentWebViewPackage();
        new AlertDialog.Builder(this).setTitle("连接详情")
                .setMessage(s + "\n\n" + (base == null ? "正在连接" : base)
                        + "\n\n客户端 " + BuildConfig.VERSION_NAME + "\nWebView " + (pkg == null ? "不可用" : pkg.versionName)
                        + (lastOverviewFailure == null ? "" : "\n本次最近的概要请求错误 · " + lastOverviewFailure))
                .setPositiveButton("完成",null).show();
    }

    private void reconnect() {
        fallback = false;
        open(Routes.useLocal(auto(),local(),prefs.getString("ssid",""),lastSsid));
    }

    private void confirmClear() {
        new AlertDialog.Builder(this).setTitle("重新加载网页资源？")
                .setMessage("未保存的编辑会丢失。保留网站登录数据，清理 WebView 缓存并尝试更新当前站点的网页资源。")
                .setNegativeButton("取消",null).setPositiveButton("重新加载",(d,w) -> {
                    if (web == null) { reconnect(); return; }
                    web.clearCache(true);
                    if (!Routes.sameOrigin(base,web.getUrl()) || failed) { reconnect(); return; }
                    WebView current = web;
                    String js = "(async()=>{try{if(navigator.serviceWorker){let r=await navigator.serviceWorker.getRegistration();if(r)await r.update()}"
                            + "if(window.caches){await Promise.all((await caches.keys()).filter(k=>k==='ezbookkeeping-code-cache'||k==='ezbookkeeping-assets-cache').map(k=>caches.delete(k)))}}catch{}finally{location.replace("
                            + org.json.JSONObject.quote(base) + ")}})()";
                    current.evaluateJavascript(js,null);
                    main.postDelayed(() -> { if (web == current && !opening && failed) reconnect(); },4000);
                }).show();
    }

    @SuppressLint("SetJavaScriptEnabled")
    private void open(boolean lan) {
        targetLan = activeLan = lan;
        disposeWeb();
        base = lan ? local() : external();
        switchPending = false;
        lastOverviewFailure = null;
        content.removeAllViews();
        opening = true; failed = false;
        final String origin = base;
        WebView view = new WebView(this);
        web = view;
        content.addView(view,-1,-1);
        WebSettings s = view.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setGeolocationEnabled(false);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        s.setCacheMode(WebSettings.LOAD_DEFAULT);
        CookieManager.getInstance().setAcceptThirdPartyCookies(view,false);
        view.setWebChromeClient(new WebChromeClient() {
            @Override public boolean onShowFileChooser(WebView v,ValueCallback<Uri[]> cb,FileChooserParams params) {
                if (v != web || !Routes.sameOrigin(origin,v.getUrl()) || upload != null) return false;
                upload = cb;
                try {
                    Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE);
                    pick.setType("*/*");
                    if (params.getMode() == FileChooserParams.MODE_OPEN_MULTIPLE)
                        pick.putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true);
                    files.launch(pick);
                } catch (RuntimeException ex) { upload = null; cb.onReceiveValue(null); }
                return true;
            }
        });
        view.setDownloadListener((url,ua,disposition,type,length) -> {
            if (web == view && Routes.sameOrigin(origin,view.getUrl()))
                downloads.offer(view,origin,url,disposition,type);
        });
        view.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest request) {
                if (v != web) return true;
                Uri uri = request.getUrl();
                if (Routes.sameOrigin(origin,uri.toString())) return false;
                if (!request.isForMainFrame()) return !"https".equals(uri.getScheme());
                if ("https".equals(uri.getScheme()) || "http".equals(uri.getScheme())) {
                    if (opening) error("站点跳转到了其他地址。请将最终访问地址填入连接设置。");
                    new AlertDialog.Builder(MainActivity.this).setTitle("在浏览器打开外部站点？")
                            .setMessage(uri.getHost()).setNegativeButton("取消",null)
                            .setPositiveButton("打开",(d,w) -> browser(uri)).show();
                }
                return true;
            }
            @Override public WebResourceResponse shouldInterceptRequest(WebView v,WebResourceRequest request) {
                Uri url = request.getUrl();
                if ("http".equals(url.getScheme()) && !Routes.sameOrigin(origin,url.toString())) {
                    return new WebResourceResponse("text/plain","utf-8",403,"Blocked",null,
                            new ByteArrayInputStream(new byte[0]));
                }
                return null;
            }
            @Override public void onPageStarted(WebView v,String url,Bitmap icon) {
                if (v == web && !failed && !Routes.sameOrigin(origin,url)) {
                    v.stopLoading(); error("站点发生跨域跳转，请检查服务器地址。");
                }
            }
            @Override public void onPageCommitVisible(WebView v,String url) {
                if (v == web && Routes.sameOrigin(origin,url)) opening = false;
            }
            @Override public void onPageFinished(WebView v,String url) {
                if (v == web && !failed && Routes.sameOrigin(origin,url)) {
                    opening = false;
                    CookieManager.getInstance().flush();
                    if (switchPending && Routes.home(origin,url)) route(lastSsid);
                }
            }
            @Override public void doUpdateVisitedHistory(WebView v,String url,boolean reload) {
                if (v == web && switchPending && Routes.home(origin,url))
                    main.post(() -> { if (v == web && hasWindowFocus()) route(lastSsid); });
            }
            @Override public void onReceivedError(WebView v,WebResourceRequest req,WebResourceError err) {
                recordOverviewError(v,req,"网络错误 " + err.getErrorCode());
                if (v == web && req.isForMainFrame() && !failed) {
                    unavailable("网络连接失败（" + err.getErrorCode() + "），请检查地址、证书和网络。",req.getMethod());
                }
            }
            @Override public void onReceivedHttpError(WebView v,WebResourceRequest req,WebResourceResponse res) {
                recordOverviewError(v,req,"HTTP " + res.getStatusCode());
                if (v == web && req.isForMainFrame() && !failed) {
                    unavailable("服务器返回 HTTP " + res.getStatusCode() + "，请检查站点地址和服务状态。",req.getMethod());
                }
            }
            @Override public void onReceivedSslError(WebView v,SslErrorHandler handler,SslError err) {
                handler.cancel();
            }
            @Override public boolean onRenderProcessGone(WebView v,RenderProcessGoneDetail detail) {
                if (v == web) { disposeWeb(); error("网页进程已停止，请重新连接。"); }
                return true;
            }
        });
        view.loadUrl(origin);
        main.postDelayed(() -> {
            if (web == view && opening && !failed) unavailable("连接超时，请检查服务器和网络。","GET");
        },lan ? 8500 : 25000);
    }

    private void unavailable(String reason,String method) {
        if (opening && activeLan && "GET".equals(method)) {
            fallback = true;
            open(false);
        } else error(reason);
    }

    private void error(String message) {
        opening = false;
        failed = true;
        if (web != null) { web.stopLoading(); web.setVisibility(View.GONE); }
        LinearLayout box = column();
        box.setPadding(dp(28),dp(24),dp(28),dp(24));
        box.setGravity(Gravity.CENTER_VERTICAL);
        add(box,title("暂时无法打开账本",22),0);
        add(box,text(message,15,R.color.soft),12);
        Button retry = action("重新连接",v -> reconnect());
        retry.setBackground(round(R.color.tint,20));
        add(box,retry,22);
        add(box,action("修改连接设置",v -> configure()),8);
        content.addView(box,-1,-1);
    }

    private void browser(Uri uri) {
        try { startActivity(new Intent(Intent.ACTION_VIEW,uri).addCategory(Intent.CATEGORY_BROWSABLE)); }
        catch (RuntimeException e) { Toast.makeText(this,"未找到浏览器",Toast.LENGTH_SHORT).show(); }
    }

    private void disposeWeb() {
        main.removeCallbacksAndMessages(null);
        if (upload != null) { upload.onReceiveValue(null); upload = null; }
        WebView old = web; web = null;
        if (old != null) { content.removeView(old); old.destroy(); }
    }

    @Override public void onConfigurationChanged(Configuration c) {
        super.onConfigurationChanged(c);
        paintBars();
    }
    @Override protected void onPause() {
        monitor.stop();
        if (web != null) web.onPause();
        super.onPause();
    }
    @Override protected void onDestroy() {
        monitor.stop(); disposeWeb(); downloads.close(); super.onDestroy();
    }
}
