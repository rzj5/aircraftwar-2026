package edu.hitsz;

import android.content.DialogInterface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Message;
import android.util.Log;
import android.view.WindowManager;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import edu.hitsz.application.BaseGame;
import edu.hitsz.application.EasyGame;
import edu.hitsz.application.HardGame;
import edu.hitsz.application.NormalGame;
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

    /** 子线程发来消息后，在这里更新 UI：弹结算框，让玩家重开或回首页 */
    private void showGameOverDialog(int score) {
        Log.d(TAG, "show game over dialog, score=" + score);
        if (isFinishing() || isDestroyed() || gameOverDialog != null) {
            return;
        }
        gameOverDialog = new AlertDialog.Builder(this, R.style.Theme_AircraftWar_Dialog)
                .setTitle("GAME OVER")
                .setMessage("本局得分：" + score)
                .setPositiveButton("再来一局", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        gameOverDialog = null;
                        if (game != null) {
                            game.restartGame();
                        }
                    }
                })
                .setNegativeButton("返回首页", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        gameOverDialog = null;
                        finish();
                    }
                })
                .setCancelable(false)
                .create();
        gameOverDialog.show();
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
        if (gameOverDialog != null) {
            gameOverDialog.dismiss();
            gameOverDialog = null;
        }
        // 页面销毁：停 BGM、释放 SoundPool 占用的解码内存
        GameAudio.release();
        super.onDestroy();
    }
}
