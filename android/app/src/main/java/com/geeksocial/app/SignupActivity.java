package com.geeksocial.app;

import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

public class SignupActivity extends AppCompatActivity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_signup);
        InsetHelper.apply(this, findViewById(R.id.signupRoot));

        EditText username = findViewById(R.id.username);
        EditText password = findViewById(R.id.password);
        EditText confirm = findViewById(R.id.confirm);
        Button createBtn = findViewById(R.id.createBtn);
        CheckBox termsCheck = findViewById(R.id.termsCheck);
        TextView status = findViewById(R.id.status);
        findViewById(R.id.termsBtn).setOnClickListener(v -> startActivity(new Intent(this, TermsActivity.class)));
        findViewById(R.id.privacyBtn).setOnClickListener(v -> startActivity(new Intent(this, PrivacyActivity.class)));

        createBtn.setOnClickListener(v -> {
            String u = username.getText().toString().trim();
            String p = password.getText().toString();
            String c = confirm.getText().toString();
            if (u.isEmpty() || p.isEmpty()) {
                status.setText("Username and password cannot be empty");
                return;
            }
            if (!p.equals(c)) {
                status.setText("Passwords do not match");
                return;
            }
            if (!termsCheck.isChecked()) {
                status.setText("You must agree to the Terms of Use and Privacy Policy");
                return;
            }
            status.setText("Creating account...");
            new Thread(() -> {
                try {
                    ApiClient.register(u, p, true);
                    runOnUiThread(() -> {
                        status.setText("Account created. Please login.");
                        finish();
                    });
                } catch (Exception e) {
                    runOnUiThread(() -> status.setText(e.getMessage()));
                }
            }).start();
        });
    }
}
