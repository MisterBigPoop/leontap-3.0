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

import java.io.DataOutputStream;

public class MainActivity extends Activity {

    private static final String TARGET_PKG = "com.b3bl1.standfade";
    private static final String SO_NAME = "libleontap.so";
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
        if (launchIntent == null) {
            Toast.makeText(this, "Игра не установлена: " + TARGET_PKG, Toast.LENGTH_SHORT).show();
            return;
        }

        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        startActivity(launchIntent);

        String soPath = getApplicationInfo().nativeLibraryDir + "/" + SO_NAME;
        new Thread(() -> runRootHook(soPath)).start();
    }

    private void runRootHook(String soPath) {
        try {
            Process su = Runtime.getRuntime().exec("su");
            DataOutputStream os = new DataOutputStream(su.getOutputStream());

            os.writeBytes("export LEONTAP_SO=\"" + soPath + "\"\n");
            os.writeBytes("for i in $(seq 1 50); do PID=$(pidof " + TARGET_PKG + "); [ -n \"$PID\" ] && break; sleep 0.1; done\n");
            os.writeBytes("echo \"PID=$PID SO=$LEONTAP_SO\"\n");
            os.writeBytes("exit\n");
            os.flush();
            su.waitFor();
        } catch (Exception e) {
            runOnUiThread(() ->
                Toast.makeText(this, "Ошибка root: " + e.getMessage(), Toast.LENGTH_LONG).show()
            );
        }
    }
}
