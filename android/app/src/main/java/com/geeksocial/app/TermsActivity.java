package com.geeksocial.app;

import android.content.Intent;
import android.os.Bundle;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

public class TermsActivity extends AppCompatActivity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_terms);
        findViewById(R.id.acceptBtn).setOnClickListener(v -> {
            if (!Session.isLoggedIn(this)) {
                finish();
                return;
            }
            new Thread(() -> {
                try {
                    ApiClient.acceptTerms(Session.token(this));
                    runOnUiThread(() -> {
                        startActivity(new Intent(this, FeedActivity.class));
                        finish();
                    });
                } catch (Exception e) {
                    runOnUiThread(() -> Toast.makeText(this, e.getMessage(), Toast.LENGTH_LONG).show());
                }
            }).start();
        });
    }
}
