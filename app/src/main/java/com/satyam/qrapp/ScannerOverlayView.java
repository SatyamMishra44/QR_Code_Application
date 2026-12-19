package com.satyam.qrapp;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.AccelerateDecelerateInterpolator;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

/**
 * Draws a translucent scrim with a true transparent rounded cutout, crisp corner brackets,
 * and a subtle animated scan line.
 */
public class ScannerOverlayView extends View {

    private final Paint scrimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint clearPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint cornerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint scanLinePaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final RectF frameRect = new RectF();
    private float cornerRadius;
    private float cornerLength;
    private float scanLineProgress = 0f;
    private ValueAnimator scanAnimator;

    public ScannerOverlayView(@NonNull Context context) {
        super(context);
        init(context);
    }

    public ScannerOverlayView(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init(context);
    }

    public ScannerOverlayView(@NonNull Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init(context);
    }

    private void init(@NonNull Context context) {
        // Required so PorterDuff.Mode.CLEAR punches through only this overlay layer
        setLayerType(LAYER_TYPE_SOFTWARE, null);

        float density = context.getResources().getDisplayMetrics().density;
        cornerRadius = 20f * density;
        cornerLength = 34f * density;

        scrimPaint.setColor(Color.parseColor("#990B1220"));
        scrimPaint.setStyle(Paint.Style.FILL);

        clearPaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR));

        borderPaint.setColor(Color.parseColor("#55FFFFFF"));
        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setStrokeWidth(1.5f * density);

        int accentColor = ContextCompat.getColor(context, R.color.scanner_accent);
        cornerPaint.setColor(accentColor);
        cornerPaint.setStyle(Paint.Style.STROKE);
        cornerPaint.setStrokeWidth(4f * density);
        cornerPaint.setStrokeCap(Paint.Cap.ROUND);

        scanLinePaint.setColor(accentColor);
        scanLinePaint.setStyle(Paint.Style.STROKE);
        scanLinePaint.setStrokeWidth(2.5f * density);
        scanLinePaint.setStrokeCap(Paint.Cap.ROUND);
        scanLinePaint.setAlpha(210);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        float size = Math.min(w, h) * 0.68f;
        float maxSize = 320f * getResources().getDisplayMetrics().density;
        size = Math.min(size, maxSize);

        float left = (w - size) / 2f;
        float top = (h - size) / 2f;
        frameRect.set(left, top, left + size, top + size);
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        startAnimation();
    }

    @Override
    protected void onDetachedFromWindow() {
        stopAnimation();
        super.onDetachedFromWindow();
    }

    @Override
    protected void onVisibilityChanged(@NonNull View changedView, int visibility) {
        super.onVisibilityChanged(changedView, visibility);
        if (visibility == VISIBLE) {
            startAnimation();
        } else {
            stopAnimation();
        }
    }

    public void startAnimation() {
        if (scanAnimator != null && scanAnimator.isRunning()) {
            return;
        }
        scanAnimator = ValueAnimator.ofFloat(0f, 1f);
        scanAnimator.setDuration(2200L);
        scanAnimator.setRepeatCount(ValueAnimator.INFINITE);
        scanAnimator.setRepeatMode(ValueAnimator.REVERSE);
        scanAnimator.setInterpolator(new AccelerateDecelerateInterpolator());
        scanAnimator.addUpdateListener(anim -> {
            scanLineProgress = (float) anim.getAnimatedValue();
            invalidate();
        });
        scanAnimator.start();
    }

    public void stopAnimation() {
        if (scanAnimator != null) {
            scanAnimator.cancel();
            scanAnimator = null;
        }
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);
        if (frameRect.isEmpty()) {
            return;
        }

        // Translucent scrim with punched-out center window
        canvas.drawRect(0f, 0f, getWidth(), getHeight(), scrimPaint);
        canvas.drawRoundRect(frameRect, cornerRadius, cornerRadius, clearPaint);
        canvas.drawRoundRect(frameRect, cornerRadius, cornerRadius, borderPaint);

        // Corner brackets
        float l = frameRect.left;
        float t = frameRect.top;
        float r = frameRect.right;
        float b = frameRect.bottom;
        float cl = cornerLength;

        // Top-left
        canvas.drawLine(l, t + cl, l, t + cornerRadius, cornerPaint);
        canvas.drawArc(l, t, l + 2 * cornerRadius, t + 2 * cornerRadius, 180, 90, false, cornerPaint);
        canvas.drawLine(l + cornerRadius, t, l + cl, t, cornerPaint);

        // Top-right
        canvas.drawLine(r - cl, t, r - cornerRadius, t, cornerPaint);
        canvas.drawArc(r - 2 * cornerRadius, t, r, t + 2 * cornerRadius, 270, 90, false, cornerPaint);
        canvas.drawLine(r, t + cornerRadius, r, t + cl, cornerPaint);

        // Bottom-left
        canvas.drawLine(l, b - cl, l, b - cornerRadius, cornerPaint);
        canvas.drawArc(l, b - 2 * cornerRadius, l + 2 * cornerRadius, b, 90, 90, false, cornerPaint);
        canvas.drawLine(l + cornerRadius, b, l + cl, b, cornerPaint);

        // Bottom-right
        canvas.drawLine(r - cl, b, r - cornerRadius, b, cornerPaint);
        canvas.drawArc(r - 2 * cornerRadius, b - 2 * cornerRadius, r, b, 0, 90, false, cornerPaint);
        canvas.drawLine(r, b - cornerRadius, r, b - cl, cornerPaint);

        // Animated horizontal scan line inside cutout
        float inset = cornerRadius * 0.8f;
        float scanTop = t + inset;
        float scanBottom = b - inset;
        float y = scanTop + (scanBottom - scanTop) * scanLineProgress;
        canvas.drawLine(l + inset, y, r - inset, y, scanLinePaint);
    }
}
