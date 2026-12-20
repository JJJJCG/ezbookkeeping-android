package io.github.jjjjcg.ezbookkeeping;

import android.Manifest;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;

public class SettingsActivity extends Ui {
    private final ActivityResultLauncher<String[]> permission = registerForActivityResult(
            new ActivityResultContracts.RequestMultiplePermissions(), ignored -> observe());
    private WifiMonitor monitor;
    private SharedPreferences prefs;
    private EditText external, local, name;
    private Switch enabled;
    private LinearLayout auto;
    private TextView hint;
    private Button capture;
    private String current = "";

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        monitor = new WifiMonitor(this);
        prefs = getSharedPreferences("settings", MODE_PRIVATE);
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        root.addView(scroll, -1, -1);
        LinearLayout page = column();
        page.setPadding(dp(20),dp(26),dp(20),dp(24));
        page.setFocusableInTouchMode(true);
        scroll.addView(page,-1,-2);
        LinearLayout brand = row();
        ImageView mark = new ImageView(this);
        mark.setBackground(round(R.color.iconBg,14));
        mark.setImageResource(R.drawable.book);
        brand.addView(mark,dp(46),dp(46));
        TextView word = title("ezBookkeeping",20);
        word.setPadding(dp(12),0,0,0);
        brand.addView(word,fill());
        brand.addView(text("v" + BuildConfig.VERSION_NAME,12,R.color.soft));
        page.addView(brand);
        add(page,title("连接你的账本",26),24);
        add(page,text("填写浏览器访问的站点地址。登录由你的服务器处理。",14,R.color.soft),6);

        LinearLayout main = group(page);
        add(main,title("外网地址",16),0);
        external = field(main, "https://books.example.com", "external", 101);
        add(main,text("默认使用此地址，支持端口和反向代理子路径。",13,R.color.soft),8);
        LinearLayout wifi = group(page);
        enabled = new Switch(this);
        enabled.setId(102);
        enabled.setText("指定 Wi-Fi 使用内网");
        enabled.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        enabled.setTextColor(getColor(R.color.text)); enabled.setTextSize(16);
        enabled.setChecked(prefs.getBoolean("enabled",false));
        enabled.setMinHeight(dp(46));
        wifi.addView(enabled,-1,-2);
        add(wifi,text("仅在 Wi-Fi 名称完全匹配时优先使用内网。未识别或无法连接时使用外网。",13,R.color.soft),2);
        auto = column();
        add(wifi,auto,6);
        add(auto,title("内网地址",14),12);
        local = field(auto, "https://nas.local:8080", "local", 103);
        add(auto,title("Wi-Fi 名称（SSID）",14),16);
        name = field(auto,"例如 Home_5G","ssid",104);
        name.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        name.setImeOptions(EditorInfo.IME_ACTION_DONE);
        add(auto,text("Android 读取 Wi-Fi 名称需要精确位置权限和系统定位。仅在前台识别网络，不获取坐标。",13,R.color.soft),10);
        hint = text("",13,R.color.soft);
        add(auto,hint,8);
        capture = action("使用当前 Wi-Fi", v -> {
            if (!WifiMonitor.granted(this)) requestLocation();
            else if (!current.isEmpty()) name.setText(current);
            else startActivity(new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS));
        });
        capture.setBackground(round(R.color.tint,14));
        add(auto,capture,8);
        enabled.setOnCheckedChangeListener((b,checked) -> {
            observe();
            if (checked && b.isPressed() && !WifiMonitor.granted(this)) requestLocation();
        });
        Button save = action("保存并打开账本", v -> save());
        save.setBackground(round(R.color.accent,24));
        save.setTextColor(getColor(R.color.onAccent));
        save.setTextSize(16); save.setMinimumHeight(dp(52));
        add(page,save,24);
        if (prefs.contains("external")) add(page,action("取消修改",v -> finish()),6);
        TextView note = text("地址和 Wi-Fi 名称仅保存在此设备。不同站点可能需要分别登录。",12,R.color.soft);
        note.setGravity(Gravity.CENTER);
        add(page,note,16);
    }

    private void requestLocation() {
        permission.launch(new String[]{Manifest.permission.ACCESS_COARSE_LOCATION,Manifest.permission.ACCESS_FINE_LOCATION});
    }

    private LinearLayout group(LinearLayout page) {
        LinearLayout group = column();
        group.setBackground(round(R.color.card,20));
        group.setPadding(dp(16),dp(15),dp(16),dp(17));
        add(page,group,16);
        return group;
    }

    private EditText field(LinearLayout parent,String placeholder,String key,int id) {
        EditText field = new EditText(this);
        field.setId(id); field.setSingleLine(true); field.setTextSize(16);
        field.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        field.setTextColor(getColor(R.color.text));
        field.setHintTextColor(getColor(R.color.soft));
        field.setHint(placeholder);
        field.setText(prefs.getString(key,""));
        field.setBackground(round(R.color.canvas,12));
        field.setPadding(dp(12),dp(12),dp(12),dp(12));
        field.setMinimumHeight(dp(50));
        add(parent,field,8);
        return field;
    }

    private void observe() {
        monitor.stop();
        auto.setVisibility(enabled.isChecked() ? View.VISIBLE : View.GONE);
        if (!enabled.isChecked()) return;
        current = ""; hint.setText("正在识别 Wi-Fi…");
        monitor.start(ssid -> {
            current = ssid;
            if (!WifiMonitor.granted(this)) {
                hint.setText("未获得精确位置权限，将使用外网。");
                capture.setText("授权识别 Wi-Fi");
            } else if (ssid.isEmpty()) {
                hint.setText("无法识别 Wi-Fi，请检查连接、系统定位和 VPN。");
                capture.setText("查看系统定位设置");
            } else {
                hint.setText("当前 Wi-Fi · " + ssid);
                capture.setText("使用当前 Wi-Fi");
            }
        });
    }

    private void save() {
        String pub, lan = "";
        try { pub = Routes.address(external.getText().toString()); }
        catch (IllegalArgumentException e) { external.setError(e.getMessage()); external.requestFocus(); return; }
        boolean use = enabled.isChecked();
        String ssid = name.getText().toString();
        if (use) {
            try { lan = Routes.address(local.getText().toString()); }
            catch (IllegalArgumentException e) { local.setError(e.getMessage()); local.requestFocus(); return; }
            if (ssid.trim().isEmpty() || ssid.equalsIgnoreCase("<unknown ssid>")) {
                name.setError("请填写或选择 Wi-Fi 名称"); name.requestFocus(); return;
            }
        }
        String internal = use ? lan : prefs.getString("local","");
        String warning = "";
        if (pub.startsWith("http:") || lan.startsWith("http:"))
            warning += "HTTP 没有加密，网络上的其他人可能看到登录凭据和账单。同名 Wi-Fi 也可能由他人创建。建议使用 HTTPS。\n\n";
        if (use && !WifiMonitor.granted(this)) warning += "尚未授权精确位置，将继续使用外网。\n\n";
        Runnable commit = () -> {
            prefs.edit().putString("external",pub).putString("local",internal)
                    .putBoolean("enabled",use).putString("ssid",ssid).apply();
            setResult(RESULT_OK);
            finish();
        };
        if (warning.isEmpty()) commit.run();
        else new AlertDialog.Builder(this).setTitle("确认连接设置").setMessage(warning.trim())
                .setNegativeButton("返回修改",null).setPositiveButton("继续保存",(d,w) -> commit.run()).show();
    }

    @Override protected void onResume() { super.onResume(); observe(); }
    @Override protected void onPause() { monitor.stop(); super.onPause(); }
}
