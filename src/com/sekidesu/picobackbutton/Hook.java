package com.sekidesu.picobackbutton;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.drawable.Drawable;
import android.hardware.input.InputManager;
import android.os.SystemClock;
import android.view.InputEvent;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

/** Adds a Back button to the bar under PICO's 2D windows (SystemExt's CaptionBar). */
public class Hook implements IXposedHookLoadPackage {
    private static final String TAG = "PicoBackButton: ";
    private static final String CAPTION_BAR = "com.bytedance.nativeshell.appmanager.widget.CaptionBar";
    /** Stock buttons are 98dp wide; four of this width fit the same 330dp panel. */
    private static final int BUTTON_WIDTH_DP = 73;
    /**
     * PICO hands every other Back key to XRShell, which redirects it to the VR compositor.
     * These are the marks XRShell puts on its own keys so that they reach the target window.
     */
    private static final int SHELL_DEVICE_ID = 100000;
    private static final int SHELL_BACK_SCANCODE = 10001;
    private static final int FOCUS_SETTLE_MS = 120;
    private static final int FOCUS_RESTORE_MS = 400;

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lpparam) {
        if (!"com.picovr.systemext".equals(lpparam.packageName)) return;
        try {
            Class<?> bar = XposedHelpers.findClass(CAPTION_BAR, lpparam.classLoader);
            XposedBridge.hookAllConstructors(bar, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        addBackButton(param.thisObject);
                    } catch (Throwable t) {
                        XposedBridge.log(t);  // never take SystemExt down
                    }
                }
            });
            XposedBridge.log(TAG + "hooked CaptionBar");
        } catch (Throwable t) {
            XposedBridge.log(t);
        }
    }

    private static void addBackButton(final Object bar) {
        ImageView close = (ImageView) XposedHelpers.getObjectField(bar, "mCloseButton");
        ImageView minimize = (ImageView) XposedHelpers.getObjectField(bar, "mMinimizeButton");
        ImageView immersive = (ImageView) XposedHelpers.getObjectField(bar, "mImmersiveButton");
        ViewGroup row = (ViewGroup) close.getParent();
        Context context = row.getContext();
        float density = context.getResources().getDisplayMetrics().density;
        int width = Math.round(BUTTON_WIDTH_DP * density);
        int gap = ((ViewGroup.MarginLayoutParams) minimize.getLayoutParams()).leftMargin;

        ImageView back = new ImageView(context);
        back.setScaleType(ImageView.ScaleType.CENTER);
        back.setContentDescription("Back");
        back.setImageDrawable(new Arrow(close.getDrawable().getIntrinsicWidth()));
        if (close.getBackground() != null && close.getBackground().getConstantState() != null) {
            back.setBackground(close.getBackground().getConstantState().newDrawable().mutate());
        }
        back.setPadding(0, close.getPaddingTop(), 0, close.getPaddingBottom());
        back.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                try {
                    Object record = XposedHelpers.getObjectField(bar, "mRecord");
                    if (record == null) return;
                    pressBack(v, (Integer) XposedHelpers.callMethod(record, "getDisplayId"),
                            (Integer) XposedHelpers.callMethod(record, "getTaskId"));
                } catch (Throwable t) {
                    XposedBridge.log(t);
                }
            }
        });

        LinearLayout.LayoutParams params =
                new LinearLayout.LayoutParams(width, close.getLayoutParams().height);
        params.gravity = android.view.Gravity.CENTER_VERTICAL;
        for (ImageView button : new ImageView[]{close, minimize, immersive}) {
            button.getLayoutParams().width = width;
        }
        ((ViewGroup.MarginLayoutParams) close.getLayoutParams()).leftMargin = gap;
        row.addView(back, row.indexOfChild(close), params);
        row.requestLayout();
    }

    /**
     * Android drops keys for a display with no focused window, and the VR compositor normally
     * holds focus. Focus the app's task, press Back, then give focus back.
     */
    private static void pressBack(View view, final int displayId, final int taskId) {
        final Object tasks = XposedHelpers.callStaticMethod(
                XposedHelpers.findClass("android.app.ActivityTaskManager", null), "getService");
        final Object previous = XposedHelpers.callMethod(tasks, "getFocusedStackInfo");
        XposedHelpers.callMethod(tasks, "setFocusedTask", taskId);
        view.postDelayed(new Runnable() {
            @Override
            public void run() {
                try {
                    sendBack(displayId);
                    XposedBridge.log(TAG + "Back sent to display " + displayId + ", task " + taskId);
                } catch (Throwable t) {
                    XposedBridge.log(t);
                }
            }
        }, FOCUS_SETTLE_MS);
        if (previous == null) return;
        final int previousStack = XposedHelpers.getIntField(previous, "stackId");
        view.postDelayed(new Runnable() {
            @Override
            public void run() {
                try {
                    XposedHelpers.callMethod(tasks, "setFocusedStack", previousStack);
                } catch (Throwable t) {
                    XposedBridge.log(t);
                }
            }
        }, FOCUS_RESTORE_MS);
    }

    /** A normal Back press, delivered only to the display that holds this window's app. */
    private static void sendBack(int displayId) {
        if (displayId <= 0) return;  // 0 is the VR compositor, never an app window
        long down = SystemClock.uptimeMillis();
        for (int action : new int[]{KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP}) {
            KeyEvent event = (KeyEvent) XposedHelpers.callStaticMethod(KeyEvent.class, "obtain",
                    new Class<?>[]{long.class, long.class, int.class, int.class, int.class, int.class,
                            int.class, int.class, int.class, int.class, int.class, String.class},
                    down, SystemClock.uptimeMillis(), action, KeyEvent.KEYCODE_BACK, 0, 0,
                    SHELL_DEVICE_ID, SHELL_BACK_SCANCODE, 0, 0, displayId, null);
            InputManager input = (InputManager) XposedHelpers.callStaticMethod(
                    InputManager.class, "getInstance");
            XposedHelpers.callMethod(input, "injectInputEvent",
                    new Class<?>[]{InputEvent.class, int.class}, event, 0 /* async */);
        }
    }

    /** Left arrow drawn to match the size of the stock icons. */
    private static final class Arrow extends Drawable {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int size;

        Arrow(int size) {
            this.size = size > 0 ? size : 48;
            paint.setColor(0xFFFFFFFF);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(this.size / 12f);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
        }

        @Override
        public void draw(Canvas canvas) {
            float x = getBounds().left, y = getBounds().top;
            float w = getBounds().width(), h = getBounds().height();
            Path path = new Path();
            path.moveTo(x + w * 0.78f, y + h * 0.5f);
            path.lineTo(x + w * 0.24f, y + h * 0.5f);
            path.moveTo(x + w * 0.46f, y + h * 0.28f);
            path.lineTo(x + w * 0.24f, y + h * 0.5f);
            path.lineTo(x + w * 0.46f, y + h * 0.72f);
            canvas.drawPath(path, paint);
        }

        @Override public int getIntrinsicWidth() { return size; }
        @Override public int getIntrinsicHeight() { return size; }
        @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); }
        @Override public void setColorFilter(ColorFilter filter) { paint.setColorFilter(filter); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}
