package com.geeksocial.app;

import android.graphics.Color;
import android.os.Bundle;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import org.json.JSONArray;
import org.json.JSONObject;

public class CommentsActivity extends AppCompatActivity {
    private int postId;
    private LinearLayout commentList;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_comments);
        postId = getIntent().getIntExtra("postId", -1);
        ((TextView) findViewById(R.id.postText)).setText(getIntent().getStringExtra("postText"));
        commentList = findViewById(R.id.commentList);
        EditText input = findViewById(R.id.commentInput);
        Button button = findViewById(R.id.commentBtn);
        button.setOnClickListener(v -> {
            String text = input.getText().toString().trim();
            if (text.isEmpty()) return;
            new Thread(() -> {
                try {
                    ApiClient.comment(Session.token(this), postId, text);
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
                JSONArray posts = ApiClient.listPosts();
                JSONObject match = null;
                for (int i = 0; i < posts.length(); i++) {
                    JSONObject post = posts.getJSONObject(i);
                    if (post.optInt("id") == postId) match = post;
                }
                JSONObject found = match;
                runOnUiThread(() -> render(found));
            } catch (Exception e) {
                runOnUiThread(() -> Toast.makeText(this, e.getMessage(), Toast.LENGTH_LONG).show());
            }
        }).start();
    }

    private void render(JSONObject post) {
        commentList.removeAllViews();
        if (post == null) return;
        JSONArray comments = post.optJSONArray("comments");
        if (comments == null) return;
        for (int i = 0; i < comments.length(); i++) {
            JSONObject comment = comments.optJSONObject(i);
            if (comment == null) continue;
            TextView view = new TextView(this);
            view.setText(comment.optString("author") + ": " + comment.optString("text"));
            view.setTextColor(Color.parseColor("#00C853"));
            view.setPadding(0, 8, 0, 8);
            commentList.addView(view);
        }
    }
}
