package com.leontap.loader;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.Toast;

import java.io.DataOutputStream;

public class MainActivity extends Activity {

    private static final String TARGET_PKG = "com.b3bl1.standfade";
    private static final String SO_NAME = "libleontap.so";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setGravity(Gravity.CENTER);

        Button launchBtn = new Button(this);
        launchBtn.setText("ЗАПУСТИТЬ");
        launchBtn.setTextSize(18f);
        launchBtn.setOnClickListener(v -> launchAndInject());

        layout.addView(launchBtn);
        setContentView(layout);
    }

    private void launchAndInject() {
        String nativeLibDir = getApplicationInfo().nativeLibraryDir;
        String soPath = nativeLibDir + "/" + SO_NAME;

        Intent launchIntent = getPackageManager().getLaunchIntentForPackage(TARGET_PKG);
        if (launchIntent == null) {
            Toast.makeText(this, "Игра не установлена: " + TARGET_PKG, Toast.LENGTH_SHORT).show();
            return;
        }

        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        startActivity(launchIntent);

        new Thread(() -> runRootHook(soPath)).start();
    }

    private void runRootHook(String soPath) {
        try {
            Process su = Runtime.getRuntime().exec("su");
            DataOutputStream os = new DataOutputStream(su.getOutputStream());

            // Ждём появления процесса игры и передаём путь до .so в окружение/скрипт/инжектор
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
