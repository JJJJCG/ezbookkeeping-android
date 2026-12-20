package io.github.jjjjcg.ezbookkeeping;

import android.content.Intent;
import android.net.Uri;
import android.util.Base64;
import android.webkit.CookieManager;
import android.webkit.URLUtil;
import android.webkit.WebView;
import android.widget.Toast;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import org.json.JSONObject;
import org.json.JSONTokener;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** System "save as" picker; no broad storage permission or JavaScript bridge. */
final class Downloads {
    private final Ui owner;
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final ActivityResultLauncher<Intent> picker;
    private String link, data;
    private boolean waiting;

    Downloads(Ui owner) {
        this.owner = owner;
        picker = owner.registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
            String url = link, encoded = data;
            link = data = null;
            waiting = false;
            if (result.getResultCode() != Ui.RESULT_OK || result.getData() == null) return;
            Uri target = result.getData().getData();
            if (target == null || !"content".equals(target.getScheme()) || (url == null && encoded == null)) return;
            String cookie = url == null ? null : CookieManager.getInstance().getCookie(url);
            io.submit(() -> {
                try (OutputStream out = owner.getContentResolver().openOutputStream(target,"wt")) {
                    if (encoded != null) out.write(Base64.decode(encoded,Base64.DEFAULT));
                    else stream(url,cookie,out);
                } catch (Exception e) { message("下载失败，请使用浏览器导出"); return; }
                message("文件已保存");
            });
        });
    }

    private static void stream(String url,String cookie,OutputStream out) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
        try {
            conn.setConnectTimeout(12000); conn.setReadTimeout(30000);
            conn.setInstanceFollowRedirects(false);
            if (cookie != null) conn.setRequestProperty("Cookie",cookie);
            if (conn.getResponseCode() != 200) throw new java.io.IOException();
            try (InputStream in = conn.getInputStream()) {
                byte[] buf = new byte[32768];
                for (int n; (n=in.read(buf)) != -1;) out.write(buf,0,n);
            }
        } finally { conn.disconnect(); }
    }

    void offer(WebView view,String origin,String url,String disposition,String type) {
        if (waiting || url == null) return;
        boolean blob = url.startsWith("blob:");
        if (!Routes.sameOrigin(origin,blob ? url.substring(5) : url)) { message("只支持当前站点的下载"); return; }
        waiting = true;
        String mime = type == null || type.isEmpty() ? "application/octet-stream" : type;
        String filename = URLUtil.guessFileName(url,disposition,mime);
        if (!blob) { link = url; choose(filename,mime); return; }
        // Read a user-initiated, same-origin blob only. No native object is exposed.
        String js = "(()=>{let r=new XMLHttpRequest();r.open('GET',"+JSONObject.quote(url)+",false);"
                + "r.overrideMimeType('text/plain; charset=x-user-defined');r.send();"
                + "if(r.status!==200||r.responseText.length>8388608)return null;"
                + "return btoa(r.responseText.replace(/[\\s\\S]/g,c=>String.fromCharCode(c.charCodeAt(0)&255)))})()";
        view.evaluateJavascript(js, value -> {
            if (owner.isDestroyed()) return;
            try {
                Object v = new JSONTokener(value).nextValue();
                if (v instanceof String) { data = (String)v; choose(filename,mime); return; }
            } catch (Exception ignored) {}
            waiting = false; message("文件过大或网页无法导出，请在浏览器中保存");
        });
    }

    private void choose(String filename,String type) {
        try {
            picker.launch(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                    .setType(type).putExtra(Intent.EXTRA_TITLE,filename));
        } catch (RuntimeException e) {
            link = data = null; waiting = false; message("无法打开系统文件选择器");
        }
    }

    private void message(String text) {
        owner.runOnUiThread(() -> { if (!owner.isDestroyed()) Toast.makeText(owner,text,Toast.LENGTH_SHORT).show(); });
    }
    void close() { io.shutdown(); }
}
