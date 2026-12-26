package com.labs.dm.auto_tethering.activity;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.provider.Settings;
import androidx.annotation.NonNull;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import android.view.LayoutInflater;
import android.view.View;

import com.labs.dm.auto_tethering.R;
import com.labs.dm.auto_tethering.service.tethering.ShizukuTetheringBackend;

import java.util.ArrayList;
import java.util.List;

import rikka.shizuku.Shizuku;

public class StartActivity extends Activity {

    static final int MY_PERMISSIONS_MANAGE_WRITE_SETTINGS = 100;
    static final int MY_PERMISSIONS_REQUEST = 70;
    static final int MY_PERMISSIONS_SHIZUKU = 110;
    private static final String SHIZUKU_PACKAGE = "moe.shizuku.privileged.api";

    private boolean hasWritePermission = false;
    private boolean hasLocationPermission = true;
    private boolean infoDisplayed;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setWritePermission();
    }

    /**
     * Sets permission to write to enable tethering feature
     */
    private void setWritePermission() {
        hasWritePermission = true;

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            if (!Settings.System.canWrite(getApplicationContext())) {
                if (!infoDisplayed) {
                    LayoutInflater li = LayoutInflater.from(this);
                    final View promptsView = li.inflate(R.layout.permission_dialog, null);
                    new AlertDialog.Builder(this)
                            .setTitle(R.string.permission_write_title)
                            .setView(promptsView)
                            .setCancelable(false)
                            .setPositiveButton(R.string.open_settings, new DialogInterface.OnClickListener() {
                                @Override
                                public void onClick(DialogInterface dialog, int which) {
                                    dialog.dismiss();
                                    hasWritePermission = false;
                                    Intent intent = new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:" + getPackageName()));
                                    startActivityForResult(intent, MY_PERMISSIONS_MANAGE_WRITE_SETTINGS);
                                }
                            })
                            .setNegativeButton(R.string.exit, new DialogInterface.OnClickListener() {
                                @Override
                                public void onClick(DialogInterface dialog, int which) {
                                    dialog.dismiss();
                                    finish();
                                }
                            })
                            .show();
                    infoDisplayed = true;
                } else {
                    hasWritePermission = false;
                    Intent intent = new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:" + getPackageName()));
                    startActivityForResult(intent, MY_PERMISSIONS_MANAGE_WRITE_SETTINGS);
                }
            } else {
                setLocationsPermission();
            }
        } else {
            setLocationsPermission();
        }
    }

    private void setLocationsPermission() {
        List<String> permissionsToGrant = new ArrayList<>();
        permissionsToGrant.add(Manifest.permission.ACCESS_COARSE_LOCATION);
        permissionsToGrant.add(Manifest.permission.ACCESS_FINE_LOCATION);
        permissionsToGrant.add(Manifest.permission.READ_PHONE_STATE);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            permissionsToGrant.add(Manifest.permission.BLUETOOTH_CONNECT);
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissionsToGrant.add(Manifest.permission.POST_NOTIFICATIONS);
        }
        hasLocationPermission = true;
        List<String> perms = new ArrayList<>();

        for (String permission : permissionsToGrant) {
            if (hasNotPermission(permission)) {
                perms.add(permission);
            }
        }

        if (!perms.isEmpty()) {
            hasLocationPermission = false;
            ActivityCompat.requestPermissions(this, perms.toArray(new String[0]), MY_PERMISSIONS_REQUEST);
        } else {
            check();
        }
    }

    private void check() {
        if (hasWritePermission && hasLocationPermission) {
            onGrantedPermissions();
            return;
        }

        new AlertDialog.Builder(StartActivity.this)
                .setTitle(R.string.warning)
                .setMessage(R.string.permission_required_message)
                .setIcon(android.R.drawable.ic_dialog_alert)
                .setPositiveButton(R.string.yes, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        setWritePermission();
                    }
                })
                .setNeutralButton(R.string.no, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialogInterface, int i) {
                        finish();
                    }
                }).show();

    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == MY_PERMISSIONS_REQUEST) {
            hasLocationPermission = true;
            for (int perm : grantResults) {
                if (perm == PackageManager.PERMISSION_DENIED) {
                    hasLocationPermission = false;
                    break;
                }
            }
            check();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == MY_PERMISSIONS_MANAGE_WRITE_SETTINGS) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && Settings.System.canWrite(getApplicationContext())) {
                hasWritePermission = true;
            }
            setLocationsPermission();
        }
    }

    private boolean hasNotPermission(String permission) {
        return ContextCompat.checkSelfPermission(this, permission) != PackageManager.PERMISSION_GRANTED;
    }

    private void onGrantedPermissions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !ShizukuTetheringBackend.isAvailable()) {
            try {
                if (Shizuku.pingBinder() && !Shizuku.isPreV11()) {
                    if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
                        Shizuku.addRequestPermissionResultListener(new Shizuku.OnRequestPermissionResultListener() {
                            @Override
                            public void onRequestPermissionResult(int requestCode, int grantResult) {
                                Shizuku.removeRequestPermissionResultListener(this);
                                openMainActivity();
                            }
                        });
                        Shizuku.requestPermission(MY_PERMISSIONS_SHIZUKU);
                        return;
                    }
                } else if (!isShizukuInstalled()) {
                    new AlertDialog.Builder(this)
                            .setTitle(R.string.shizuku_required_title)
                            .setMessage(R.string.shizuku_required_message)
                            .setPositiveButton(R.string.shizuku_install, new DialogInterface.OnClickListener() {
                                @Override
                                public void onClick(DialogInterface dialog, int which) {
                                    openShizukuStorePage();
                                    openMainActivity();
                                }
                            })
                            .setNegativeButton(R.string.continue_label, new DialogInterface.OnClickListener() {
                                @Override
                                public void onClick(DialogInterface dialog, int which) {
                                    openMainActivity();
                                }
                            })
                            .setCancelable(false)
                            .show();
                    return;
                }
            } catch (Throwable ignored) {
                // Proceed to MainActivity in fallback mode
            }
        }
        openMainActivity();
    }

    private void openMainActivity() {
        new Handler().post(new Runnable() {
            @Override
            public void run() {
                startActivity(new Intent(StartActivity.this, MainActivity.class));
                finish();
            }
        });
    }

    private boolean isShizukuInstalled() {
        try {
            getPackageManager().getPackageInfo(SHIZUKU_PACKAGE, 0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    private void openShizukuStorePage() {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=" + SHIZUKU_PACKAGE)));
        } catch (Exception e) {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=" + SHIZUKU_PACKAGE)));
        }
    }

    public void onClick(View view) {
        Intent browserIntent = new Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=com.labs.dm.auto_tethering"));
        startActivity(browserIntent);
    }

}
