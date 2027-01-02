package com.geeksocial.app;

import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

public class TermsActivity extends AppCompatActivity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_terms);
        InsetHelper.apply(this, findViewById(R.id.termsRoot));
        ((TextView) findViewById(R.id.termsText)).setText(LegalText.TERMS);
        findViewById(R.id.privacyBtn).setOnClickListener(v -> startActivity(new Intent(this, PrivacyActivity.class)));
        Button accept = findViewById(R.id.acceptBtn);
        if (!Session.isLoggedIn(this)) {
            accept.setText("Close");
            accept.setOnClickListener(v -> finish());
            return;
        }
        accept.setOnClickListener(v -> new Thread(() -> {
            try {
                ApiClient.acceptTerms(Session.token(this));
                runOnUiThread(() -> {
                    startActivity(new Intent(this, FeedActivity.class));
                    finish();
                });
            } catch (Exception e) {
                runOnUiThread(() -> Toast.makeText(this, e.getMessage(), Toast.LENGTH_LONG).show());
            }
        }).start());
    }
}
