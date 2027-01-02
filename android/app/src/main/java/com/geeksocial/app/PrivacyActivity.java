package com.geeksocial.app;

import android.os.Bundle;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

public class PrivacyActivity extends AppCompatActivity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_privacy);
        InsetHelper.apply(this, findViewById(R.id.privacyRoot));
        ((TextView) findViewById(R.id.privacyText)).setText(LegalText.PRIVACY);
    }
}
