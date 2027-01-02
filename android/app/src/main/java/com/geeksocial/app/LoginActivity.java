package com.geeksocial.app;

import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

public class LoginActivity extends AppCompatActivity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (Session.isLoggedIn(this)) {
            startActivity(new Intent(this, FeedActivity.class));
            finish();
            return;
        }
        setContentView(R.layout.activity_login);
        InsetHelper.apply(this, findViewById(R.id.loginRoot));

        EditText username = findViewById(R.id.username);
        EditText password = findViewById(R.id.password);
        Button loginBtn = findViewById(R.id.loginBtn);
        Button signupBtn = findViewById(R.id.signupBtn);
        TextView status = findViewById(R.id.status);

        loginBtn.setOnClickListener(v -> {
            String u = username.getText().toString().trim();
            String p = password.getText().toString();
            if (u.isEmpty() || p.isEmpty()) {
                status.setText("Username and password cannot be empty");
                return;
            }
            status.setText("Signing in...");
            new Thread(() -> {
                try {
                    org.json.JSONObject result = ApiClient.login(u, p);
                    Session.save(this, result.getJSONObject("user").getString("username"), result.getString("token"));
                    boolean terms = result.getJSONObject("user").optBoolean("termsAccepted", false);
                    runOnUiThread(() -> {
                        startActivity(new Intent(this, terms ? FeedActivity.class : TermsActivity.class));
                        finish();
                    });
                } catch (Exception e) {
                    runOnUiThread(() -> status.setText(e.getMessage()));
                }
            }).start();
        });

        signupBtn.setOnClickListener(v -> startActivity(new Intent(this, SignupActivity.class)));
    }
}
