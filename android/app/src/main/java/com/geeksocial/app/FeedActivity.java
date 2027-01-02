package com.geeksocial.app;

import android.content.Intent;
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

public class FeedActivity extends AppCompatActivity {
    private LinearLayout feedList;
    private TextView status;
    private EditText postInput;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (!Session.isLoggedIn(this)) {
            startActivity(new Intent(this, LoginActivity.class));
            finish();
            return;
        }
        setContentView(R.layout.activity_feed);
        InsetHelper.apply(this, findViewById(R.id.feedRoot));
        // Existing sessions still need the current Terms and Privacy Policy.
        new Thread(() -> {
            try {
                org.json.JSONObject me = ApiClient.getUser(Session.username(this), Session.token(this));
                if (me != null && !me.optBoolean("termsAccepted", false)) {
                    runOnUiThread(() -> {
                        startActivity(new Intent(this, TermsActivity.class));
                        finish();
                    });
                }
            } catch (Exception ignored) {
            }
        }).start();
        feedList = findViewById(R.id.feedList);
        status = findViewById(R.id.status);
        postInput = findViewById(R.id.postInput);

        findViewById(R.id.refreshBtn).setOnClickListener(v -> loadFeed());
        findViewById(R.id.messagesBtn).setOnClickListener(v -> startActivity(new Intent(this, MessagesActivity.class)));
        findViewById(R.id.accountBtn).setOnClickListener(v -> startActivity(new Intent(this, AccountActivity.class)));
        findViewById(R.id.logoutBtn).setOnClickListener(v -> {
            String token = Session.token(this);
            Session.clear(this);
            new Thread(() -> ApiClient.logout(token)).start();
            startActivity(new Intent(this, LoginActivity.class));
            finish();
        });
        findViewById(R.id.postBtn).setOnClickListener(v -> {
            String text = postInput.getText().toString().trim();
            if (text.isEmpty()) return;
            new Thread(() -> {
                try {
                    ApiClient.createPost(Session.token(this), text);
                    runOnUiThread(() -> {
                        postInput.setText("");
                        loadFeed();
                    });
                } catch (Exception e) {
                    runOnUiThread(() -> Toast.makeText(this, e.getMessage(), Toast.LENGTH_LONG).show());
                }
            }).start();
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (Session.isLoggedIn(this)) loadFeed();
    }

    private void loadFeed() {
        status.setText("Loading feed...");
        new Thread(() -> {
            try {
                JSONArray posts = ApiClient.listPosts(Session.token(this));
                runOnUiThread(() -> render(posts));
            } catch (Exception e) {
                runOnUiThread(() -> status.setText(e.getMessage()));
            }
        }).start();
    }

    private void render(JSONArray posts) {
        feedList.removeAllViews();
        status.setText(Session.username(this) + "  |  " + posts.length() + " posts");
        String me = Session.username(this);
        for (int i = 0; i < posts.length(); i++) {
            JSONObject post = posts.optJSONObject(i);
            if (post == null) continue;
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(12, 12, 12, 12);
            card.setBackgroundColor(Color.parseColor("#40245E"));

            TextView author = new TextView(this);
            author.setText(post.optString("author"));
            author.setTextColor(Color.BLACK);
            author.setTextSize(16);
            author.setBackgroundColor(Color.parseColor("#B4F0B4"));
            author.setPadding(12, 12, 12, 12);
            card.addView(author);

            TextView text = new TextView(this);
            text.setText(post.optString("text"));
            text.setTextColor(Color.parseColor("#00C853"));
            text.setPadding(8, 12, 8, 8);
            card.addView(text);

            JSONArray likes = post.optJSONArray("likes");
            JSONArray comments = post.optJSONArray("comments");
            boolean liked = false;
            if (likes != null) {
                for (int j = 0; j < likes.length(); j++) {
                    if (me.equals(likes.optString(j))) liked = true;
                }
            }
            int likeCount = likes == null ? 0 : likes.length();
            int commentCount = comments == null ? 0 : comments.length();
            int postId = post.optInt("id");

            FlowLayout actions = new FlowLayout(this);

            Button likeBtn = new Button(this);
            likeBtn.setText("❤ " + likeCount + (liked ? " (Liked)" : ""));
            likeBtn.setBackgroundColor(Color.parseColor(liked ? "#388E3C" : "#1B5E20"));
            likeBtn.setTextColor(Color.parseColor("#40245E"));
            likeBtn.setMinHeight(dp(48));
            setActionMargins(likeBtn);
            boolean alreadyLiked = liked;
            likeBtn.setOnClickListener(v -> new Thread(() -> {
                try {
                    if (alreadyLiked) ApiClient.unlikePost(Session.token(this), postId);
                    else ApiClient.likePost(Session.token(this), postId);
                    runOnUiThread(this::loadFeed);
                } catch (Exception e) {
                    runOnUiThread(() -> Toast.makeText(this, e.getMessage(), Toast.LENGTH_LONG).show());
                }
            }).start());
            actions.addView(likeBtn);

            Button commentBtn = new Button(this);
            commentBtn.setText("Comments " + commentCount);
            commentBtn.setBackgroundColor(Color.parseColor("#388E3C"));
            commentBtn.setTextColor(Color.parseColor("#40245E"));
            commentBtn.setMinHeight(dp(48));
            setActionMargins(commentBtn);
            commentBtn.setOnClickListener(v -> {
                Intent intent = new Intent(this, CommentsActivity.class);
                intent.putExtra("postId", postId);
                intent.putExtra("postText", post.optString("text"));
                startActivity(intent);
            });
            actions.addView(commentBtn);

            if (!me.equals(post.optString("author"))) {
                Button reportBtn = new Button(this);
                reportBtn.setText("Report");
                reportBtn.setBackgroundColor(Color.parseColor("#1B5E20"));
                reportBtn.setTextColor(Color.parseColor("#40245E"));
                reportBtn.setMinHeight(dp(48));
                setActionMargins(reportBtn);
                reportBtn.setOnClickListener(v -> promptReport("post", postId, post.optString("author")));
                actions.addView(reportBtn);

                Button blockBtn = new Button(this);
                blockBtn.setText("Block");
                blockBtn.setBackgroundColor(Color.parseColor("#1B5E20"));
                blockBtn.setTextColor(Color.parseColor("#40245E"));
                blockBtn.setMinHeight(dp(48));
                setActionMargins(blockBtn);
                String authorName = post.optString("author");
                blockBtn.setOnClickListener(v -> new Thread(() -> {
                    try {
                        ApiClient.block(Session.token(this), authorName);
                        runOnUiThread(this::loadFeed);
                    } catch (Exception e) {
                        runOnUiThread(() -> Toast.makeText(this, e.getMessage(), Toast.LENGTH_LONG).show());
                    }
                }).start());
                actions.addView(blockBtn);
            }
            card.addView(actions);

            if (comments != null) {
                for (int j = 0; j < comments.length(); j++) {
                    JSONObject comment = comments.optJSONObject(j);
                    if (comment == null) continue;
                    TextView c = new TextView(this);
                    c.setText(comment.optString("author") + ": " + comment.optString("text"));
                    c.setTextColor(Color.parseColor("#00C853"));
                    card.addView(c);
                }
            }

            feedList.addView(card);
        }
    }

    private void setActionMargins(Button button) {
        FlowLayout.MarginLayoutParams params = new FlowLayout.MarginLayoutParams(
                FlowLayout.LayoutParams.WRAP_CONTENT, FlowLayout.LayoutParams.WRAP_CONTENT);
        params.setMargins(0, 0, dp(8), dp(4));
        button.setLayoutParams(params);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private void promptReport(String type, int targetId, String targetUsername) {
        android.widget.EditText input = new android.widget.EditText(this);
        new androidx.appcompat.app.AlertDialog.Builder(this)
            .setTitle("Report")
            .setMessage("Describe the problem")
            .setView(input)
            .setPositiveButton("Send", (d, w) -> new Thread(() -> {
                try {
                    ApiClient.report(Session.token(this), type, targetId, targetUsername, input.getText().toString());
                    runOnUiThread(() -> Toast.makeText(this, "Report submitted", Toast.LENGTH_LONG).show());
                } catch (Exception e) {
                    runOnUiThread(() -> Toast.makeText(this, e.getMessage(), Toast.LENGTH_LONG).show());
                }
            }).start())
            .setNegativeButton("Cancel", null)
            .show();
    }
}
