package io.github.jjjjcg.ezbookkeeping;

import android.content.res.Configuration;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.activity.ComponentActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

abstract class Ui extends ComponentActivity {
    LinearLayout root;
    int dp(int n) { return Math.round(n * getResources().getDisplayMetrics().density); }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        root = column();
        setContentView(root);
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            Insets p = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.displayCutout() | WindowInsetsCompat.Type.ime());
            v.setPadding(p.left,p.top,p.right,p.bottom);
            return WindowInsetsCompat.CONSUMED;
        });
        paintBars();
    }

    void paintBars() {
        boolean light = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                != Configuration.UI_MODE_NIGHT_YES;
        root.setBackgroundColor(getColor(R.color.canvas));
        var control = WindowCompat.getInsetsController(getWindow(), root);
        control.setAppearanceLightStatusBars(light);
        control.setAppearanceLightNavigationBars(light);
        getWindow().setStatusBarColor(getColor(R.color.canvas));
        getWindow().setNavigationBarColor(getColor(R.color.canvas));
    }

    LinearLayout column() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }
    LinearLayout row() {
        LinearLayout l = new LinearLayout(this);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }
    GradientDrawable round(int color, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setCornerRadius(dp(radius));
        d.setColor(getColor(color));
        return d;
    }
    TextView text(String value, int sp, int color) {
        TextView t = new TextView(this);
        t.setText(value); t.setTextSize(sp); t.setTextColor(getColor(color));
        t.setLineSpacing(dp(2),1);
        return t;
    }
    TextView title(String value, int sp) {
        TextView t = text(value, sp, R.color.text);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }
    Button action(String label, View.OnClickListener listener) {
        Button b = new Button(this, null, android.R.attr.borderlessButtonStyle);
        b.setAllCaps(false); b.setText(label); b.setTextSize(14);
        b.setTextColor(getColor(R.color.accent));
        b.setMinWidth(0); b.setMinimumWidth(0);
        b.setPadding(dp(12),0,dp(12),0);
        b.setOnClickListener(listener);
        return b;
    }
    void add(LinearLayout parent, View view, int gap) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1,-2);
        p.topMargin = dp(gap);
        parent.addView(view,p);
    }
    LinearLayout.LayoutParams fill() { return new LinearLayout.LayoutParams(0,-2,1f); }
}
