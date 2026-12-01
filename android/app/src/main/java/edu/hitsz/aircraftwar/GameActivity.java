package edu.hitsz.aircraftwar;

import android.content.DialogInterface;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Message;
import android.text.InputType;
import android.util.Log;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import edu.hitsz.aircraftwar.business.BaseGame;
import edu.hitsz.aircraftwar.business.EasyGame;
import edu.hitsz.aircraftwar.business.HardGame;
import edu.hitsz.aircraftwar.business.NormalGame;
import edu.hitsz.aircraftwar.net.BattleClient;

/**
 * 游戏页面宿主：加载 SurfaceView 子类（实验2 p21），
 * 并在主线程处理「游戏结束」消息（实验3 p30-p32：子线程不能直接改 UI）。
 * <p>
 * 实验五新增<b>联机模式</b>（{@link #EXTRA_ONLINE}）：
 * 用 {@link FrameLayout} 把 SurfaceView 与「对手分数」浮层叠在一起；
 * {@link BattleClient} 的所有回调都已在主线程，这里直接更新控件。
 * 非联机模式的分支与实验三完全一致，一行行为都没变。
 */
public class GameActivity extends AppCompatActivity {
    private static final String TAG = "GameActivity";

    /** 是否联机对战（boolean）。 */
    public static final String EXTRA_ONLINE = "extra_online";
    /** 联机服务器地址（String）。 */
    public static final String EXTRA_SERVER_HOST = "extra_server_host";
    /** 联机服务器端口（int）。 */
    public static final String EXTRA_SERVER_PORT = "extra_server_port";

    private BaseGame game;
    private boolean gameOverHandled = false;

    // ---------------- 联机状态 ----------------
    private boolean online = false;
    private String serverHost;
    private int serverPort;
    private BattleClient battleClient;
    private TextView tvOpponentScore;
    private TextView tvBattleStatus;
    /** 本局最终分（我方阵亡时记录）。 */
    private int myFinalScore = 0;
    /** 我方已阵亡（已向服务端发过 DEAD）。 */
    private boolean localDead = false;
    /** 已收到服务端的 GAMEOVER 结算帧。 */
    private boolean serverGameOver = false;
    /** 结算弹窗是否已经弹过，避免重复。 */
    private boolean resultDialogShown = false;
    /** 我方是玩家 1 还是 2（服务端 START 帧告知）。 */
    private int myPlayerIndex = 0;

    private final Handler mainHandler = new Handler(Looper.getMainLooper()) {
        @Override
        public void handleMessage(Message msg) {
            if (msg.what == BaseGame.MSG_GAME_OVER) {
                BaseGame.GameResult result = (BaseGame.GameResult) msg.obj;
                onGameOver(result);
            }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        String difficulty = getIntent().getStringExtra(MainActivity.EXTRA_DIFFICULTY);
        if (difficulty == null) {
            difficulty = MainActivity.DIFFICULTY_NORMAL;
        }
        switch (difficulty) {
            case MainActivity.DIFFICULTY_EASY:
                game = new EasyGame(this, mainHandler);
                break;
            case MainActivity.DIFFICULTY_HARD:
                game = new HardGame(this, mainHandler);
                break;
            case MainActivity.DIFFICULTY_NORMAL:
            default:
                game = new NormalGame(this, mainHandler);
                break;
        }

        online = getIntent().getBooleanExtra(EXTRA_ONLINE, false);
        if (online) {
            serverHost = getIntent().getStringExtra(EXTRA_SERVER_HOST);
            serverPort = getIntent().getIntExtra(EXTRA_SERVER_PORT, 8888);
            setContentView(buildOnlineContentView());
            startBattleConnection();
        } else {
            // 非联机：与实验三完全一致，直接 setContentView(game)
            setContentView(game);
        }
        Log.i(TAG, "进入游戏界面，难度=" + difficulty + (online ? "（联机 " + serverHost + ":" + serverPort + "）" : ""));
    }

    /**
     * 联机布局：FrameLayout 里先放 SurfaceView，再叠右上角的对手分数浮层。
     * 浮层来自 {@code res/layout/overlay_battle.xml}（所以 tv_opponent_score 是布局里的真实 id）。
     */
    private FrameLayout buildOnlineContentView() {
        FrameLayout container = new FrameLayout(this);
        container.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        container.addView(game, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout overlay = (LinearLayout) getLayoutInflater()
                .inflate(R.layout.overlay_battle, container, false);
        tvOpponentScore = overlay.findViewById(R.id.tv_opponent_score);
        tvBattleStatus = overlay.findViewById(R.id.tv_battle_status);
        tvOpponentScore.setText(R.string.battle_opponent_score_pending);

        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.gravity = Gravity.TOP | Gravity.END;
        int margin = (int) (getResources().getDisplayMetrics().density * 12);
        lp.setMargins(margin, margin, margin, margin);
        container.addView(overlay, lp);
        return container;
    }

    /** 建连：BattleClient 内部起子线程，所有回调都在主线程。 */
    private void startBattleConnection() {
        battleClient = new BattleClient();
        game.setBattleClient(battleClient);
        updateStatus(getString(R.string.battle_connecting, serverHost, serverPort));
        battleClient.connect(serverHost, serverPort, new BattleClient.Listener() {
            @Override
            public void onConnected() {
                updateStatus(getString(R.string.battle_connected));
            }

            @Override
            public void onStart(int player) {
                myPlayerIndex = player;
                updateStatus(getString(R.string.battle_started, player));
                toast(getString(R.string.battle_started, player));
            }

            @Override
            public void onOpponentScore(int score) {
                if (tvOpponentScore != null) {
                    tvOpponentScore.setText(getString(R.string.battle_opponent_score, score));
                }
            }

            @Override
            public void onGameOver(int[] scores, int winner) {
                serverGameOver = true;
                int myIndex = myPlayerIndex >= 1 ? myPlayerIndex : 1;
                int myScore = scores[myIndex - 1];
                int oppScore = scores[2 - myIndex];
                if (myFinalScore <= 0) {
                    myFinalScore = myScore;
                }
                if (tvOpponentScore != null) {
                    tvOpponentScore.setText(getString(R.string.battle_opponent_score, oppScore));
                }
                showOnlineResult(myFinalScore, oppScore, winner, myIndex);
            }

            @Override
            public void onOpponentLeft() {
                updateStatus(getString(R.string.battle_opponent_left));
                toast(getString(R.string.battle_opponent_left));
                if (localDead) {
                    showOnlineResult(myFinalScore, 0, -1, myPlayerIndex);
                }
            }

            @Override
            public void onRoomFull() {
                updateStatus(getString(R.string.battle_room_full));
                showFatalDialog(getString(R.string.battle_room_full));
            }

            @Override
            public void onServerStop() {
                updateStatus(getString(R.string.battle_server_stop));
                toast(getString(R.string.battle_server_stop));
                if (localDead && !resultDialogShown) {
                    showOnlineResult(myFinalScore, 0, -1, myPlayerIndex);
                }
            }

            @Override
            public void onError(String message) {
                Log.e(TAG, "联机错误：" + message);
                updateStatus(getString(R.string.battle_error, message));
                if (!localDead) {
                    showFatalDialog(getString(R.string.battle_error, message));
                }
            }

            @Override
            public void onClosed() {
                Log.i(TAG, "联机连接已关闭");
            }
        });
    }

    private void updateStatus(String text) {
        if (tvBattleStatus != null) {
            tvBattleStatus.setText(text);
        }
    }

    /** 统一的 Toast 出口：Activity 已经销毁时直接忽略，避免 WindowLeaked / BadTokenException。 */
    private void toast(String text) {
        if (isFinishing() || isDestroyed()) {
            return;
        }
        Toast.makeText(this, text, Toast.LENGTH_SHORT).show();
    }

    /** 连接失败 / 房间满：给「重试」与「退出对战」，绝不静默卡住。 */
    private void showFatalDialog(String message) {
        if (isFinishing() || isDestroyed()) {
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.battle_title)
                .setMessage(message)
                .setCancelable(false)
                .setPositiveButton(R.string.battle_retry, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        reconnect();
                    }
                })
                .setNegativeButton(R.string.battle_exit, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        finish();
                    }
                })
                .show();
    }

    /** 重连：先关旧连接，再重新建连（游戏本身继续跑）。 */
    private void reconnect() {
        if (battleClient != null) {
            battleClient.close();
            battleClient = null;
        }
        localDead = false;
        serverGameOver = false;
        resultDialogShown = false;
        myPlayerIndex = 0;
        startBattleConnection();
    }

    /** 游戏结束：主线程弹窗输入姓名 → 保存成绩 → 跳转排行榜（非联机路径，保持原样）。 */
    private void onGameOver(BaseGame.GameResult result) {
        if (gameOverHandled || isFinishing()) {
            return;
        }
        gameOverHandled = true;

        if (online) {
            // 联机模式：我方阵亡后不立刻结算，等服务器把双方的 DEAD 都收齐后广播 GAMEOVER
            myFinalScore = result.score;
            localDead = true;
            updateStatus(getString(R.string.battle_waiting_rival));
            return;
        }

        final EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_TEXT);
        input.setHint("输入姓名（留空则为匿名玩家）");

        new AlertDialog.Builder(this)
                .setTitle("游戏结束")
                .setMessage("本局得分：" + result.score)
                .setView(input)
                .setCancelable(false)
                .setPositiveButton("保存成绩", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        String name = input.getText().toString();
                        game.saveRecord(name, result.score);
                        Intent intent = new Intent(GameActivity.this, RankActivity.class);
                        intent.putExtra(MainActivity.EXTRA_DIFFICULTY, result.difficulty);
                        startActivity(intent);
                        finish();
                    }
                })
                .show();
    }

    /**
     * 联机结算弹窗：双方最终分数 + 胜负，确认后输入姓名保存成绩并跳排行榜。
     *
     * @param winner 服务端给的赢家（1/2，同分 0）；-1 表示对手中途离开，不判胜负
     */
    private void showOnlineResult(int myScore, int oppScore, int winner, int myIndex) {
        if (resultDialogShown || isFinishing() || isDestroyed()) {
            return;
        }
        resultDialogShown = true;

        String verdict;
        if (winner == -1) {
            verdict = getString(R.string.battle_result_opponent_left);
        } else if (winner == 0) {
            verdict = getString(R.string.battle_result_draw);
        } else if (winner == myIndex) {
            verdict = getString(R.string.battle_result_win);
        } else {
            verdict = getString(R.string.battle_result_lose);
        }

        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (getResources().getDisplayMetrics().density * 20);
        container.setPadding(pad, pad / 2, pad, 0);

        TextView message = new TextView(this);
        message.setText(getString(R.string.battle_result_message, myScore, oppScore, verdict));
        message.setTextSize(16f);
        container.addView(message);

        final EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_TEXT);
        input.setHint(R.string.rank_dialog_name_hint);
        input.setSingleLine(true);
        container.addView(input);

        new AlertDialog.Builder(this)
                .setTitle(R.string.battle_result_title)
                .setView(container)
                .setCancelable(false)
                .setPositiveButton(R.string.battle_save_and_rank, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        saveAndJumpRank(input.getText().toString());
                    }
                })
                .show();
    }

    private void saveAndJumpRank(String name) {
        if (game != null) {
            game.saveRecord(name, myFinalScore);
        }
        Intent intent = new Intent(this, RankActivity.class);
        intent.putExtra(MainActivity.EXTRA_DIFFICULTY,
                game == null ? MainActivity.DIFFICULTY_NORMAL : game.getGameDifficulty());
        startActivity(intent);
        finish();
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (game != null) {
            game.stopGame();
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (battleClient != null) {
            // 还没结算就退出：主动 QUIT，让服务端把座位让出来并通知对手
            if (!serverGameOver) {
                battleClient.sendQuit();
            }
            battleClient.close();
            battleClient = null;
        }
        if (game != null) {
            game.stopGame();
            game = null;
        }
    }
}
