package com.lubega.tonny;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.Button;
import android.widget.LinearLayout;

public class MainActivity extends Activity {
    private boolean asked;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        addButton(page, "Start listening", () -> start());
        addButton(page, "Stop listening",
                () -> stopService(new Intent(this, JarvisService.class)));
        addButton(page, "Allow opening apps", () -> startActivity(new Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:" + getPackageName()))));
        setContentView(page);
    }

    private void addButton(LinearLayout page, String text, Runnable action) {
        Button b = new Button(this);
        b.setText(text);
        b.setOnClickListener(v -> action.run());
        page.addView(b);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (hasMic() || !asked) start();
    }

    private boolean hasMic() {
        return checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                == PackageManager.PERMISSION_GRANTED;
    }

    private void start() {
        if (!hasMic()) {
            asked = true;
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 1);
            return;
        }
        startForegroundService(new Intent(this, JarvisService.class));
    }
}