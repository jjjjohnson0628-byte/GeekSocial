package com.geeksocial.app;

import android.app.Activity;
import android.content.Intent;
import android.widget.Button;

final class BottomNav {
    private BottomNav() {}

    static void bind(Activity activity, Runnable refresh) {
        Button feed = activity.findViewById(R.id.feedBtn);
        Button messages = activity.findViewById(R.id.messagesBtn);
        Button refreshBtn = activity.findViewById(R.id.refreshBtn);
        Button account = activity.findViewById(R.id.accountBtn);
        Button logout = activity.findViewById(R.id.logoutBtn);

        markCurrent(activity, feed, activity instanceof FeedActivity);
        markCurrent(activity, messages, activity instanceof MessagesActivity);
        markCurrent(activity, account, activity instanceof AccountActivity);

        feed.setOnClickListener(v -> open(activity, FeedActivity.class));
        messages.setOnClickListener(v -> open(activity, MessagesActivity.class));
        account.setOnClickListener(v -> open(activity, AccountActivity.class));
        refreshBtn.setOnClickListener(v -> refresh.run());
        logout.setOnClickListener(v -> {
            String token = Session.token(activity);
            Session.clear(activity);
            new Thread(() -> ApiClient.logout(token)).start();
            Intent intent = new Intent(activity, LoginActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            activity.startActivity(intent);
            activity.finish();
        });
    }

    private static void markCurrent(Activity activity, Button button, boolean current) {
        button.setEnabled(true);
        button.setBackgroundResource(current ? R.drawable.btn_primary_current : R.drawable.btn_primary);
        button.setTextColor(activity.getColor(R.color.black));
    }

    private static void open(Activity activity, Class<?> target) {
        if (activity.getClass() == target) return;
        Intent intent = new Intent(activity, target);
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        activity.startActivity(intent);
        if (!(activity instanceof FeedActivity)) {
            activity.finish();
        }
    }
}
