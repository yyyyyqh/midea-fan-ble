package com.yingqihao.fanble;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.LinearInterpolator;
public class RibbonRingView extends View {
    private static final int SEG = 84;
    private static final float[] HEAD = {0f, 180f};
    private static final int[] DIR = {1, -1};
    private static final int[] WAVES = {3, 2};
    private static final float[] AMP = {6.0f, 3.8f};
    private static final float[] SPAN = {160f, 210f};
    private static final float[] WIDTH = {3.2f, 2.2f};
    private final Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint core = new Paint(Paint.ANTI_ALIAS_FLAG);
    private ValueAnimator anim;
    private boolean running;
    private float speedDeg = 63f;
    private float boost;
    private float boostTarget;
    private long lastTick;
    public RibbonRingView(Context c, AttributeSet a) {
        super(c, a);
        glow.setStyle(Paint.Style.STROKE);
        glow.setStrokeCap(Paint.Cap.ROUND);
        core.setStyle(Paint.Style.STROKE);
        core.setStrokeCap(Paint.Cap.ROUND);
        setClickable(false);
        setFocusable(false);
    }
    @Override
    protected void onDraw(Canvas cv) {
        if (!running) {
            return;
        }
        float cx = getWidth() / 2f;
        float cy = getHeight() / 2f;
        float r0 = Math.min(cx, cy) * 0.90f;
        float dpf = getResources().getDisplayMetrics().density;
        float inten = 1f + boost * 0.55f;
        for (int b = 0; b < HEAD.length; b++) {
            drawRibbon(cv, cx, cy, r0, HEAD[b], b, dpf, inten);
        }
    }
    private void drawRibbon(Canvas cv, float cx, float cy, float r0, float head, int b, float dpf, float inten) {
        float amp = AMP[b] * dpf;
        float w = WIDTH[b] * dpf;
        float x0 = 0f;
        float y0 = 0f;
        float hx = 0f;
        float hy = 0f;
        for (int i = 0; i <= SEG; i++) {
            float t = i / (float) SEG;
            float a = (float) Math.toRadians(head - DIR[b] * t * SPAN[b]);
            float r = r0 + amp * (float) Math.sin(WAVES[b] * a + b * 1.1f);
            float x1 = cx + (float) Math.cos(a) * r;
            float y1 = cy + (float) Math.sin(a) * r;
            if (i == 0) {
                hx = x1;
                hy = y1;
            }
            if (i > 0) {
                float fade = (float) Math.pow(1f - t, 1.5f) * inten;
                glow.setColor(0xFF5FD8FF);
                glow.setAlpha((int) Math.min(255, 90 * fade));
                glow.setStrokeWidth(w * (1f - 0.35f * t) * 2.6f);
                cv.drawLine(x0, y0, x1, y1, glow);
                core.setColor(t < 0.08f ? 0xFFFFFFFF : 0xFF9FEBFF);
                core.setAlpha((int) Math.min(255, 235 * fade));
                core.setStrokeWidth(w * (1f - 0.3f * t));
                cv.drawLine(x0, y0, x1, y1, core);
            }
            x0 = x1;
            y0 = y1;
        }
        core.setStyle(Paint.Style.FILL);
        core.setColor(Color.WHITE);
        core.setAlpha((int) Math.min(255, 240 * inten));
        cv.drawCircle(hx, hy, w * 0.55f, core);
        core.setStyle(Paint.Style.STROKE);
    }
    private void tick() {
        long now = SystemClock.uptimeMillis();
        float dt = lastTick == 0 ? 0f : Math.min(0.05f, (now - lastTick) / 1000f);
        lastTick = now;
        boost += (boostTarget - boost) * Math.min(1f, dt * 9f);
        float deg = speedDeg * (1f + boost * 0.8f) * dt;
        for (int i = 0; i < HEAD.length; i++) {
            HEAD[i] = (HEAD[i] + DIR[i] * deg) % 360f;
        }
        invalidate();
    }
    public void setRunning(boolean run) {
        if (running == run) {
            return;
        }
        running = run;
        if (run) {
            lastTick = 0;
            boost = 0f;
            boostTarget = 0f;
            if (anim == null) {
                anim = ValueAnimator.ofFloat(0f, 1f);
                anim.setDuration(1000);
                anim.setRepeatCount(ValueAnimator.INFINITE);
                anim.setInterpolator(new LinearInterpolator());
                anim.addUpdateListener(a -> tick());
            }
            if (!anim.isStarted()) {
                anim.start();
            }
            setVisibility(VISIBLE);
        } else {
            if (anim != null) {
                anim.cancel();
            }
            boost = 0f;
            boostTarget = 0f;
            setVisibility(INVISIBLE);
        }
    }
    public void setSpeed(int speed) {
        int s = Math.max(1, Math.min(32, speed));
        speedDeg = 12f + s * 3.2f;
    }
    public void setPress(boolean press) {
        boostTarget = press ? 1f : 0f;
    }
}