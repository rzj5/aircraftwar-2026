package edu.hitsz.aircraftwar;

import android.content.DialogInterface;
import android.content.Intent;
import android.os.Bundle;
import android.text.InputType;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import edu.hitsz.aircraftwar.image.BitmapManager;
import edu.hitsz.aircraftwar.music.MyMediaPlayer;
import edu.hitsz.aircraftwar.music.MySoundPool;
import edu.hitsz.aircraftwar.net.NetConfig;

/**
 * 难度选择页面（实验3 实验内容①②③）。
 * 桌面版对应 edu.hitsz.ui.StartMenuPanel：三个按钮直接开新 JPanel，
 * Android 侧改为 Intent 跳转到 GameActivity，并携带难度参数。
 * <p>
 * 实验五新增两个入口：
 * <ul>
 *   <li>「联机对战」→ 弹窗填服务器 IP/端口（默认值可改，真机填电脑局域网 IP），
 *       确认后带 {@link GameActivity#EXTRA_ONLINE} 启动 GameActivity；</li>
 *   <li>「云排行榜」→ 进 {@link CloudRankActivity}，用 OkHttp 拉服务端榜单。</li>
 * </ul>
 */
public class MainActivity extends AppCompatActivity {

    public static final String EXTRA_DIFFICULTY = "extra_difficulty";
    public static final String DIFFICULTY_EASY = "easy";
    public static final String DIFFICULTY_NORMAL = "normal";
    public static final String DIFFICULTY_HARD = "hard";

    private Switch musicSwitch;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        BitmapManager.load(this);
        MyMediaPlayer.getInstance().init(this);
        MySoundPool.getInstance().init(this);

        Button easyButton = findViewById(R.id.button_easy);
        Button normalButton = findViewById(R.id.button_normal);
        Button hardButton = findViewById(R.id.button_hard);
        Button rankButton = findViewById(R.id.button_rank);
        Button battleButton = findViewById(R.id.button_battle);
        Button cloudRankButton = findViewById(R.id.button_cloud_rank);
        musicSwitch = findViewById(R.id.switch_music);

        easyButton.setOnClickListener(v -> startGame(DIFFICULTY_EASY));
        normalButton.setOnClickListener(v -> startGame(DIFFICULTY_NORMAL));
        hardButton.setOnClickListener(v -> startGame(DIFFICULTY_HARD));
        rankButton.setOnClickListener(v -> startActivity(new Intent(this, RankActivity.class)));

        // 实验5：联机对战
        battleButton.setOnClickListener(v -> showBattleDialog());
        // 实验5：云排行榜
        cloudRankButton.setOnClickListener(v ->
                startActivity(new Intent(this, CloudRankActivity.class)));

        musicSwitch.setChecked(MyMediaPlayer.getInstance().isMusicEnabled());
        musicSwitch.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                MyMediaPlayer.getInstance().setMusicEnabled(isChecked);
                MySoundPool.getInstance().setSoundEnabled(isChecked);
            }
        });
    }

    private void startGame(String difficulty) {
        Intent intent = new Intent(this, GameActivity.class);
        intent.putExtra(EXTRA_DIFFICULTY, difficulty);
        startActivity(intent);
    }

    /**
     * 联机对战设置弹窗：服务器地址 + 端口都可编辑。
     * <p>
     * 地址<b>不写死</b>：模拟器访问宿主机用 10.0.2.2，真机必须填电脑的局域网 IP。
     * 输入过的值用 {@link NetConfig} 记住，下次进来还是上次填的。
     */
    private void showBattleDialog() {
        float density = getResources().getDisplayMetrics().density;
        int pad = (int) (density * 20);

        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(pad, pad / 2, pad, 0);

        TextView hint = new TextView(this);
        hint.setText(R.string.battle_server_hint);
        hint.setTextSize(12f);
        container.addView(hint);

        final EditText etHost = new EditText(this);
        etHost.setHint(R.string.battle_host_label);
        etHost.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        etHost.setSingleLine(true);
        etHost.setText(NetConfig.getBattleHost(this));
        etHost.setSelection(etHost.getText().length());
        container.addView(etHost);

        final EditText etPort = new EditText(this);
        etPort.setHint(R.string.battle_port_label);
        etPort.setInputType(InputType.TYPE_CLASS_NUMBER);
        etPort.setSingleLine(true);
        etPort.setText(String.valueOf(NetConfig.getBattlePort(this)));
        etPort.setSelection(etPort.getText().length());
        container.addView(etPort);

        new AlertDialog.Builder(this)
                .setTitle(R.string.battle_server_title)
                .setView(container)
                .setPositiveButton(R.string.rank_dialog_ok, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        String host = etHost.getText().toString().trim();
                        if (host.isEmpty()) {
                            host = NetConfig.DEFAULT_BATTLE_HOST;
                        }
                        int port = NetConfig.DEFAULT_BATTLE_PORT;
                        try {
                            String portText = etPort.getText().toString().trim();
                            if (!portText.isEmpty()) {
                                port = Integer.parseInt(portText);
                            }
                        } catch (NumberFormatException e) {
                            port = NetConfig.DEFAULT_BATTLE_PORT;
                        }
                        NetConfig.saveBattle(MainActivity.this, host, port);
                        startOnlineGame(host, port);
                    }
                })
                .setNegativeButton(R.string.rank_dialog_cancel, null)
                .show();
    }

    /** 带服务器地址启动联机对战（难度固定普通，联机模式下比的是双方分数）。 */
    private void startOnlineGame(String host, int port) {
        Intent intent = new Intent(this, GameActivity.class);
        intent.putExtra(EXTRA_DIFFICULTY, DIFFICULTY_NORMAL);
        intent.putExtra(GameActivity.EXTRA_ONLINE, true);
        intent.putExtra(GameActivity.EXTRA_SERVER_HOST, host);
        intent.putExtra(GameActivity.EXTRA_SERVER_PORT, port);
        startActivity(intent);
    }
}
