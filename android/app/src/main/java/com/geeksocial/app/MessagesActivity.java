package com.geeksocial.app;

import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

public class MessagesActivity extends AppCompatActivity {
    private Spinner spinner;
    private LinearLayout contactList;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_messages);
        InsetHelper.apply(this, findViewById(R.id.messagesRoot));
        spinner = findViewById(R.id.userSpinner);
        contactList = findViewById(R.id.contactList);
        findViewById(R.id.openBtn).setOnClickListener(v -> {
            Object selected = spinner.getSelectedItem();
            if (selected != null) openConversation(selected.toString());
        });
        BottomNav.bind(this, this::load);
    }

    @Override
    protected void onResume() {
        super.onResume();
        load();
    }

    private void load() {
        new Thread(() -> {
            try {
                JSONArray users = ApiClient.listUsers();
                JSONArray contacts = ApiClient.contacts(Session.token(this));
                List<String> names = new ArrayList<>();
                String me = Session.username(this);
                for (int i = 0; i < users.length(); i++) {
                    JSONObject user = users.getJSONObject(i);
                    String name = user.optString("username");
                    if (!name.equals(me)) names.add(name);
                }
                runOnUiThread(() -> {
                    spinner.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, names));
                    contactList.removeAllViews();
                    for (int i = 0; i < contacts.length(); i++) {
                        String contact = contacts.optString(i);
                        Button button = new Button(this);
                        button.setText(contact);
                        button.setBackgroundColor(Color.parseColor("#1B5E20"));
                        button.setTextColor(Color.parseColor("#40245E"));
                        button.setOnClickListener(v -> openConversation(contact));
                        contactList.addView(button);
                    }
                });
            } catch (Exception e) {
                runOnUiThread(() -> Toast.makeText(this, e.getMessage(), Toast.LENGTH_LONG).show());
            }
        }).start();
    }

    private void openConversation(String other) {
        Intent intent = new Intent(this, ConversationActivity.class);
        intent.putExtra("other", other);
        startActivity(intent);
    }
}
