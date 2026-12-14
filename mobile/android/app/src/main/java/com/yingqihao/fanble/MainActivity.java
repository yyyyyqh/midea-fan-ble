package com.yingqihao.fanble;
import android.Manifest;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.slider.Slider;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Locale;
public class MainActivity extends AppCompatActivity implements BleFan.Listener {
    private BleFan fan;
    private TextView tvStatus;
    private TextView tvSpeed;
    private View btnPower;
    private View corePower;
    private ImageView ivPower;
    private RibbonRingView ringFx;
    private final boolean[] oscOpen = new boolean[2];
    private TextView tvPower;
    private MaterialButton btnConn;
    private Slider slider;
    private LinearLayout modeRow;
    private final ArrayList<ImageView> modeIcons = new ArrayList<>();
    private final ArrayList<TextView> modeLabels = new ArrayList<>();
    private ImageView ivIon;
    private TextView tvIon;
    private boolean ionOn = false;
    private android.animation.ObjectAnimator ionPulse;
    private int curMode = -1;
    private final ArrayList<android.animation.ObjectAnimator> modePulse = new ArrayList<>();
    private TextView tvTimer;
    private View ring1;
    private View ring2;
    private android.animation.ObjectAnimator anim1;
    private android.animation.ObjectAnimator anim2;
    private boolean powerOn = false;
    private int timerHours = 0;
    private ChipGroup chipsAngleLr;
    private ChipGroup chipsAngleUd;
    private SharedPreferences prefs;
    private boolean applying = false;
    private int curSpeed = 1;
    private long touchAt = 0;
    private boolean dragging = false;
    private static final int[] MODE_IDS = {0x03, 0x01, 0x02, 0x06};
    private static final String[] MODE_NAMES = {"正常风", "智能风", "宝宝风", "暴风风"};
    private static final int[] MODE_ICONS = {R.drawable.ic_mode_normal, R.drawable.ic_mode_smart, R.drawable.ic_mode_baby, R.drawable.ic_mode_storm};
    private static final String[] ANGLE_NAMES = {"30°", "60°", "90°", "120°"};
    private static final String[] ANGLE_NAMES_UD = {"30°", "60°", "90°", "120°", "180°"};
    private static final int[] ANGLE_VALS = {0x1E, 0x3C, 0x5A, 0x78};
    private static final int[] ANGLE_VALS_UD = {0x1E, 0x3C, 0x5A, 0x78, 0xB4};
    private final android.os.Handler h = new android.os.Handler(android.os.Looper.getMainLooper());
    private static final int KIND_TX = 0;
    private static final int KIND_RX = 1;
    private static final int KIND_INFO = 2;
    private static final ArrayList<LogRow> LOGS = new ArrayList<>();
    private static final SimpleDateFormat TS = new SimpleDateFormat("HH:mm:ss", Locale.getDefault());
    private View pageHome;
    private View pageLog;
    private TextView tvLog;
    private ScrollView scrollLog;
    private ChipGroup chipsLogFilter;
    private String[] filterNames = {"全部", "发送", "接收", "信息"};
    private int filterKind = -1;
    private long modeSyncAt = 0;
    private static class LogRow {
        long t;
        int kind;
        String text;
        LogRow(int kind, String text) {
            this.t = System.currentTimeMillis();
            this.kind = kind;
            this.text = text;
        }
    }
    @Override
    protected void onCreate(Bundle s) {
        super.onCreate(s);
        setContentView(R.layout.activity_main);
        tvStatus = findViewById(R.id.tvStatus);
        tvSpeed = findViewById(R.id.tvSpeed);
        btnPower = findViewById(R.id.btnPower);
        corePower = findViewById(R.id.corePower);
        ivPower = findViewById(R.id.ivPower);
        ringFx = findViewById(R.id.ringFx);
        tvPower = findViewById(R.id.tvPower);
        btnConn = findViewById(R.id.btnConn);
        slider = findViewById(R.id.sliderSpeed);
        modeRow = findViewById(R.id.modeRow);
        tvTimer = findViewById(R.id.tvTimer);
        ring1 = findViewById(R.id.ring1);
        ring2 = findViewById(R.id.ring2);
        chipsAngleLr = findViewById(R.id.chipsAngleLr);
        chipsAngleUd = findViewById(R.id.chipsAngleUd);
        prefs = getSharedPreferences("fan", MODE_PRIVATE);
        fan = new BleFan(this, this);
        setupLog();
        findViewById(R.id.btnTMinus).setOnClickListener(v -> stepTimer(-1));
        findViewById(R.id.btnTPlus).setOnClickListener(v -> stepTimer(1));
        btnConn.setOnClickListener(v -> {
            if (fan.isConnected()) {
                fan.close();
                setConn(false);
            } else {
                fan.connect();
            }
        });
        btnPower.setOnClickListener(v -> {
            boolean next = !powerOn;
            applyPowerUi(next);
            fan.send(Proto.set(0x01, next ? 0x02 : 0x01));
        });
        btnPower.setOnTouchListener((v, e) -> {
            int a = e.getActionMasked();
            if (a == android.view.MotionEvent.ACTION_DOWN) {
                v.animate().scaleX(0.955f).scaleY(0.955f).setDuration(90).start();
                v.setElevation(dp(4));
                ringFx.setPress(true);
            } else if (a == android.view.MotionEvent.ACTION_UP || a == android.view.MotionEvent.ACTION_CANCEL) {
                v.animate().scaleX(1f).scaleY(1f).setDuration(170)
                        .setInterpolator(new android.view.animation.OvershootInterpolator(2f)).start();
                v.setElevation(dp(12));
                ringFx.setPress(false);
            }
            return false;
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
                ringFx.setSpeed(v2);
                fan.send(Proto.set(0x02, v2));
            }
        });
        findViewById(R.id.btnMinus).setOnClickListener(v -> stepSpeed(-1));
        findViewById(R.id.btnPlus).setOnClickListener(v -> stepSpeed(1));
        buildModeRow();
        buildActionChips(chipsAngleLr, 0x05);
        buildActionChips(chipsAngleUd, 0x06);
        applyPowerUi(false);
        requestPerms();
    }
    private int dp(int v) {
        return Math.round(getResources().getDisplayMetrics().density * v);
    }
    private void buildModeRow() {
        modeRow.removeAllViews();
        modeIcons.clear();
        modeLabels.clear();
        modePulse.clear();
        for (int i = 0; i < MODE_IDS.length; i++) {
            LinearLayout item = new LinearLayout(this);
            item.setOrientation(LinearLayout.VERTICAL);
            item.setGravity(android.view.Gravity.CENTER);
            item.setPadding(0, dp(4), 0, dp(4));
            item.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            ImageView iv = new ImageView(this);
            iv.setLayoutParams(new LinearLayout.LayoutParams(dp(28), dp(28)));
            iv.setImageResource(MODE_ICONS[i]);
            TextView tv = new TextView(this);
            tv.setText(MODE_NAMES[i]);
            tv.setTextSize(11f);
            tv.setGravity(android.view.Gravity.CENTER);
            tv.setPadding(0, dp(4), 0, 0);
            item.addView(iv);
            item.addView(tv);
            final int idx = i;
            item.setOnClickListener(v -> selectMode(MODE_IDS[idx], true));
            modeRow.addView(item);
            modeIcons.add(iv);
            modeLabels.add(tv);
            modePulse.add(null);
        }
        LinearLayout ion = new LinearLayout(this);
        ion.setOrientation(LinearLayout.VERTICAL);
        ion.setGravity(android.view.Gravity.CENTER);
        ion.setPadding(0, dp(4), 0, dp(4));
        ion.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        ivIon = new ImageView(this);
        ivIon.setLayoutParams(new LinearLayout.LayoutParams(dp(28), dp(28)));
        ivIon.setImageResource(R.drawable.ic_ion);
        tvIon = new TextView(this);
        tvIon.setText("负离子");
        tvIon.setTextSize(11f);
        tvIon.setGravity(android.view.Gravity.CENTER);
        tvIon.setPadding(0, dp(4), 0, 0);
        ion.addView(ivIon);
        ion.addView(tvIon);
        ion.setOnClickListener(v -> {
            ionOn = !ionOn;
            applyIonUi();
            fan.send(Proto.set(0x07, ionOn ? 0x02 : 0x01));
        });
        modeRow.addView(ion);
        applyIonUi();
    }
    private void applyIonUi() {
        int color = ionOn ? 0xFF2196F3 : 0xFF9AA0A6;
        ivIon.setColorFilter(color);
        tvIon.setTextColor(color);
        if (ionPulse != null) {
            ionPulse.cancel();
            ionPulse = null;
            ivIon.setScaleX(1f);
            ivIon.setScaleY(1f);
        }
        if (ionOn) {
            pop(ivIon);
            h.postDelayed(() -> {
                if (ionOn && ionPulse == null) {
                    ionPulse = breath(ivIon);
                }
            }, 420);
        }
    }
    private void selectMode(int mode, boolean send) {
        boolean changed = mode != curMode;
        curMode = mode;
        for (int i = 0; i < MODE_IDS.length; i++) {
            boolean on = MODE_IDS[i] == mode;
            int color = on ? 0xFF2196F3 : 0xFF9AA0A6;
            modeIcons.get(i).setColorFilter(color);
            modeLabels.get(i).setTextColor(color);
            if (changed) {
                setModeAnim(i, on);
            }
        }
        if (send) {
            fan.send(Proto.set(0x04, mode));
        }
    }
    private void setModeAnim(int idx, boolean on) {
        android.animation.ObjectAnimator a = modePulse.get(idx);
        ImageView iv = modeIcons.get(idx);
        if (on) {
            pop(iv);
            final int id = idx;
            h.postDelayed(() -> {
                if (curMode != MODE_IDS[id] || modePulse.get(id) != null) {
                    return;
                }
                android.animation.ObjectAnimator b = breath(iv);
                modePulse.set(id, b);
            }, 420);
        } else if (a != null) {
            a.cancel();
            modePulse.set(idx, null);
            iv.setScaleX(1f);
            iv.setScaleY(1f);
        }
    }
    private void pop(View v) {
        v.animate().cancel();
        v.setScaleX(1f);
        v.setScaleY(1f);
        v.animate().scaleX(1.35f).scaleY(1.35f).setDuration(150)
                .setInterpolator(new android.view.animation.DecelerateInterpolator())
                .withEndAction(() -> v.animate().scaleX(1f).scaleY(1f).setDuration(240)
                        .setInterpolator(new android.view.animation.OvershootInterpolator()).start())
                .start();
    }
    private android.animation.ObjectAnimator breath(View v) {
        android.animation.ObjectAnimator a = android.animation.ObjectAnimator.ofPropertyValuesHolder(v,
                android.animation.PropertyValuesHolder.ofFloat("scaleX", 1f, 1.12f),
                android.animation.PropertyValuesHolder.ofFloat("scaleY", 1f, 1.12f));
        a.setDuration(1100);
        a.setStartDelay(60);
        a.setRepeatMode(android.animation.ValueAnimator.REVERSE);
        a.setRepeatCount(android.animation.ValueAnimator.INFINITE);
        a.setInterpolator(new android.view.animation.AccelerateDecelerateInterpolator());
        a.start();
        return a;
    }
    private void stepTimer(int delta) {
        timerHours = Math.max(0, Math.min(12, timerHours + delta));
        tvTimer.setText(timerHours == 0 ? getString(R.string.timer_off) : timerHours + " 小时");
        fan.send(Proto.set(0x08, timerHours == 0 ? 0x01 : 0xA0 + timerHours));
    }
    private void applyPowerUi(boolean on) {
        powerOn = on;
        tvPower.setText(on ? getString(R.string.on) : getString(R.string.off));
        btnPower.setBackgroundResource(on ? R.drawable.power_halo_on : R.drawable.power_halo_off);
        corePower.setBackgroundResource(on ? R.drawable.power_core_on : R.drawable.power_core_off);
        int fg = on ? 0xFFFFFFFF : 0xFFB8C0C8;
        tvPower.setTextColor(on ? 0xFF8AC6FF : 0xFF9AA0A6);
        ivPower.setColorFilter(fg);
        if (on) {
            startRings();
        } else {
            stopRings();
        }
        ringFx.setRunning(on);
        if (!on) {
            oscOpen[0] = false;
            oscOpen[1] = false;
        }
    }
    private void startRings() {
        if (anim1 != null) {
            return;
        }
        ring1.setVisibility(View.VISIBLE);
        ring2.setVisibility(View.VISIBLE);
        anim1 = pulse(ring1, 1800, 0);
        anim2 = pulse(ring2, 2600, 500);
    }
    private void stopRings() {
        if (anim1 != null) {
            anim1.cancel();
            anim1 = null;
        }
        if (anim2 != null) {
            anim2.cancel();
            anim2 = null;
        }
        ring1.setVisibility(View.INVISIBLE);
        ring2.setVisibility(View.INVISIBLE);
        ring1.setScaleX(1f);
        ring1.setScaleY(1f);
        ring1.setAlpha(1f);
        ring2.setScaleX(1f);
        ring2.setScaleY(1f);
        ring2.setAlpha(1f);
    }
    private android.animation.ObjectAnimator pulse(View v, int dur, int delay) {
        android.animation.PropertyValuesHolder px = android.animation.PropertyValuesHolder.ofFloat("scaleX", 1f, 1.32f);
        android.animation.PropertyValuesHolder py = android.animation.PropertyValuesHolder.ofFloat("scaleY", 1f, 1.32f);
        android.animation.PropertyValuesHolder pa = android.animation.PropertyValuesHolder.ofFloat("alpha", 0.8f, 0f);
        android.animation.ObjectAnimator a = android.animation.ObjectAnimator.ofPropertyValuesHolder(v, px, py, pa);
        a.setDuration(dur);
        a.setStartDelay(delay);
        a.setRepeatCount(android.animation.ValueAnimator.INFINITE);
        a.setInterpolator(new android.view.animation.AccelerateDecelerateInterpolator());
        a.start();
        return a;
    }
    private void styleChip(Chip c) {
        c.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 12f);
        c.setChipStartPadding(6f);
        c.setChipEndPadding(6f);
        c.setChipMinHeight(dp(30));
        c.setMinHeight(dp(30));
        c.setMinimumHeight(dp(30));
        c.setEnsureMinTouchTargetSize(false);
        c.setMinHeight(0);
        c.setMinimumHeight(0);
        c.setCheckedIconVisible(false);
    }
    private void buildActionChips(ChipGroup g, int funcId) {
        int[] vals = funcId == 0x06 ? ANGLE_VALS_UD : ANGLE_VALS;
        String[] names = funcId == 0x06 ? ANGLE_NAMES_UD : ANGLE_NAMES;
        Chip off = new Chip(this);
        styleChip(off);
        off.setText(R.string.osc_off);
        off.setCheckable(false);
        off.setTag(-1);
        off.setId(View.generateViewId());
        g.addView(off);
        for (int i = 0; i < vals.length; i++) {
            Chip c = new Chip(this);
            styleChip(c);
            c.setText(names[i]);
            c.setCheckable(false);
            c.setTag(vals[i]);
            c.setId(View.generateViewId());
            g.addView(c);
        }
        g.setOnClickListener(v -> {
        });
        for (int i = 0; i < g.getChildCount(); i++) {
            View v = g.getChildAt(i);
            v.setOnClickListener(x -> {
                if (x.getTag() == null) {
                    return;
                }
                int tag = (int) x.getTag();
                int idx = funcId == 0x05 ? 0 : 1;
                if (tag < 0) {
                    fan.send(Proto.set(0x03, funcId == 0x05 ? 0x11 : 0x21));
                    oscOpen[idx] = false;
                    return;
                }
                if (oscOpen[idx]) {
                    fan.send(Proto.set(funcId, tag));
                } else {
                    fan.send(Proto.set(0x03, funcId == 0x05 ? 0x12 : 0x22));
                    h.postDelayed(() -> fan.send(Proto.set(funcId, tag)), 300);
                    oscOpen[idx] = true;
                }
            });
        }
    }
    private void stepSpeed(int delta) {
        int v2 = Math.max(1, Math.min(32, curSpeed + delta));
        curSpeed = v2;
        dragging = false;
        slider.setValue(v2);
        tvSpeed.setText(String.valueOf(v2));
        ringFx.setSpeed(v2);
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
        addLog(KIND_INFO, msg);
    }
    @Override
    public void onFrame(boolean tx, byte[] data) {
        byte[] plain = Proto.crypt(data);
        String hex = hexOf(plain);
        String tag = frameTag(tx, plain);
        addLog(tx ? KIND_TX : KIND_RX, (tx ? "→ " : "← ") + tag + hex);
    }
    private String hexOf(byte[] d) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < d.length; i++) {
            if (i > 0) {
                b.append(' ');
            }
            b.append(String.format("%02X", d[i]));
        }
        return b.toString();
    }
    private String frameTag(boolean tx, byte[] d) {
        if (d.length < 8 || (d[0] & 0xFF) != 0xA5 || (d[1] & 0xFF) != 0x5A) {
            return "原始 ";
        }
        int type = d[2] & 0xFF;
        if (type == 0x03) {
            return "状态 ";
        }
        if (type != 0x01) {
            return "其它 ";
        }
        int fid = d[7] & 0xFF;
        String name;
        switch (fid) {
            case 0x00:
                name = "查询";
                break;
            case 0x01:
                name = "开关";
                break;
            case 0x02:
                name = "风速";
                break;
            case 0x03:
                name = "风向";
                break;
            case 0x04:
                name = "模式";
                break;
            case 0x05:
                name = "左右角度";
                break;
            case 0x06:
                name = "上下角度";
                break;
            case 0x07:
                name = "负离子";
                break;
            case 0x08:
                name = "定时";
                break;
            default:
                name = "功能" + String.format("%02X", fid);
        }
        String kind = tx ? "指令" : "应答";
        return kind + "/" + name + " ";
    }
    private void setupLog() {
        pageHome = findViewById(R.id.pageHome);
        pageLog = findViewById(R.id.pageLog);
        tvLog = findViewById(R.id.tvLog);
        scrollLog = findViewById(R.id.scrollLog);
        chipsLogFilter = findViewById(R.id.chipsLogFilter);
        for (int i = 0; i < filterNames.length; i++) {
            Chip c = new Chip(this);
            c.setText(filterNames[i]);
            c.setCheckable(true);
            c.setTag(i - 1);
            c.setId(View.generateViewId());
            chipsLogFilter.addView(c);
        }
        chipsLogFilter.check(chipsLogFilter.getChildAt(0).getId());
        chipsLogFilter.setOnCheckedStateChangeListener((g, ids) -> {
            if (ids.isEmpty()) {
                return;
            }
            Chip c = g.findViewById(ids.get(0));
            filterKind = c == null || c.getTag() == null ? -1 : (int) c.getTag();
            renderLog();
        });
        findViewById(R.id.btnClearLog).setOnClickListener(v -> {
            LOGS.clear();
            renderLog();
        });
        findViewById(R.id.btnCopyLog).setOnClickListener(v -> {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            cm.setPrimaryClip(ClipData.newPlainText("fanlog", tvLog.getText().toString()));
            Toast.makeText(this, "日志已复制", Toast.LENGTH_SHORT).show();
        });
        BottomNavigationView nav = findViewById(R.id.nav);
        nav.setOnItemSelectedListener(item -> {
            boolean home = item.getItemId() == R.id.navHome;
            pageHome.setVisibility(home ? View.VISIBLE : View.GONE);
            pageLog.setVisibility(home ? View.GONE : View.VISIBLE);
            if (!home) {
                renderLog();
            }
            return true;
        });
        renderLog();
    }
    private void addLog(int kind, String text) {
        LOGS.add(new LogRow(kind, text));
        while (LOGS.size() > 500) {
            LOGS.remove(0);
        }
        if (pageLog != null && pageLog.getVisibility() == View.VISIBLE) {
            renderLog();
        }
    }
    private void renderLog() {
        if (tvLog == null) {
            return;
        }
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < LOGS.size(); i++) {
            LogRow r = LOGS.get(i);
            if (filterKind >= 0 && r.kind != filterKind) {
                continue;
            }
            b.append(TS.format(new Date(r.t))).append("  ").append(r.text).append('\n');
        }
        if (b.length() == 0) {
            b.append(getString(R.string.log_empty));
        }
        tvLog.setText(b.toString());
        scrollLog.post(() -> scrollLog.fullScroll(View.FOCUS_DOWN));
    }
    @Override
    public void onState(int[] st) {
        if (st.length < 4) {
            return;
        }
        boolean power = st[0] == 0x02;
        btnPower.setTag(st[0]);
        if (power != powerOn) {
            applyPowerUi(power);
        }
        int speed = st[1];
        curSpeed = speed;
        ringFx.setSpeed(speed);
        tvSpeed.setText(String.valueOf(speed));
        if (dragging && System.currentTimeMillis() - touchAt > 1200) {
            dragging = false;
        }
        if (!dragging && speed >= 1 && speed <= 32) {
            slider.setValue(speed);
            tvSpeed.setText(String.valueOf(speed));
        }
        int mode = st[3];
        modeSyncAt = System.currentTimeMillis();
        selectMode(mode, false);
        if (st.length > 7) {
            int t = st[7] & 0xFF;
            int hours = (t >= 0xA1 && t <= 0xAC) ? t - 0xA0 : 0;
            timerHours = hours;
            tvTimer.setText(hours == 0 ? getString(R.string.timer_off) : hours + " 小时");
        }
        if (st.length > 6) {
            boolean ion = (st[6] & 0xFF) == 0x02;
            if (ion != ionOn) {
                ionOn = ion;
                applyIonUi();
            }
        }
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







