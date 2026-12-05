package com.leontap.loader;

import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.os.Build;
import android.os.IBinder;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;

import java.io.File;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.MappedByteBuffer;
import java.nio.channels.FileChannel;

public class OverlayService extends Service {

    public static boolean espEnabled = true;
    public static boolean espBoxes = true;
    public static boolean espLines = true;
    public static boolean espHealth = true;
    public static boolean espBones = true;

    private static final String SHARED_PATH = "/data/local/tmp/leontap_esp.dat";
    private static final int ESP_MAGIC = 0x4C544553;
    private static final int MAX_PLAYERS = 32;
    private static final int PLAYER_STRUCT_SIZE = 15 * 4; // 60 bytes
    private static final int PACKET_SIZE = 20 + MAX_PLAYERS * PLAYER_STRUCT_SIZE;

    private WindowManager windowManager;
    private View floatingButtonView;
    private View menuPanelView;
    private OverlayCanvasView canvasView;
    private boolean menuOpen = false;

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        windowManager = (WindowManager) getSystemService(WINDOW_SERVICE);
        createCanvasOverlay();
        createFloatingButton();
        createMenuPanel();
    }

    private int overlayType() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            return WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY;
        }
        return WindowManager.LayoutParams.TYPE_PHONE;
    }

    private void createCanvasOverlay() {
        canvasView = new OverlayCanvasView(this);

        WindowManager.LayoutParams params = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                overlayType(),
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT
        );
        params.gravity = Gravity.TOP | Gravity.START;
        windowManager.addView(canvasView, params);
    }

    private void createFloatingButton() {
        Button btn = new Button(this);
        btn.setText("LT");
        btn.setTextColor(Color.WHITE);
        btn.setBackgroundColor(Color.parseColor("#CC1E1E2E"));

        final WindowManager.LayoutParams params = new WindowManager.LayoutParams(
                140,
                140,
                overlayType(),
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT
        );
        params.gravity = Gravity.TOP | Gravity.START;
        params.x = 40;
        params.y = 250;

        btn.setOnTouchListener(new View.OnTouchListener() {
            private int initialX, initialY;
            private float initialTouchX, initialTouchY;
            private boolean moved;

            @Override
            public boolean onTouch(View v, MotionEvent event) {
                switch (event.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        initialX = params.x;
                        initialY = params.y;
                        initialTouchX = event.getRawX();
                        initialTouchY = event.getRawY();
                        moved = false;
                        return true;

                    case MotionEvent.ACTION_MOVE:
                        int dx = (int) (event.getRawX() - initialTouchX);
                        int dy = (int) (event.getRawY() - initialTouchY);
                        if (Math.abs(dx) > 10 || Math.abs(dy) > 10) {
                            moved = true;
                        }
                        params.x = initialX + dx;
                        params.y = initialY + dy;
                        windowManager.updateViewLayout(floatingButtonView, params);
                        return true;

                    case MotionEvent.ACTION_UP:
                        if (!moved) {
                            toggleMenu();
                        }
                        return true;
                }
                return false;
            }
        });

        floatingButtonView = btn;
        windowManager.addView(floatingButtonView, params);
    }

    private void createMenuPanel() {
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(36, 32, 36, 32);
        panel.setBackgroundColor(Color.parseColor("#EE14141F"));
        panel.setVisibility(View.GONE);

        TextView title = new TextView(this);
        title.setText("LEON TAP ESP");
        title.setTextColor(Color.parseColor("#7AA2F7"));
        title.setTextSize(16f);
        panel.addView(title);

        panel.addView(makeSwitch("Включить ESP", espEnabled, v -> espEnabled = v));
        panel.addView(makeSwitch("Боксы", espBoxes, v -> espBoxes = v));
        panel.addView(makeSwitch("Линии", espLines, v -> espLines = v));
        panel.addView(makeSwitch("Полоска HP", espHealth, v -> espHealth = v));
        panel.addView(makeSwitch("Скелет", espBones, v -> espBones = v));

        Button closeBtn = new Button(this);
        closeBtn.setText("Скрыть меню");
        closeBtn.setOnClickListener(v -> toggleMenu());
        panel.addView(closeBtn);

        WindowManager.LayoutParams params = new WindowManager.LayoutParams(
                620,
                WindowManager.LayoutParams.WRAP_CONTENT,
                overlayType(),
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT
        );
        params.gravity = Gravity.CENTER;

        menuPanelView = panel;
        windowManager.addView(menuPanelView, params);
    }

    private Switch makeSwitch(String label, boolean initial, OnToggle listener) {
        Switch sw = new Switch(this);
        sw.setText(label);
        sw.setTextColor(Color.WHITE);
        sw.setChecked(initial);
        sw.setOnCheckedChangeListener((b, isChecked) -> listener.onToggle(isChecked));
        return sw;
    }

    private interface OnToggle {
        void onToggle(boolean checked);
    }

    private void toggleMenu() {
        menuOpen = !menuOpen;
        menuPanelView.setVisibility(menuOpen ? View.VISIBLE : View.GONE);
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        if (canvasView != null) windowManager.removeView(canvasView);
        if (floatingButtonView != null) windowManager.removeView(floatingButtonView);
        if (menuPanelView != null) windowManager.removeView(menuPanelView);
    }

    private static class OverlayCanvasView extends View {
        private final Paint boxPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint bonePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint hpBgPaint = new Paint();
        private final Paint hpFillPaint = new Paint();
        private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

        private MappedByteBuffer mappedBuffer;

        public OverlayCanvasView(Context context) {
            super(context);
            boxPaint.setColor(Color.parseColor("#FF4A4A"));
            boxPaint.setStyle(Paint.Style.STROKE);
            boxPaint.setStrokeWidth(3f);

            linePaint.setColor(Color.parseColor("#AAFF4A4A"));
            linePaint.setStrokeWidth(2f);

            bonePaint.setColor(Color.parseColor("#7DCFFF"));
            bonePaint.setStrokeWidth(2.5f);

            hpBgPaint.setColor(Color.parseColor("#AA000000"));
            hpFillPaint.setColor(Color.parseColor("#9ECE6A"));

            textPaint.setColor(Color.WHITE);
            textPaint.setTextSize(26f);
        }

        private void ensureMapped() {
            if (mappedBuffer != null) return;
            try {
                File f = new File(SHARED_PATH);
                if (!f.exists() || f.length() < PACKET_SIZE) return;
                RandomAccessFile raf = new RandomAccessFile(f, "rw");
                mappedBuffer = raf.getChannel().map(FileChannel.MapMode.READ_WRITE, 0, PACKET_SIZE);
                mappedBuffer.order(ByteOrder.LITTLE_ENDIAN);
            } catch (Exception ignored) {
            }
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            if (!OverlayService.espEnabled) {
                postInvalidateOnAnimation();
                return;
            }

            ensureMapped();
            if (mappedBuffer != null) {
                // Передаём актуальные размеры экрана в C++
                mappedBuffer.putInt(8, getWidth());
                mappedBuffer.putInt(12, getHeight());

                int magic = mappedBuffer.getInt(0);
                int count = mappedBuffer.getInt(16);

                if (magic == ESP_MAGIC && count > 0 && count <= MAX_PLAYERS) {
                    for (int i = 0; i < count; i++) {
                        int base = 20 + i * PLAYER_STRUCT_SIZE;
                        int valid = mappedBuffer.getInt(base);
                        if (valid == 0) continue;

                        int hp = mappedBuffer.getInt(base + 4);
                        float headX = mappedBuffer.getFloat(base + 12);
                        float headY = mappedBuffer.getFloat(base + 16);
                        float feetX = mappedBuffer.getFloat(base + 20);
                        float feetY = mappedBuffer.getFloat(base + 24);
                        float neckX = mappedBuffer.getFloat(base + 28);
                        float neckY = mappedBuffer.getFloat(base + 32);
                        float spineX = mappedBuffer.getFloat(base + 36);
                        float spineY = mappedBuffer.getFloat(base + 40);
                        float lHandX = mappedBuffer.getFloat(base + 44);
                        float lHandY = mappedBuffer.getFloat(base + 48);
                        float rHandX = mappedBuffer.getFloat(base + 52);
                        float rHandY = mappedBuffer.getFloat(base + 56);

                        float h = Math.abs(feetY - headY);
                        float w = h * 0.45f;
                        float cx = (headX + feetX) * 0.5f;
                        float left = cx - w * 0.5f;
                        float right = cx + w * 0.5f;
                        float top = Math.min(headY, feetY);
                        float bottom = Math.max(headY, feetY);

                        if (OverlayService.espBoxes) {
                            canvas.drawRect(left, top, right, bottom, boxPaint);
                        }

                        if (OverlayService.espLines) {
                            canvas.drawLine(getWidth() * 0.5f, getHeight(), cx, bottom, linePaint);
                        }

                        if (OverlayService.espHealth) {
                            float hpRatio = Math.max(0f, Math.min(1f, hp / 100f));
                            float barLeft = left - 10f;
                            float barRight = left - 4f;
                            canvas.drawRect(barLeft, top, barRight, bottom, hpBgPaint);
                            canvas.drawRect(barLeft, bottom - (bottom - top) * hpRatio, barRight, bottom, hpFillPaint);
                            canvas.drawText(hp + " HP", right + 8f, top + 24f, textPaint);
                        }

                        if (OverlayService.espBones && neckX > 0 && spineX > 0) {
                            canvas.drawLine(headX, headY, neckX, neckY, bonePaint);
                            canvas.drawLine(neckX, neckY, spineX, spineY, bonePaint);
                            if (lHandX > 0) canvas.drawLine(neckX, neckY, lHandX, lHandY, bonePaint);
                            if (rHandX > 0) canvas.drawLine(neckX, neckY, rHandX, rHandY, bonePaint);
                        }
                    }
                }
            }

            postInvalidateOnAnimation();
        }
    }
}
