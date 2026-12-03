package com.aliasmaker.stubapp;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.widget.Toast;

public class StubActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        try {
            ActivityInfo info = getPackageManager().getActivityInfo(
                    new ComponentName(this, StubActivity.class), PackageManager.GET_META_DATA);
            String target = info.metaData.getString("target");
            Intent launch = getPackageManager().getLaunchIntentForPackage(target);
            if (launch == null) {
                Toast.makeText(this, "App not installed: " + target, Toast.LENGTH_LONG).show();
            } else {
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(launch);
            }
        } catch (Exception e) {
            Toast.makeText(this, "Alias error: " + e, Toast.LENGTH_LONG).show();
        }
        finish();
    }
}
