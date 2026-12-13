package com.yingqihao.fanble;
import android.Manifest;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.slider.Slider;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.google.android.material.textfield.TextInputLayout;
public class MainActivity extends AppCompatActivity implements BleFan.Listener {
    private BleFan fan;
    private TextView tvStatus;
    private TextView tvSpeed;
    private MaterialButton btnPower;
    private MaterialButton btnConn;
    private Slider slider;
    private ChipGroup chips;
    private TextInputLayout tilTimer;
    private MaterialAutoCompleteTextView etTimer;
    private MaterialSwitch swLr;
    private MaterialSwitch swUd;
    private ChipGroup chipsAngleLr;
    private ChipGroup chipsAngleUd;
    private SharedPreferences prefs;
    private boolean applying = false;
    private boolean oscLr = false;
    private boolean oscUd = false;
    private int angleLr = 0;
    private int angleUd = 0;
    private int curSpeed = 1;
    private long touchAt = 0;
    private boolean dragging = false;
    private static final int[] MODE_IDS = {0x01, 0x02, 0x03, 0x06};
    private static final String[] MODE_NAMES = {"智能", "宝宝", "正常", "暴风"};
    private static final String[] ANGLE_NAMES = {"30°", "45°", "60°", "90°", "120°"};
    private static final String[] ANGLE_NAMES_UD = {"30°", "45°", "60°", "90°", "120°", "180°"};
    private static final int[] ANGLE_VALS = {0x1E, 0x2D, 0x3C, 0x5A, 0x78};
    private static final int[] ANGLE_VALS_UD = {0x1E, 0x2D, 0x3C, 0x5A, 0x78, 0xB4};
    private final android.os.Handler h = new android.os.Handler(android.os.Looper.getMainLooper());
    @Override
    protected void onCreate(Bundle s) {
        super.onCreate(s);
        setContentView(R.layout.activity_main);
        tvStatus = findViewById(R.id.tvStatus);
        tvSpeed = findViewById(R.id.tvSpeed);
        btnPower = findViewById(R.id.btnPower);
        btnConn = findViewById(R.id.btnConn);
        slider = findViewById(R.id.sliderSpeed);
        chips = findViewById(R.id.chipGroup);
        tilTimer = findViewById(R.id.tilTimer);
        etTimer = findViewById(R.id.etTimer);
        swLr = findViewById(R.id.swLr);
        swUd = findViewById(R.id.swUd);
        chipsAngleLr = findViewById(R.id.chipsAngleLr);
        chipsAngleUd = findViewById(R.id.chipsAngleUd);
        prefs = getSharedPreferences("fan", MODE_PRIVATE);
        fan = new BleFan(this, this);
        String[] opts = new String[13];
        opts[0] = "不定时";
        for (int i = 1; i <= 12; i++) {
            opts[i] = i + " 小时";
        }
        etTimer.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, opts));
        etTimer.setText(opts[0], false);
        findViewById(R.id.btnTimer).setOnClickListener(v -> {
            int i = Math.max(0, indexOf(opts, etTimer.getText().toString()));
            fan.send(Proto.set(0x08, i == 0 ? 0x01 : 0xA0 + i));
        });
        btnConn.setOnClickListener(v -> {
            if (fan.isConnected()) {
                fan.close();
                setConn(false);
            } else {
                fan.connect();
            }
        });
        btnPower.setOnClickListener(v -> {
            boolean on = btnPower.getTag() != null && (int) btnPower.getTag() == 0x02;
            fan.send(Proto.set(0x01, on ? 0x01 : 0x02));
        });
        slider.addOnChangeListener((sl, value, fromUser) -> tvSpeed.setText(String.valueOf((int) value)));
        slider.addOnSliderTouchListener(new Slider.OnSliderTouchListener() {
            @Override
            public void onStartTrackingTouch(@NonNull Slider s) {
                dragging = true;
                touchAt = System.currentTimeMillis();
            }
            @Override
            public void onStopTrackingTouch(@NonNull Slider s) {
                dragging = false;
                int v2 = Math.max(1, Math.min(32, Math.round(s.getValue())));
                curSpeed = v2;
                if (s.getValue() != v2) {
                    s.setValue(v2);
                }
                fan.send(Proto.set(0x02, v2));
            }
        });
        findViewById(R.id.btnMinus).setOnClickListener(v -> stepSpeed(-1));
        findViewById(R.id.btnPlus).setOnClickListener(v -> stepSpeed(1));
        for (int i = 0; i < MODE_NAMES.length; i++) {
            Chip c = new Chip(this);
            c.setText(MODE_NAMES[i]);
            c.setCheckable(true);
            c.setTag(MODE_IDS[i]);
            c.setId(View.generateViewId());
            chips.addView(c);
        }
        chips.setOnCheckedStateChangeListener((g, ids) -> {
            if (ids.isEmpty()) {
                return;
            }
            Chip c = g.findViewById(ids.get(0));
            if (c != null && c.getTag() != null) {
                fan.send(Proto.set(0x04, (int) c.getTag()));
            }
        });
        swLr.setOnCheckedChangeListener((b, on) -> {
            oscLr = on;
            prefs.edit().putBoolean("lr", on).apply();
            if (!applying) {
                fan.send(Proto.set(0x03, on ? 0x12 : 0x11));
                if (on) {
                    resendAngle(0x05, 400);
                }
            }
        });
        swUd.setOnCheckedChangeListener((b, on) -> {
            oscUd = on;
            prefs.edit().putBoolean("ud", on).apply();
            if (!applying) {
                fan.send(Proto.set(0x03, on ? 0x22 : 0x21));
                if (on) {
                    resendAngle(0x06, 400);
                }
            }
        });
        buildAngleChips(chipsAngleLr, 0x05);
        buildAngleChips(chipsAngleUd, 0x06);
        applying = true;
        swLr.setChecked(prefs.getBoolean("lr", false));
        swUd.setChecked(prefs.getBoolean("ud", false));
        applying = false;
        restoreAngle(chipsAngleLr, prefs.getInt("lrAng", 0));
        restoreAngle(chipsAngleUd, prefs.getInt("udAng", 0));
        requestPerms();
    }
    private void buildAngleChips(ChipGroup g, int funcId) {
        int max = funcId == 0x06 ? 6 : 5;
        String[] names = funcId == 0x06 ? ANGLE_NAMES_UD : ANGLE_NAMES;
        for (int i = 0; i < max; i++) {
            Chip c = new Chip(this);
            c.setText(names[i]);
            c.setCheckable(true);
            c.setTag(i);
            c.setId(View.generateViewId());
            g.addView(c);
        }
        g.check(g.getChildAt(0).getId());
        g.setOnCheckedStateChangeListener((grp, ids) -> {
            if (ids.isEmpty()) {
                return;
            }
            Chip c = grp.findViewById(ids.get(0));
            if (c == null || c.getTag() == null) {
                return;
            }
            int idx = (int) c.getTag();
            int func = funcId;
            if (func == 0x05) {
                angleLr = idx;
            } else {
                angleUd = idx;
            }
            prefs.edit().putInt(func == 0x05 ? "lrAng" : "udAng", idx).apply();
            if (!applying) {
                sendAngle(func, idx);
            }
        });
    }
    private void sendAngle(int func, int idx) {
        int[] vals = func == 0x06 ? ANGLE_VALS_UD : ANGLE_VALS;
        if (idx < 0 || idx >= vals.length) {
            return;
        }
        fan.send(Proto.set(func, vals[idx]));
        boolean on = func == 0x05 ? oscLr : oscUd;
        if (on) {
            h.postDelayed(() -> fan.send(Proto.set(func, vals[idx])), 350);
        }
    }
    private void resendAngle(int func, long delay) {
        int idx = func == 0x05 ? angleLr : angleUd;
        int[] vals = func == 0x06 ? ANGLE_VALS_UD : ANGLE_VALS;
        if (idx < 0 || idx >= vals.length) {
            return;
        }
        h.postDelayed(() -> fan.send(Proto.set(func, vals[idx])), delay);
    }
    private void restoreAngle(ChipGroup g, int idx) {
        if (idx < 0 || idx >= g.getChildCount()) {
            return;
        }
        boolean old = applying;
        applying = true;
        g.check(g.getChildAt(idx).getId());
        applying = old;
    }
    private void stepSpeed(int delta) {
        int v2 = Math.max(1, Math.min(32, curSpeed + delta));
        curSpeed = v2;
        dragging = false;
        slider.setValue(v2);
        tvSpeed.setText(String.valueOf(v2));
        fan.send(Proto.set(0x02, v2));
    }
    private int indexOf(String[] a, String s) {
        for (int i = 0; i < a.length; i++) {
            if (a[i].equals(s)) {
                return i;
            }
        }
        return 0;
    }
    private void requestPerms() {
        if (Build.VERSION.SDK_INT >= 31) {
            ActivityCompat.requestPermissions(this, new String[]{
                    Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT}, 1);
        } else {
            ActivityCompat.requestPermissions(this, new String[]{
                    Manifest.permission.ACCESS_FINE_LOCATION}, 1);
        }
    }
    @Override
    public void onRequestPermissionsResult(int code, @NonNull String[] p, @NonNull int[] r) {
        super.onRequestPermissionsResult(code, p, r);
        boolean ok = true;
        for (int v : r) {
            if (v != PackageManager.PERMISSION_GRANTED) {
                ok = false;
            }
        }
        if (ok) {
            fan.connect();
        } else {
            tvStatus.setText("未授权蓝牙权限");
        }
    }
    @Override
    protected void onDestroy() {
        super.onDestroy();
        fan.close();
    }
    @Override
    public void onLog(String msg) {
        tvStatus.setText(msg);
    }
    @Override
    public void onState(int[] st) {
        if (st.length < 4) {
            return;
        }
        boolean power = st[0] == 0x02;
        btnPower.setTag(st[0]);
        btnPower.setText(power ? "运行中" : "已关机");
        int speed = st[1];
        curSpeed = speed;
        tvSpeed.setText(String.valueOf(speed));
        if (dragging && System.currentTimeMillis() - touchAt > 1200) {
            dragging = false;
        }
        if (!dragging && speed >= 1 && speed <= 32) {
            slider.setValue(speed);
            tvSpeed.setText(String.valueOf(speed));
        }
        int mode = st[3];
        boolean old = applying;
        applying = true;
        for (int i = 0; i < chips.getChildCount(); i++) {
            Chip c = (Chip) chips.getChildAt(i);
            if (c.getTag() != null && (int) c.getTag() == mode && !c.isChecked()) {
                c.setChecked(true);
            }
        }
        applying = old;
    }
    @Override
    public void onConn(boolean ok) {
        setConn(ok);
        if (ok) {
            tvStatus.setText("已连接 " + BleFan.MAC);
        }
    }
    private void setConn(boolean ok) {
        btnConn.setText(ok ? "断开" : "连接");
    }
}

