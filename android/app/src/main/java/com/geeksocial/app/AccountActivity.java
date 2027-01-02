package com.geeksocial.app;

import android.content.Intent;
import android.os.Bundle;
import android.widget.EditText;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

public class AccountActivity extends AppCompatActivity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_account);
        InsetHelper.apply(this, findViewById(R.id.accountRoot));
        EditText password = findViewById(R.id.password);
        TextView status = findViewById(R.id.status);
        findViewById(R.id.termsBtn).setOnClickListener(v -> startActivity(new Intent(this, TermsActivity.class)));
        BottomNav.bind(this, () -> status.setText(""));
        findViewById(R.id.deleteBtn).setOnClickListener(v -> {
            String p = password.getText().toString();
            if (p.isEmpty()) {
                status.setText("Enter your password to delete the account");
                return;
            }
            status.setText("Deleting account...");
            new Thread(() -> {
                try {
                    ApiClient.deleteAccount(Session.token(this), p);
                    Session.clear(this);
                    runOnUiThread(() -> {
                        startActivity(new Intent(this, LoginActivity.class));
                        finish();
                    });
                } catch (Exception e) {
                    runOnUiThread(() -> status.setText(e.getMessage()));
                }
            }).start();
        });
    }
}
