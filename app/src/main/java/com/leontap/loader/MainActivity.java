package com.leontap.loader;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.Toast;

import java.io.BufferedReader;
import java.io.DataOutputStream;
import java.io.InputStreamReader;

public class MainActivity extends Activity {

    private static final String TARGET_PKG = "com.b3bl1.standfade";
    private static final String SO_NAME = "libleontap.so";
    private static final String SHARED_PATH = "/data/local/tmp/leontap_esp.dat";
    private static final int REQ_OVERLAY = 1001;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setGravity(Gravity.CENTER);

        Button launchBtn = new Button(this);
        launchBtn.setText("ЗАПУСТИТЬ");
        launchBtn.setTextSize(18f);
        launchBtn.setOnClickListener(v -> ensureOverlayAndStart());

        layout.addView(launchBtn);
        setContentView(layout);
    }

    private void ensureOverlayAndStart() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) {
            Intent intent = new Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + getPackageName())
            );
            startActivityForResult(intent, REQ_OVERLAY);
            Toast.makeText(this, "Включи разрешение показа поверх других окон", Toast.LENGTH_LONG).show();
            return;
        }
        startOverlayGameAndInject();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_OVERLAY) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && Settings.canDrawOverlays(this)) {
                startOverlayGameAndInject();
            } else {
                Toast.makeText(this, "Без разрешения оверлея меню не появится", Toast.LENGTH_SHORT).show();
            }
        }
    }

    private void startOverlayGameAndInject() {
        startService(new Intent(this, OverlayService.class));

        Intent launchIntent = getPackageManager().getLaunchIntentForPackage(TARGET_PKG);
        if (launchIntent != null) {
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(launchIntent);
        }

        String soPath = getApplicationInfo().nativeLibraryDir + "/" + SO_NAME;
        new Thread(() -> runRootHook(soPath, launchIntent == null)).start();
    }

    private void runRootHook(String soPath, boolean needRootLaunch) {
        try {
            Process su = Runtime.getRuntime().exec("su");
            DataOutputStream os = new DataOutputStream(su.getOutputStream());
            BufferedReader reader = new BufferedReader(new InputStreamReader(su.getInputStream()));

            os.writeBytes("pm list packages | grep -q \"" + TARGET_PKG + "\" || { echo \"PKG_NOT_FOUND\"; exit 2; }\n");
            os.writeBytes("touch " + SHARED_PATH + " && chmod 666 " + SHARED_PATH + "\n");
            os.writeBytes("chcon u:object_r:shell_data_file:s0 " + SHARED_PATH + " 2>/dev/null || true\n");

            if (needRootLaunch) {
                os.writeBytes("monkey -p " + TARGET_PKG + " -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1 || am start -n " + TARGET_PKG + "/com.unity3d.player.UnityPlayerActivity >/dev/null 2>&1 || true\n");
            }

            os.writeBytes("export LEONTAP_SO=\"" + soPath + "\"\n");
            os.writeBytes("PID=\"\"\n");
            os.writeBytes("for i in $(seq 1 80); do\n");
            os.writeBytes("  PID=$(pidof " + TARGET_PKG + " | awk '{print $1}')\n");
            os.writeBytes("  if [ -n \"$PID\" ]; then break; fi\n");
            os.writeBytes("  sleep 0.1\n");
            os.writeBytes("done\n");
            os.writeBytes("echo \"RESULT_PID=$PID SO=$LEONTAP_SO\"\n");
            os.writeBytes("exit\n");
            os.flush();

            StringBuilder out = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                out.append(line).append("\n");
            }

            int exitCode = su.waitFor();
            final String finalOut = out.toString().trim();

            runOnUiThread(() -> {
                if (finalOut.contains("PKG_NOT_FOUND")) {
                    Toast.makeText(this, "Игра не найдена: " + TARGET_PKG, Toast.LENGTH_SHORT).show();
                } else if (exitCode == 0 && !finalOut.isEmpty()) {
                    Toast.makeText(this, finalOut, Toast.LENGTH_SHORT).show();
                } else {
                    Toast.makeText(this, "Root код: " + exitCode + " " + finalOut, Toast.LENGTH_SHORT).show();
                }
            });
        } catch (Exception e) {
            runOnUiThread(() ->
                Toast.makeText(this, "Ошибка root: " + e.getMessage(), Toast.LENGTH_LONG).show()
            );
        }
    }
}
