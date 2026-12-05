package com.leontap.loader;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.BufferedReader;
import java.io.DataOutputStream;
import java.io.InputStreamReader;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {

    private static final String DEFAULT_PKG = "com.b3bl1.standfade";
    private EditText etPackage;
    private Button btnStart;
    private TextView tvStatus;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
            getWindow().setStatusBarColor(Color.parseColor("#0D0F14"));
            getWindow().setNavigationBarColor(Color.parseColor("#0D0F14"));
        }

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Color.parseColor("#0D0F14"));
        scroll.setFillViewport(true);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(28), dp(20), dp(24));

        TextView tvTitle = new TextView(this);
        tvTitle.setText("LEONTAP LOADER");
        tvTitle.setTextColor(Color.parseColor("#FF4D6D"));
        tvTitle.setTextSize(24f);
        tvTitle.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(tvTitle);

        TextView tvSub = new TextView(this);
        tvSub.setText("Root ESP Injector + Overlay (arm64-v8a)");
        tvSub.setTextColor(Color.parseColor("#9BA3B4"));
        tvSub.setTextSize(13f);
        tvSub.setPadding(0, dp(4), 0, dp(20));
        root.addView(tvSub);

        TextView tvLabel = new TextView(this);
        tvLabel.setText("Пакет игры");
        tvLabel.setTextColor(Color.WHITE);
        tvLabel.setTextSize(14f);
        tvLabel.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(tvLabel);

        etPackage = new EditText(this);
        etPackage.setText(DEFAULT_PKG);
        etPackage.setTextColor(Color.WHITE);
        etPackage.setHintTextColor(Color.parseColor("#6E7687"));
        etPackage.setSingleLine(true);
        etPackage.setPadding(dp(14), dp(12), dp(14), dp(12));
        GradientDrawable inputBg = new GradientDrawable();
        inputBg.setColor(Color.parseColor("#171A23"));
        inputBg.setCornerRadius(dp(10));
        inputBg.setStroke(dp(1), Color.parseColor("#2A3040"));
        etPackage.setBackground(inputBg);
        LinearLayout.LayoutParams etParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        etParams.topMargin = dp(8);
        root.addView(etPackage, etParams);

        btnStart = new Button(this);
        btnStart.setText("ЗАПУСТИТЬ");
        btnStart.setTextColor(Color.WHITE);
        btnStart.setTextSize(15f);
        btnStart.setTypeface(Typeface.DEFAULT_BOLD);
        btnStart.setAllCaps(false);
        GradientDrawable btnBg = new GradientDrawable();
        btnBg.setColor(Color.parseColor("#FF2E55"));
        btnBg.setCornerRadius(dp(12));
        btnStart.setBackground(btnBg);
        LinearLayout.LayoutParams btnParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(50));
        btnParams.topMargin = dp(18);
        root.addView(btnStart, btnParams);

        tvStatus = new TextView(this);
        tvStatus.setText("Статус: ожидание");
        tvStatus.setTextColor(Color.parseColor("#C5CCD8"));
        tvStatus.setTextSize(13f);
        tvStatus.setGravity(Gravity.START);
        tvStatus.setPadding(dp(14), dp(14), dp(14), dp(14));
        GradientDrawable statusBg = new GradientDrawable();
        statusBg.setColor(Color.parseColor("#13161E"));
        statusBg.setCornerRadius(dp(10));
        statusBg.setStroke(dp(1), Color.parseColor("#232836"));
        tvStatus.setBackground(statusBg);
        LinearLayout.LayoutParams stParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        stParams.topMargin = dp(18);
        root.addView(tvStatus, stParams);

        scroll.addView(root);
        setContentView(scroll);

        btnStart.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startInjectionFlow();
            }
        });
    }

    private void startInjectionFlow() {
        if (!ensureOverlayPermission()) {
            return;
        }

        final String pkg = etPackage.getText().toString().trim().isEmpty()
                ? DEFAULT_PKG
                : etPackage.getText().toString().trim();

        btnStart.setEnabled(false);
        setStatus("Запуск оверлея и подготовка root...");

        startOverlayService(pkg);

        executor.execute(new Runnable() {
            @Override
            public void run() {
                String result = runRootHook(pkg);
                final String finalLog = result;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        setStatus(finalLog);
                        btnStart.setEnabled(true);
                        Toast.makeText(MainActivity.this, "Готово", Toast.LENGTH_SHORT).show();
                    }
                });
            }
        });
    }

    private boolean ensureOverlayPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "Выдай разрешение на показ поверх других окон", Toast.LENGTH_LONG).show();
            Intent intent = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + getPackageName()));
            startActivityForResult(intent, 1001);
            return false;
        }
        return true;
    }

    private void startOverlayService(String pkg) {
        try {
            Intent svc = new Intent(this, OverlayService.class);
            svc.putExtra("package_name", pkg);
            startService(svc);
        } catch (Exception e) {
            setStatus("Ошибка запуска OverlayService: " + e.getMessage());
        }
    }

    private String runRootHook(String pkg) {
        String cmd =
                "PKG='" + pkg + "'\n" +
                "DAT='/data/local/tmp/leontap_esp.dat'\n" +
                "SO_DST='/data/local/tmp/libleontap.so'\n" +
                "touch \"$DAT\" && chmod 666 \"$DAT\"\n" +
                "APK_PATH=$(pm path com.leontap.loader 2>/dev/null | head -n 1 | cut -d: -f2)\n" +
                "if [ -n \"$APK_PATH\" ] && [ -f \"$APK_PATH\" ]; then\n" +
                "  unzip -oj \"$APK_PATH\" 'lib/arm64-v8a/libleontap.so' -d /data/local/tmp >/dev/null 2>&1\n" +
                "  chmod 644 \"$SO_DST\" 2>/dev/null || true\n" +
                "fi\n" +
                "PID=''\n" +
                "for i in $(seq 1 20); do\n" +
                "  PID=$(pidof \"$PKG\" 2>/dev/null | awk '{print $1}')\n" +
                "  if [ -z \"$PID\" ]; then\n" +
                "    monkey -p \"$PKG\" -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1 || am start -n \"$PKG/com.unity3d.player.UnityPlayerActivity\" >/dev/null 2>&1\n" +
                "  fi\n" +
                "  PID=$(pidof \"$PKG\" 2>/dev/null | awk '{print $1}')\n" +
                "  [ -n \"$PID\" ] && break\n" +
                "  sleep 1\n" +
                "done\n" +
                "echo \"PID=$PID\"\n" +
                "echo \"SO_EXISTS=$([ -f \"$SO_DST\" ] && echo YES || echo NO)\"\n" +
                "INJ=$(find /data/app /data/local/tmp -name 'leontap_inject' -type f 2>/dev/null | head -n 1)\n" +
                "echo \"INJ=${INJ:-NONE}\"\n" +
                "if [ -n \"$PID\" ] && [ -f \"$SO_DST\" ] && [ -n \"$INJ\" ]; then\n" +
                "  chmod 755 \"$INJ\" 2>/dev/null || true\n" +
                "  \"$INJ\" \"$PID\" \"$SO_DST\" >/data/local/tmp/leontap_inject.log 2>&1\n" +
                "  echo \"INJ_RC=$?\"\n" +
                "fi\n" +
                "if [ -n \"$PID\" ]; then\n" +
                "  grep -i 'leontap' \"/proc/$PID/maps\" 2>/dev/null | head -n 3 || echo 'NOT_IN_MAPS'\n" +
                "fi\n" +
                "ls -la \"$DAT\" 2>/dev/null || true\n";

        StringBuilder out = new StringBuilder();
        try {
            Process p = Runtime.getRuntime().exec("su");
            DataOutputStream os = new DataOutputStream(p.getOutputStream());
            os.writeBytes(cmd + "\nexit\n");
            os.flush();
            os.close();

            BufferedReader br = new BufferedReader(new InputStreamReader(p.getInputStream()));
            BufferedReader err = new BufferedReader(new InputStreamReader(p.getErrorStream()));
            String line;
            while ((line = br.readLine()) != null) {
                out.append(line).append('\n');
            }
            while ((line = err.readLine()) != null) {
                out.append("[ERR] ").append(line).append('\n');
            }
            p.waitFor();
        } catch (Exception e) {
            return "Root ошибка: " + e.getMessage();
        }
        return out.toString().trim();
    }

    private void setStatus(String text) {
        tvStatus.setText(text);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    @Override
    protected void onDestroy() {
        executor.shutdownNow();
        super.onDestroy();
    }
}
