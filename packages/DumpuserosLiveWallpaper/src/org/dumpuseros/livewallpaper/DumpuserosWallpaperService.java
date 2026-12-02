package org.dumpuseros.livewallpaper;

import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.service.wallpaper.WallpaperService;
import android.view.MotionEvent;
import android.view.SurfaceHolder;

/** Hardware-accelerated reactive pulse & dot-matrix live wallpaper engine. */
public class DumpuserosWallpaperService extends WallpaperService {

    @Override
    public Engine onCreateEngine() {
        return new PulseEngine();
    }

    private class PulseEngine extends Engine
            implements SharedPreferences.OnSharedPreferenceChangeListener {

        private static final long FRAME_DELAY_MS = 32L; // ~31 fps: fluid & easy on Helio G90T battery
        private static final long RIPPLE_DURATION_MS = 950L;

        private final Handler handler = new Handler(Looper.getMainLooper());
        private final Paint bgPaint = new Paint();
        private final Paint orbPaintA = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint orbPaintB = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint dotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint wavePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint ripplePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path wavePath = new Path();
        private final Matrix shaderMatrixA = new Matrix();
        private final Matrix shaderMatrixB = new Matrix();

        private PresetTheme theme;
        private int width;
        private int height;
        private boolean visible;
        private float xOffset = 0.5f;
        private float rippleX = -1f;
        private float rippleY = -1f;
        private long rippleStartMs = 0L;
        private RadialGradient gradA;
        private RadialGradient gradB;
        private float orbRadiusA;
        private float orbRadiusB;

        private final Runnable drawLoop = this::drawFrame;

        @Override
        public void onCreate(SurfaceHolder surfaceHolder) {
            super.onCreate(surfaceHolder);
            setTouchEventsEnabled(true);
            setOffsetNotificationsEnabled(true);

            theme = PresetTheme.getSelected(DumpuserosWallpaperService.this);
            getSharedPreferences(PresetTheme.PREFS_NAME, MODE_PRIVATE)
                    .registerOnSharedPreferenceChangeListener(this);

            wavePaint.setStyle(Paint.Style.STROKE);
            wavePaint.setStrokeCap(Paint.Cap.ROUND);
            ripplePaint.setStyle(Paint.Style.STROKE);
        }

        @Override
        public void onDestroy() {
            visible = false;
            handler.removeCallbacks(drawLoop);
            getSharedPreferences(PresetTheme.PREFS_NAME, MODE_PRIVATE)
                    .unregisterOnSharedPreferenceChangeListener(this);
            super.onDestroy();
        }

        @Override
        public void onSharedPreferenceChanged(SharedPreferences sharedPreferences, String key) {
            if (PresetTheme.KEY_PRESET.equals(key)) {
                theme = PresetTheme.fromId(sharedPreferences.getString(key, PresetTheme.FLUX.id));
                rebuildShaders();
                if (visible) scheduleNext(0L);
            }
        }

        @Override
        public void onSurfaceChanged(SurfaceHolder holder, int format, int width, int height) {
            super.onSurfaceChanged(holder, format, width, height);
            this.width = width;
            this.height = height;
            rebuildShaders();
            if (visible) scheduleNext(0L);
        }

        @Override
        public void onSurfaceDestroyed(SurfaceHolder holder) {
            visible = false;
            handler.removeCallbacks(drawLoop);
            super.onSurfaceDestroyed(holder);
        }

        @Override
        public void onVisibilityChanged(boolean visible) {
            this.visible = visible;
            if (visible) {
                scheduleNext(0L);
            } else {
                handler.removeCallbacks(drawLoop);
            }
        }

        @Override
        public void onOffsetsChanged(
                float xOffset, float yOffset, float xOffsetStep, float yOffsetStep,
                int xPixelOffset, int yPixelOffset) {
            this.xOffset = xOffset;
        }

        @Override
        public void onTouchEvent(MotionEvent event) {
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_POINTER_DOWN) {
                rippleX = event.getX();
                rippleY = event.getY();
                rippleStartMs = SystemClock.uptimeMillis();
            }
            super.onTouchEvent(event);
        }

        private void rebuildShaders() {
            if (width <= 0 || height <= 0 || theme == null) return;
            orbRadiusA = Math.max(width, height) * 0.46f;
            orbRadiusB = Math.max(width, height) * 0.42f;

            gradA = new RadialGradient(
                    0f, 0f, orbRadiusA,
                    new int[]{withAlpha(theme.primaryAccent, 95), withAlpha(theme.primaryAccent, 24), 0x00000000},
                    new float[]{0f, 0.55f, 1f},
                    Shader.TileMode.CLAMP);
            gradB = new RadialGradient(
                    0f, 0f, orbRadiusB,
                    new int[]{withAlpha(theme.secondaryAccent, 85), withAlpha(theme.secondaryAccent, 20), 0x00000000},
                    new float[]{0f, 0.55f, 1f},
                    Shader.TileMode.CLAMP);

            orbPaintA.setShader(gradA);
            orbPaintB.setShader(gradB);
        }

        private void scheduleNext(long delayMs) {
            handler.removeCallbacks(drawLoop);
            handler.postDelayed(drawLoop, delayMs);
        }

        private void drawFrame() {
            if (!visible || width <= 0 || height <= 0) return;

            SurfaceHolder holder = getSurfaceHolder();
            Canvas canvas = null;
            try {
                canvas = holder.lockHardwareCanvas();
            } catch (Throwable ignored) {
                canvas = holder.lockCanvas();
            }

            if (canvas != null) {
                try {
                    renderScene(canvas, SystemClock.uptimeMillis());
                } finally {
                    holder.unlockCanvasAndPost(canvas);
                }
            }

            if (visible) {
                scheduleNext(FRAME_DELAY_MS);
            }
        }

        private void renderScene(Canvas canvas, long nowMs) {
            float t = nowMs * 0.001f;
            float parallax = (xOffset - 0.5f) * width * 0.16f;

            bgPaint.setColor(theme.bgColor);
            canvas.drawRect(0f, 0f, width, height, bgPaint);

            // Drifting ambient orbs
            float ax = width * 0.28f + (float) Math.sin(t * 0.42f) * width * 0.14f - parallax;
            float ay = height * 0.27f + (float) Math.cos(t * 0.31f) * height * 0.08f;
            shaderMatrixA.setTranslate(ax, ay);
            if (gradA != null) gradA.setLocalMatrix(shaderMatrixA);
            canvas.drawCircle(ax, ay, orbRadiusA, orbPaintA);

            float bx = width * 0.72f + (float) Math.cos(t * 0.37f) * width * 0.14f - parallax * 0.7f;
            float by = height * 0.72f + (float) Math.sin(t * 0.28f) * height * 0.08f;
            shaderMatrixB.setTranslate(bx, by);
            if (gradB != null) gradB.setLocalMatrix(shaderMatrixB);
            canvas.drawCircle(bx, by, orbRadiusB, orbPaintB);

            // Dot-matrix traveling wave grid
            float spacing = Math.max(44f, width / 18f);
            float baseRadius = Math.max(1.8f, spacing * 0.052f);
            long rippleAge = nowMs - rippleStartMs;
            boolean rippleActive = rippleX >= 0f && rippleAge >= 0L && rippleAge < RIPPLE_DURATION_MS;
            float rippleRadius = rippleActive ? (rippleAge / (float) RIPPLE_DURATION_MS) * width * 0.75f : 0f;

            for (float y = spacing * 0.7f; y < height; y += spacing) {
                float ny = y / height;
                for (float x = spacing * 0.7f; x < width; x += spacing) {
                    float wave = (float) Math.sin((x * 0.007f) - t * 1.9f + ny * 3.8f);
                    float boost = Math.max(0f, wave);
                    int alpha = (int) (18 + boost * 42);
                    int color = theme.dotHighlight;

                    if (rippleActive) {
                        float dx = x - rippleX;
                        float dy = y - rippleY;
                        float dist = (float) Math.sqrt(dx * dx + dy * dy);
                        float ringDiff = Math.abs(dist - rippleRadius);
                        if (ringDiff < spacing * 1.4f) {
                            float factor = 1f - (ringDiff / (spacing * 1.4f));
                            alpha = Math.min(220, alpha + (int) (160 * factor));
                            color = theme.primaryAccent;
                        }
                    }

                    dotPaint.setColor(withAlpha(color, alpha));
                    canvas.drawCircle(x, y, baseRadius + boost * 0.8f, dotPaint);
                }
            }

            // Dual pulse wave ribbons near lower-middle lock/home band
            float baseY = height * 0.62f;
            drawWaveRibbon(canvas, t, baseY, parallax * 0.4f, theme.secondaryAccent, 90, 3.2f, 1.0f);
            drawWaveRibbon(canvas, t + 1.1f, baseY + 18f, -parallax * 0.25f, theme.primaryAccent, 70, 2.2f, 0.7f);

            // Expanding touch ring
            if (rippleActive) {
                float progress = rippleAge / (float) RIPPLE_DURATION_MS;
                int ringAlpha = (int) ((1f - progress) * 140);
                ripplePaint.setColor(withAlpha(theme.secondaryAccent, ringAlpha));
                ripplePaint.setStrokeWidth(3.5f * (1f - progress * 0.5f));
                canvas.drawCircle(rippleX, rippleY, rippleRadius, ripplePaint);
            }
        }

        private void drawWaveRibbon(
                Canvas canvas, float t, float centerY, float phaseShift,
                int color, int alpha, float strokeWidth, float ampScale) {
            wavePath.reset();
            int steps = 28;
            float amp = height * 0.032f * ampScale;
            for (int i = 0; i <= steps; i++) {
                float frac = i / (float) steps;
                float x = frac * width;
                float env = (float) Math.sin(frac * Math.PI);
                float y = centerY
                        + (float) Math.sin(frac * 7.5f - t * 2.2f + phaseShift * 0.01f) * amp * env
                        + (float) Math.cos(frac * 13f + t * 1.4f) * (amp * 0.35f) * env;
                if (i == 0) {
                    wavePath.moveTo(x, y);
                } else {
                    wavePath.lineTo(x, y);
                }
            }
            wavePaint.setColor(withAlpha(color, alpha));
            wavePaint.setStrokeWidth(strokeWidth);
            canvas.drawPath(wavePath, wavePaint);
        }

        private int withAlpha(int color, int alpha) {
            int clamped = Math.max(0, Math.min(255, alpha));
            return (color & 0x00FFFFFF) | (clamped << 24);
        }
    }
}
