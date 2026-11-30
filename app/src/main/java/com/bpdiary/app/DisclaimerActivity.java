package com.bpdiary.app;

import android.content.Intent;
import android.os.Bundle;

import androidx.annotation.Nullable;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.checkbox.MaterialCheckBox;

/** One-time, blocking consent screen shown before the diary can be used. */
public final class DisclaimerActivity extends BaseActivity {

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (AppPreferences.hasAcceptedDisclaimer(this)) {
            goToMain();
            return;
        }
        setContentView(R.layout.activity_disclaimer);
        applyInsets(findViewById(R.id.root));

        MaterialCheckBox check = findViewById(R.id.disclaimerCheck);
        MaterialButton agree = findViewById(R.id.btnAgreeDisclaimer);
        MaterialButton exit = findViewById(R.id.btnExitDisclaimer);

        agree.setEnabled(false);
        check.setOnCheckedChangeListener((button, checked) -> agree.setEnabled(checked));
        agree.setOnClickListener(v -> {
            if (!check.isChecked()) return;
            AppPreferences.acceptDisclaimer(this);
            goToMain();
        });
        exit.setOnClickListener(v -> finishAffinity());
    }

    private void goToMain() {
        startActivity(new Intent(this, MainActivity.class));
        finish();
    }
}
