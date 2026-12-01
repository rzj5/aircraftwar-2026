package edu.hitsz.aircraftwar;

import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import java.util.Date;
import java.util.List;

import edu.hitsz.aircraftwar.adapter.RankAdapter;
import edu.hitsz.aircraftwar.dao.ScoreDao;
import edu.hitsz.aircraftwar.dao.ScoreDaoImpl;
import edu.hitsz.aircraftwar.entity.ScoreRecord;

/**
 * 排行榜页面（实验4）。
 * <p>
 * 结构：ListView + 自定义 BaseAdapter（{@link RankAdapter}）。
 * 数据源：{@link ScoreDao} 接口，实现类 {@link ScoreDaoImpl} 已改为 SQLite 存储，
 * 因此本 Activity 与 Adapter 的代码不需要感知底层是文件还是数据库（PPT 第 14 页）。
 */
public class RankActivity extends AppCompatActivity {

    private String difficulty;
    private ScoreDao scoreDao;
    private List<ScoreRecord> records;
    private RankAdapter adapter;
    private ListView lvRank;
    private TextView tvEmpty;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_rank);

        difficulty = getIntent().getStringExtra(MainActivity.EXTRA_DIFFICULTY);
        if (difficulty == null) {
            difficulty = MainActivity.DIFFICULTY_NORMAL;
        }

        TextView title = findViewById(R.id.rank_title);
        title.setText(getString(R.string.rank_title_with_difficulty, difficultyName(difficulty)));

        // 1. 找到布局中的 ListView
        lvRank = findViewById(R.id.lv_rank);
        tvEmpty = findViewById(R.id.tv_empty);

        // 2. 初始化数据源（DAO 内部已是 SQLite）
        scoreDao = new ScoreDaoImpl(this, difficulty);
        records = scoreDao.getAllRecords();

        // 3. 创建 Adapter 实例，绑定数据源
        adapter = new RankAdapter(this, records, scoreDao, difficulty);
        adapter.setOnDataChangedListener(this::updateEmptyView);

        // 4. 将 Adapter 绑定到 ListView
        lvRank.setAdapter(adapter);
        updateEmptyView(records.size());

        Button addButton = findViewById(R.id.button_add);
        addButton.setOnClickListener(v -> showAddDialog());

        Button back = findViewById(R.id.button_back);
        back.setOnClickListener(v -> finish());
    }

    @Override
    protected void onResume() {
        super.onResume();
        // 从游戏返回时刷新榜单，保证刚打完的分数能立刻看到
        reloadRecords();
    }

    /** 重新从数据库拉取榜单并刷新列表。 */
    private void reloadRecords() {
        if (scoreDao == null || adapter == null) {
            return;
        }
        List<ScoreRecord> latest = scoreDao.getAllRecords();
        adapter.replaceAll(latest);
        updateEmptyView(latest.size());
    }

    /** 空榜单时显示提示文字，有数据时显示 ListView。 */
    private void updateEmptyView(int count) {
        if (tvEmpty == null || lvRank == null) {
            return;
        }
        boolean empty = count == 0;
        tvEmpty.setVisibility(empty ? View.VISIBLE : View.GONE);
        lvRank.setVisibility(empty ? View.GONE : View.VISIBLE);
    }

    /** 「＋ 添加记录」：AlertDialog 输入姓名与分数，插入后刷新列表。 */
    private void showAddDialog() {
        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (getResources().getDisplayMetrics().density * 20);
        container.setPadding(pad, pad / 2, pad, 0);

        final EditText etName = new EditText(this);
        etName.setHint(R.string.rank_dialog_name_hint);
        etName.setInputType(InputType.TYPE_CLASS_TEXT);
        etName.setSingleLine(true);
        container.addView(etName);

        final EditText etScore = new EditText(this);
        etScore.setHint(R.string.rank_dialog_score_hint);
        // 分数只允许输入数字（PPT 要求）
        etScore.setInputType(InputType.TYPE_CLASS_NUMBER);
        etScore.setSingleLine(true);
        container.addView(etScore);

        new AlertDialog.Builder(this)
                .setTitle(R.string.rank_add_record)
                .setView(container)
                .setPositiveButton(R.string.rank_dialog_ok, (dialog, which) -> {
                    String name = etName.getText().toString().trim();
                    String scoreText = etScore.getText().toString().trim();
                    if (name.isEmpty()) {
                        name = getString(R.string.rank_dialog_default_name);
                    }
                    int score = 0;
                    if (!scoreText.isEmpty()) {
                        try {
                            score = Integer.parseInt(scoreText);
                        } catch (NumberFormatException e) {
                            score = 0;
                        }
                    }
                    scoreDao.addRecord(new ScoreRecord(name, score, new Date(), difficulty));
                    reloadRecords();
                    Toast.makeText(this,
                            getString(R.string.rank_added_toast, name, score),
                            Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton(R.string.rank_dialog_cancel, null)
                .show();
    }

    /** 难度代号转中文名，用于标题显示。 */
    private String difficultyName(String difficulty) {
        if (MainActivity.DIFFICULTY_EASY.equals(difficulty)) {
            return getString(R.string.mode_easy);
        }
        if (MainActivity.DIFFICULTY_HARD.equals(difficulty)) {
            return getString(R.string.mode_hard);
        }
        return getString(R.string.mode_normal);
    }
}
