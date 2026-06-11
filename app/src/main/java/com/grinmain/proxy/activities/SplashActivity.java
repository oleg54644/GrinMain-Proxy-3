package com.grinmain.proxy.activities;

import android.animation.ObjectAnimator;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;
import com.grinmain.proxy.R;

public class SplashActivity extends AppCompatActivity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_splash);

        ImageView img = findViewById(R.id.splashImage);
        TextView title = findViewById(R.id.splashTitle);

        // Animate in
        ObjectAnimator fadeImg = ObjectAnimator.ofFloat(img, View.ALPHA, 0f, 1f);
        fadeImg.setDuration(800);
        fadeImg.setInterpolator(new DecelerateInterpolator());
        fadeImg.start();

        ObjectAnimator fadeTitle = ObjectAnimator.ofFloat(title, View.ALPHA, 0f, 1f);
        fadeTitle.setDuration(800);
        fadeTitle.setStartDelay(400);
        fadeTitle.start();

        // Scale animation on image
        ObjectAnimator scaleX = ObjectAnimator.ofFloat(img, View.SCALE_X, 0.7f, 1f);
        ObjectAnimator scaleY = ObjectAnimator.ofFloat(img, View.SCALE_Y, 0.7f, 1f);
        scaleX.setDuration(800);
        scaleY.setDuration(800);
        scaleX.setInterpolator(new DecelerateInterpolator());
        scaleY.setInterpolator(new DecelerateInterpolator());
        scaleX.start();
        scaleY.start();

        new Handler().postDelayed(() -> {
            startActivity(new Intent(SplashActivity.this, MainActivity.class));
            finish();
            overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
        }, 2500);
    }
}
