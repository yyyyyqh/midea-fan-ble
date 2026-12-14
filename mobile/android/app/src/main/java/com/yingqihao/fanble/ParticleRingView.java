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
import java.util.Random;
public class ParticleRingView extends View {
    private static final int COUNT = 20;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float[] ang = new float[COUNT];
    private final float[] spd = new float[COUNT];
    private final float[] off = new float[COUNT];
    private final float[] size = new float[COUNT];
    private final float[] base = new float[COUNT];
    private final Random rnd = new Random(20261214L);
    private ValueAnimator anim;
    private boolean running;
    private float boost;
    private float boostTarget;
    private long lastTick;
    public ParticleRingView(Context c, AttributeSet a) {
        super(c, a);
        for (int i = 0; i < COUNT; i++) {
            ang[i] = rnd.nextFloat() * 360f;
            spd[i] = 15f + rnd.nextFloat() * 30f;
            off[i] = (rnd.nextFloat() - 0.5f) * 3.2f;
            size[i] = 0.7f + rnd.nextFloat() * 0.7f;
            base[i] = 0.45f + rnd.nextFloat() * 0.45f;
        }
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
        float r0 = Math.min(cx, cy) * 0.912f;
        float dpf = getResources().getDisplayMetrics().density;
        float glow = 1f + boost * 0.9f;
        for (int i = 0; i < COUNT; i++) {
            float r = r0 + off[i] * dpf;
            for (int k = 2; k >= 0; k--) {
                float aa = (float) Math.toRadians(ang[i] - k * (1.5f + spd[i] * 0.04f));
                float x = cx + (float) Math.cos(aa) * r;
                float y = cy + (float) Math.sin(aa) * r;
                float al = base[i] * glow * (k == 0 ? 1f : 0.40f - k * 0.12f);
                if (al <= 0.02f) {
                    continue;
                }
                float rad = (k == 0 ? size[i] : size[i] * (0.7f - k * 0.12f)) * dpf;
                paint.setColor(0xFF6FDCFF);
                paint.setAlpha((int) (al * 60));
                cv.drawCircle(x, y, rad * 2.4f, paint);
                paint.setColor(0xFF9AEDFF);
                paint.setAlpha((int) (al * 190));
                cv.drawCircle(x, y, rad, paint);
                if (k == 0) {
                    paint.setColor(Color.WHITE);
                    paint.setAlpha((int) (al * 250));
                    cv.drawCircle(x, y, rad * 0.42f, paint);
                }
            }
        }
    }
    private void tick() {
        long now = SystemClock.uptimeMillis();
        float dt = lastTick == 0 ? 0f : Math.min(0.05f, (now - lastTick) / 1000f);
        lastTick = now;
        boost += (boostTarget - boost) * Math.min(1f, dt * 9f);
        float s = 1f + boost * 1.8f;
        for (int i = 0; i < COUNT; i++) {
            ang[i] = (ang[i] + spd[i] * s * dt) % 360f;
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
    public void setPress(boolean press) {
        boostTarget = press ? 1f : 0f;
    }
}