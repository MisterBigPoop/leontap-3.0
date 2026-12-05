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

public class OverlayService extends Service {

    public static boolean espEnabled = true;
    public static boolean espLines = true;
    public static boolean espBones = false;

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
        title.setText("LEON TAP MENU");
        title.setTextColor(Color.parseColor("#7AA2F7"));
        title.setTextSize(16f);
        panel.addView(title);

        Switch swEsp = new Switch(this);
        swEsp.setText("ESP");
        swEsp.setTextColor(Color.WHITE);
        swEsp.setChecked(espEnabled);
        swEsp.setOnCheckedChangeListener((b, isChecked) -> espEnabled = isChecked);
        panel.addView(swEsp);

        Switch swLines = new Switch(this);
        swLines.setText("Линии");
        swLines.setTextColor(Color.WHITE);
        swLines.setChecked(espLines);
        swLines.setOnCheckedChangeListener((b, isChecked) -> espLines = isChecked);
        panel.addView(swLines);

        Switch swBones = new Switch(this);
        swBones.setText("Скелет");
        swBones.setTextColor(Color.WHITE);
        swBones.setChecked(espBones);
        swBones.setOnCheckedChangeListener((b, isChecked) -> espBones = isChecked);
        panel.addView(swBones);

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
        private final Paint boxPaint = new Paint();
        private final Paint textPaint = new Paint();

        public OverlayCanvasView(Context context) {
            super(context);
            boxPaint.setColor(Color.parseColor("#FF4A4A"));
            boxPaint.setStyle(Paint.Style.STROKE);
            boxPaint.setStrokeWidth(3f);

            textPaint.setColor(Color.WHITE);
            textPaint.setTextSize(32f);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            if (!OverlayService.espEnabled) return;

            // Тестовая рамка-маркер оверлея; сюда подставляются спроецированные координаты врагов
            canvas.drawText("ESP ACTIVE", 40f, 120f, textPaint);
            if (OverlayService.espLines) {
                canvas.drawLine(getWidth() / 2f, getHeight(), getWidth() / 2f, getHeight() / 2f, boxPaint);
            }
            postInvalidateOnAnimation();
        }
    }
  }
