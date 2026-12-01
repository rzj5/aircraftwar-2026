package edu.hitsz;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Message;
import android.util.Log;
import android.view.View;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

import edu.hitsz.application.BaseGame;
import edu.hitsz.application.EasyGame;
import edu.hitsz.application.HardGame;
import edu.hitsz.application.NormalGame;
import edu.hitsz.dao.ScoreDaoFactory;
import edu.hitsz.entity.ScoreRecord;
import edu.hitsz.music.GameAudio;

/**
 * 游戏页：接收难度选择页传来的难度，创建对应的 BaseGame(SurfaceView)。
 *
 * 同时承担「MVC 里的 Controller + View」角色：
 * 主线程 Handler 接收 BaseGame（子线程）发来的游戏结束消息，再更新 UI。
 */
public class GameActivity extends AppCompatActivity {

    public static final String EXTRA_DIFFICULTY = "extra_difficulty";
    public static final String EXTRA_MUSIC = "extra_music";
    private static final String TAG = "AircraftWar";

    /** 音乐开关状态，来自难度选择页 */
    private boolean musicEnabled = true;
    /** 本局难度，写进排行榜记录用 */
    private String currentDifficulty = "easy";
    /** 上一次输入的名字，下次弹框默认带上，省得反复输入 */
    private static String lastName = "玩家";
    /** 本局分数是否已入库，防止死一次写两条 */
    private boolean scoreSaved = false;

    private BaseGame game;
    private Handler gameOverHandler;
    private AlertDialog gameOverDialog;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        WindowInsetsControllerCompat controller =
                WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
        controller.hide(WindowInsetsCompat.Type.systemBars());
        controller.setSystemBarsBehavior(
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);

        String difficulty = getIntent().getStringExtra(EXTRA_DIFFICULTY);
        if ("hard".equals(difficulty)) {
            currentDifficulty = "hard";
        } else if ("normal".equals(difficulty)) {
            currentDifficulty = "normal";
        } else {
            currentDifficulty = "easy";
        }
        musicEnabled = getIntent().getBooleanExtra(EXTRA_MUSIC, true);
        Log.d(TAG, "GameActivity start, difficulty=" + difficulty + ", music=" + musicEnabled);

        // 在主线程创建 Handler：系统已为主线程绑定了 Looper
        gameOverHandler = new Handler(Looper.getMainLooper()) {
            @Override
            public void handleMessage(Message msg) {
                if (msg.what == BaseGame.MSG_GAME_OVER) {
                    showGameOverDialog(msg.arg1);
                }
            }
        };

        game = createGame(difficulty);
        game.setMusicEnabled(musicEnabled);
        game.setGameOverHandler(gameOverHandler);
        setContentView(game);
    }

    private BaseGame createGame(String difficulty) {
        if ("hard".equals(difficulty)) {
            return new HardGame(this);
        }
        if ("normal".equals(difficulty)) {
            return new NormalGame(this);
        }
        return new EasyGame(this);
    }

    /** 子线程发来消息后，在这里更新 UI：弹结算框，输入名字、记入排行榜，再选下一步 */
    private void showGameOverDialog(final int score) {
        Log.d(TAG, "show game over dialog, score=" + score);
        if (isFinishing() || isDestroyed() || gameOverDialog != null) {
            return;
        }
        scoreSaved = false;

        View content = getLayoutInflater().inflate(R.layout.dialog_game_over, null);
        TextView tvScore = content.findViewById(R.id.tvScore);
        tvScore.setText("本局得分：" + score + "　·　" + labelOf(currentDifficulty));

        final EditText etName = content.findViewById(R.id.etName);
        etName.setText(lastName);
        etName.setSelection(etName.getText().length());

        content.findViewById(R.id.btnReplay).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                saveScore(score, etName);
                dismissGameOverDialog();
                if (game != null) {
                    game.restartGame();
                }
            }
        });

        content.findViewById(R.id.btnRank).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                saveScore(score, etName);
                dismissGameOverDialog();
                startActivity(new Intent(GameActivity.this, RankActivity.class));
                finish();
            }
        });

        content.findViewById(R.id.btnHome).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                saveScore(score, etName);
                dismissGameOverDialog();
                finish();
            }
        });

        gameOverDialog = new AlertDialog.Builder(this, R.style.Theme_AircraftWar_Dialog)
                .setTitle("GAME OVER")
                .setView(content)
                .create();
        gameOverDialog.setCancelable(false);
        gameOverDialog.setCanceledOnTouchOutside(false);
        gameOverDialog.show();
        // 默认不弹软键盘，避免把按钮顶出屏幕；玩家想改名点一下输入框即可
        if (gameOverDialog.getWindow() != null) {
            gameOverDialog.getWindow().setSoftInputMode(
                    WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        }
    }

    private void dismissGameOverDialog() {
        if (gameOverDialog != null) {
            gameOverDialog.dismiss();
            gameOverDialog = null;
        }
    }

    /** 把本局成绩写进排行榜：名字取输入框内容，空则用默认名；每条记录只写一次 */
    private void saveScore(int score, EditText etName) {
        if (scoreSaved) {
            return;
        }
        scoreSaved = true;
        String name = etName.getText().toString().trim();
        if (name.isEmpty()) {
            name = "玩家";
        }
        lastName = name;
        String time = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
                .format(new Date());
        ScoreRecord record = new ScoreRecord(name, score, time, currentDifficulty);
        ScoreDaoFactory.getDao(this).addRecord(record);
        Log.d(TAG, "score saved: " + name + " / " + score + " / " + currentDifficulty);
    }

    private String labelOf(String difficulty) {
        if ("hard".equals(difficulty)) {
            return "困难";
        }
        if ("normal".equals(difficulty)) {
            return "中等";
        }
        return "简单";
    }

    /** 退到后台：暂停 BGM，避免玩家切走后音乐还在响 */
    @Override
    protected void onStop() {
        super.onStop();
        GameAudio.pauseBgm();
    }

    /** 回到前台：游戏没结束就继续放 BGM */
    @Override
    protected void onStart() {
        super.onStart();
        if (game != null && !game.isGameOver()) {
            GameAudio.resumeBgm();
        }
    }

    @Override
    protected void onDestroy() {
        Log.d(TAG, "GameActivity onDestroy");
        dismissGameOverDialog();
        // 页面销毁：停 BGM、释放 SoundPool 占用的解码内存
        GameAudio.release();
        super.onDestroy();
    }
}
