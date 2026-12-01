package edu.hitsz;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

/**
 * 难度选择页（实验三）：科技风首页。
 * 点难度按钮 → Intent 携带难度与音乐开关状态 → 跳转 GameActivity。
 */
public class MainActivity extends AppCompatActivity {

    private boolean musicOn = true;
    private TextView btnMusic;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        WindowInsetsControllerCompat controller =
                WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
        controller.hide(WindowInsetsCompat.Type.systemBars());
        controller.setSystemBarsBehavior(
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);

        setContentView(R.layout.activity_difficulty);

        findViewById(R.id.btnEasy).setOnClickListener(v -> startGame("easy"));
        findViewById(R.id.btnNormal).setOnClickListener(v -> startGame("normal"));
        findViewById(R.id.btnHard).setOnClickListener(v -> startGame("hard"));

        // 排行榜入口（实验四）
        findViewById(R.id.btnRank).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, RankActivity.class));
            }
        });

        btnMusic = findViewById(R.id.btnMusic);
        btnMusic.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                musicOn = !musicOn;
                if (musicOn) {
                    btnMusic.setText("♪  BGM：ON");
                    btnMusic.setTextColor(0xFF8FD9F7);
                } else {
                    btnMusic.setText("♪  BGM：OFF");
                    btnMusic.setTextColor(0xFF6C8199);
                }
            }
        });
    }

    /** 用 Intent 把难度和音乐开关状态传给游戏页 */
    private void startGame(String difficulty) {
        Intent intent = new Intent(MainActivity.this, GameActivity.class);
        intent.putExtra(GameActivity.EXTRA_DIFFICULTY, difficulty);
        intent.putExtra(GameActivity.EXTRA_MUSIC, musicOn);
        startActivity(intent);
    }
}
