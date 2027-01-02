package com.geeksocial.app;

import android.os.Bundle;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import org.json.JSONArray;
import org.json.JSONObject;

public class ConversationActivity extends AppCompatActivity {
    private String other;
    private TextView thread;
    private ScrollView scroll;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_conversation);
        InsetHelper.apply(this, findViewById(R.id.conversationRoot));
        other = getIntent().getStringExtra("other");
        ((TextView) findViewById(R.id.title)).setText(other);
        thread = findViewById(R.id.thread);
        scroll = findViewById(R.id.scroll);
        EditText input = findViewById(R.id.input);
        Button send = findViewById(R.id.sendBtn);
        findViewById(R.id.reportBtn).setOnClickListener(v -> new Thread(() -> {
            try {
                ApiClient.report(Session.token(this), "user", 0, other, "Reported from messages");
                runOnUiThread(() -> Toast.makeText(this, "Report submitted", Toast.LENGTH_LONG).show());
            } catch (Exception e) {
                runOnUiThread(() -> Toast.makeText(this, e.getMessage(), Toast.LENGTH_LONG).show());
            }
        }).start());
        findViewById(R.id.blockBtn).setOnClickListener(v -> new Thread(() -> {
            try {
                ApiClient.block(Session.token(this), other);
                runOnUiThread(this::finish);
            } catch (Exception e) {
                runOnUiThread(() -> Toast.makeText(this, e.getMessage(), Toast.LENGTH_LONG).show());
            }
        }).start());
        send.setOnClickListener(v -> {
            String text = input.getText().toString().trim();
            if (text.isEmpty()) return;
            new Thread(() -> {
                try {
                    ApiClient.sendMessage(Session.token(this), other, text);
                    runOnUiThread(() -> {
                        input.setText("");
                        load();
                    });
                } catch (Exception e) {
                    runOnUiThread(() -> Toast.makeText(this, e.getMessage(), Toast.LENGTH_LONG).show());
                }
            }).start();
        });
        load();
    }

    private void load() {
        new Thread(() -> {
            try {
                ApiClient.markRead(Session.token(this), other);
                JSONArray messages = ApiClient.conversation(Session.token(this), other);
                StringBuilder sb = new StringBuilder();
                String me = Session.username(this);
                for (int i = 0; i < messages.length(); i++) {
                    JSONObject message = messages.getJSONObject(i);
                    String sender = message.optString("sender");
                    sb.append(sender.equals(me) ? "You" : sender)
                        .append(": ")
                        .append(message.optString("text"))
                        .append("\n");
                }
                runOnUiThread(() -> {
                    thread.setText(sb.toString());
                    scroll.post(() -> scroll.fullScroll(ScrollView.FOCUS_DOWN));
                });
            } catch (Exception e) {
                runOnUiThread(() -> Toast.makeText(this, e.getMessage(), Toast.LENGTH_LONG).show());
            }
        }).start();
    }
}
