package edu.hitsz;

import android.os.Bundle;
import android.view.View;
import android.widget.ListView;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import java.util.List;

import edu.hitsz.dao.ScoreDao;
import edu.hitsz.dao.ScoreDaoFactory;
import edu.hitsz.entity.ScoreRecord;
import edu.hitsz.ui.RankAdapter;

/**
 * 排行榜页面（实验四）：ListView + 自定义 BaseAdapter 展示，支持按难度筛选、逐行删除。
 *
 * 数据来自 ScoreDao 接口，这里不知道背后是文件还是 SQLite——
 * 换存储实现只改 ScoreDaoFactory 里的一行。
 */
public class RankActivity extends AppCompatActivity implements RankAdapter.OnDataChangedListener {

    /** 筛选条件：null 表示全部难度 */
    private static final String[] DIFFICULTIES = {null, "easy", "normal", "hard"};

    private ScoreDao dao;
    private RankAdapter adapter;
    private ListView lvRank;
    private TextView tvEmpty;
    private TextView[] chips;
    private int selectedIndex = 0;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        WindowInsetsControllerCompat controller =
                WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
        controller.hide(WindowInsetsCompat.Type.systemBars());
        controller.setSystemBarsBehavior(
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);

        setContentView(R.layout.activity_rank);

        dao = ScoreDaoFactory.getDao(this);

        lvRank = findViewById(R.id.lv_rank);
        tvEmpty = findViewById(R.id.tvEmpty);

        chips = new TextView[]{
                findViewById(R.id.chipAll),
                findViewById(R.id.chipEasy),
                findViewById(R.id.chipNormal),
                findViewById(R.id.chipHard)
        };

        adapter = new RankAdapter(this, dao, this);
        lvRank.setAdapter(adapter);

        for (int i = 0; i < chips.length; i++) {
            final int index = i;
            chips[i].setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    selectChip(index);
                }
            });
        }

        findViewById(R.id.btnBack).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });

        selectChip(0);
    }

    /** 切到某个筛选条件并重新查数据 */
    private void selectChip(int index) {
        selectedIndex = index;
        for (int i = 0; i < chips.length; i++) {
            boolean on = (i == index);
            chips[i].setBackgroundResource(on ? R.drawable.bg_chip_on : R.drawable.bg_chip_off);
            chips[i].setTextColor(on ? 0xFFCFEFFF : 0xFF7E9CB6);
            chips[i].getPaint().setFakeBoldText(on);
            chips[i].invalidate();
        }
        List<ScoreRecord> list = dao.getAllRecords(DIFFICULTIES[index]);
        adapter.setRecords(list);
    }

    /** Adapter 删完数据后回调，用于切换空态提示 */
    @Override
    public void onDataChanged(int count) {
        tvEmpty.setVisibility(count == 0 ? View.VISIBLE : View.GONE);
    }

    /** 从别的页面回来时重新读一次（例如又打了一局） */
    @Override
    protected void onResume() {
        super.onResume();
        if (dao != null) {
            adapter.setRecords(dao.getAllRecords(DIFFICULTIES[selectedIndex]));
        }
    }
}
