package com.a11ybox;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.Handler;
import android.os.Looper;
import android.util.AttributeSet;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AbsListView;
import android.widget.ScrollView;

public class GlassLayer extends View {

    private View source;
    private Bitmap small;
    private int sw, sh;

    private final Paint pic = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint spec = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint shade = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint edge = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint lens = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint noisePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private Bitmap noise;
    private final Path ring = new Path();
    private final Path inner = new Path();
    private final Path outer = new Path();
    private final Path clip = new Path();
    private final RectF dst = new RectF();
    private final RectF tmp = new RectF();

    private final Handler h = new Handler(Looper.getMainLooper());
    private long last;
    private Runnable pending;

    public GlassLayer(Context c) {
        this(c, null);
    }

    public GlassLayer(Context c, AttributeSet a) {
        super(c, a);
        setWillNotDraw(false);
        setLayerType(LAYER_TYPE_SOFTWARE, null);
        fill.setColor(0xFAFAFC);
        pic.setFilterBitmap(true);
        lens.setFilterBitmap(true);
        lens.setAlpha(96);
        noisePaint.setAlpha(7);
    }

    public void setSource(View v) {
        source = v;
        capture();
    }

    public void refresh() {
        capture();
    }

    public void refreshThrottled() {
        long now = System.currentTimeMillis();
        if (now - last < 70) {
            if (pending == null) {
                pending = () -> {
                    pending = null;
                    last = System.currentTimeMillis();
                    capture();
                };
                h.postDelayed(pending, 80);
            }
            return;
        }
        last = now;
        capture();
    }

    public void bindScrollables(View root) {
        if (root == null) return;
        if (root instanceof ScrollView) {
            ((ScrollView) root).setOnScrollChangeListener(
                    (v, x, y, ox, oy) -> refreshThrottled());
        } else if (root instanceof AbsListView) {
            ((AbsListView) root).setOnScrollListener(new AbsListView.OnScrollListener() {
                @Override
                public void onScrollStateChanged(AbsListView v, int state) {
                    refreshThrottled();
                }

                @Override
                public void onScroll(AbsListView v, int a, int b, int c) {
                    refreshThrottled();
                }
            });
        }
        if (root instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) root;
            for (int i = 0; i < g.getChildCount(); i++) bindScrollables(g.getChildAt(i));
        }
    }

    private void capture() {
        final View s = source;
        int w = getWidth();
        int h = getHeight();
        if (s == null || w <= 0 || h <= 0) return;

        int[] sl = new int[2];
        int[] gl = new int[2];
        s.getLocationInWindow(sl);
        getLocationInWindow(gl);
        float dx = gl[0] - sl[0];
        float dy = gl[1] - sl[1];

        int bw = Math.max(2, w / 7);
        int bh = Math.max(2, h / 7);
        if (small == null || sw != bw || sh != bh) {
            small = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888);
            sw = bw;
            sh = bh;
        }
        try {
            Canvas cv = new Canvas(small);
            cv.drawColor(0xFFF4F4F7);
            float k = (float) bw / w;
            cv.scale(k, k);
            cv.translate(-dx, -dy);
            s.draw(cv);
        } catch (Throwable ignored) {
        }
        blur(small);
        invalidate();
    }

    private void blur(Bitmap b) {
        int w = b.getWidth();
        int h = b.getHeight();
        int[] px = new int[w * h];
        b.getPixels(px, 0, w, 0, 0, w, h);
        for (int pass = 0; pass < 3; pass++) {
            boxH(px, w, h, 4);
            boxV(px, w, h, 4);
        }
        b.setPixels(px, 0, w, 0, 0, w, h);
    }

    private static void boxH(int[] px, int w, int h, int r) {
        int span = r * 2 + 1;
        int[] line = new int[w];
        for (int y = 0; y < h; y++) {
            int base = y * w;
            for (int x = 0; x < w; x++) line[x] = px[base + x];
            int sr = 0, sg = 0, sb = 0;
            for (int i = -r; i <= r; i++) {
                int v = line[Math.max(0, Math.min(w - 1, i))];
                sr += (v >> 16) & 0xFF;
                sg += (v >> 8) & 0xFF;
                sb += v & 0xFF;
            }
            for (int x = 0; x < w; x++) {
                px[base + x] = 0xFF000000 | ((sr / span) << 16) | ((sg / span) << 8) | (sb / span);
                int out = line[Math.max(0, Math.min(w - 1, x - r))];
                int in = line[Math.max(0, Math.min(w - 1, x + r + 1))];
                sr += ((in >> 16) & 0xFF) - ((out >> 16) & 0xFF);
                sg += ((in >> 8) & 0xFF) - ((out >> 8) & 0xFF);
                sb += (in & 0xFF) - (out & 0xFF);
            }
        }
    }

    private static void boxV(int[] px, int w, int h, int r) {
        int span = r * 2 + 1;
        int[] line = new int[h];
        for (int x = 0; x < w; x++) {
            for (int y = 0; y < h; y++) line[y] = px[y * w + x];
            int sr = 0, sg = 0, sb = 0;
            for (int i = -r; i <= r; i++) {
                int v = line[Math.max(0, Math.min(h - 1, i))];
                sr += (v >> 16) & 0xFF;
                sg += (v >> 8) & 0xFF;
                sb += v & 0xFF;
            }
            for (int y = 0; y < h; y++) {
                px[y * w + x] = 0xFF000000 | ((sr / span) << 16) | ((sg / span) << 8) | (sb / span);
                int out = line[Math.max(0, Math.min(h - 1, y - r))];
                int in = line[Math.max(0, Math.min(h - 1, y + r + 1))];
                sr += ((in >> 16) & 0xFF) - ((out >> 16) & 0xFF);
                sg += ((in >> 8) & 0xFF) - ((out >> 8) & 0xFF);
                sb += (in & 0xFF) - (out & 0xFF);
            }
        }
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        capture();
    }

    @Override
    protected void onDraw(Canvas cv) {
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;
        float rr = h / 2f;

        clip.reset();
        clip.addRoundRect(new RectF(0, 0, w, h), rr, rr, Path.Direction.CW);

        cv.save();
        cv.clipPath(clip);

        if (small != null) {
            dst.set(0, 0, w, h);
            cv.drawBitmap(small, null, dst, pic);
        } else {
            cv.drawRect(0, 0, w, h, fill);
        }

        fill.setShader(null);
        fill.setColor(0xC4FAFAFC);
        cv.drawRect(0, 0, w, h, fill);

        spec.setShader(new LinearGradient(0, 0, w * 0.55f, h * 1.25f,
                0x4DFFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
        cv.drawRect(0, 0, w, h, spec);
        spec.setShader(null);

        shade.setShader(new LinearGradient(0, h * 0.62f, 0, h,
                0x00FFFFFF, 0x0D000000, Shader.TileMode.CLAMP));
        cv.drawRect(0, 0, w, h, shade);
        shade.setShader(null);

        float band = Math.min(h * 0.14f, dp(8f));
        outer.reset();
        outer.addRoundRect(new RectF(0, 0, w, h), rr, rr, Path.Direction.CW);
        inner.reset();
        inner.addRoundRect(new RectF(band, band, w - band, h - band),
                Math.max(0, rr - band), Math.max(0, rr - band), Path.Direction.CW);
        ring.set(outer);
        if (small != null && ring.op(inner, Path.Op.DIFFERENCE)) {
            cv.save();
            cv.clipPath(ring);
            float bx = w * 0.012f;
            float by = h * 0.022f;
            tmp.set(-bx, -by, w + bx, h + by);
            cv.drawBitmap(small, null, tmp, lens);
            cv.restore();
        }

        if (noise == null) noise = makeNoise();
        if (noise != null) {
            noisePaint.setShader(new android.graphics.BitmapShader(noise,
                    Shader.TileMode.REPEAT, Shader.TileMode.REPEAT));
            cv.drawRect(0, 0, w, h, noisePaint);
            noisePaint.setShader(null);
        }

        cv.restore();

        edge.setStyle(Paint.Style.STROKE);
        edge.setStrokeWidth(dp(1f));
        edge.setColor(0xE6FFFFFF);
        tmp.set(dp(0.7f), dp(0.7f), w - dp(0.7f), h - dp(0.7f));
        cv.drawRoundRect(tmp, rr, rr, edge);

        edge.setStrokeWidth(dp(1f));
        edge.setColor(0x14000000);
        tmp.set(dp(0.5f), dp(0.5f), w - dp(0.5f), h - dp(0.5f));
        cv.drawRoundRect(tmp, rr, rr, edge);
    }

    private Bitmap makeNoise() {
        try {
            Bitmap b = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888);
            java.util.Random r = new java.util.Random(7);
            for (int y = 0; y < 96; y++) {
                for (int x = 0; x < 96; x++) {
                    int v = 128 + r.nextInt(64);
                    b.setPixel(x, y, (0x1A << 24) | (v << 16) | (v << 8) | v);
                }
            }
            return b;
        } catch (Throwable t) {
            return null;
        }
    }

    private float dp(float v) {
        return v * getResources().getDisplayMetrics().density;
    }
}
