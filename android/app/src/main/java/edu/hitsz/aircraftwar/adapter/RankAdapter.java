package edu.hitsz.aircraftwar.adapter;

import android.content.Context;
import android.graphics.Color;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.ImageButton;
import android.widget.TextView;

import java.util.List;
import java.util.Locale;

import edu.hitsz.aircraftwar.R;
import edu.hitsz.aircraftwar.dao.ScoreDao;
import edu.hitsz.aircraftwar.entity.ScoreRecord;

/**
 * 排行榜自定义适配器（实验4 PPT 第 7~9 页）。
 * <p>
 * 继承 {@link BaseAdapter} 并重写 4 个抽象方法：
 * {@link #getView(int, View, ViewGroup)}、{@link #getCount()}、
 * {@link #getItem(int)}、{@link #getItemId(int)}。
 * <p>
 * 两个关键点：
 * <ul>
 *   <li>内部类 {@link ViewHolder} 缓存行控件，配合 convertView 复用，避免每次 getView 都 findViewById；</li>
 *   <li>删除按钮的点击事件<b>在 Adapter 内部直接绑定</b>——这正是 BaseAdapter 相对
 *       ArrayAdapter / SimpleAdapter 的价值（PPT 第 7 页）。</li>
 * </ul>
 */
public class RankAdapter extends BaseAdapter {

    /** 第一名高亮：背景色。 */
    private static final int COLOR_CHAMPION_BG = 0x33FFC857;
    /** 第一名高亮：名次与分数文字色。 */
    private static final int COLOR_CHAMPION_TEXT = Color.parseColor("#FFFFC857");
    /** 普通行名次文字色。 */
    private static final int COLOR_NORMAL_RANK_TEXT = Color.parseColor("#FF9FB3C8");

    private final Context context;
    private final List<ScoreRecord> records;
    private final ScoreDao scoreDao;
    private final String difficulty;
    private final LayoutInflater inflater;

    /** 数据变化回调：让 Activity 同步空列表提示等界面状态。 */
    public interface OnDataChangedListener {
        void onDataChanged(int count);
    }

    private OnDataChangedListener dataChangedListener;

    public RankAdapter(Context context, List<ScoreRecord> records,
                       ScoreDao scoreDao, String difficulty) {
        this.context = context;
        this.records = records;
        this.scoreDao = scoreDao;
        this.difficulty = difficulty;
        this.inflater = LayoutInflater.from(context);
    }

    public void setOnDataChangedListener(OnDataChangedListener listener) {
        this.dataChangedListener = listener;
    }

    /** 用最新数据整体替换数据源并刷新列表（添加记录 / 重新查询时用）。 */
    public void replaceAll(List<ScoreRecord> newRecords) {
        records.clear();
        records.addAll(newRecords);
        notifyDataSetChanged();
        if (dataChangedListener != null) {
            dataChangedListener.onDataChanged(records.size());
        }
    }

    // ==================== BaseAdapter 必须重写的 4 个方法 ====================

    @Override
    public int getCount() {
        return records.size();
    }

    @Override
    public ScoreRecord getItem(int position) {
        return records.get(position);
    }

    @Override
    public long getItemId(int position) {
        // 列表本身没有数据库主键，这里用位置作为行 ID
        return position;
    }

    @Override
    public View getView(int position, View convertView, ViewGroup parent) {
        ViewHolder holder;
        if (convertView == null) {
            // 没有可复用的行视图，就 inflate 一个单行布局
            convertView = inflater.inflate(R.layout.item_rank, parent, false);
            holder = new ViewHolder();
            holder.tvRank = convertView.findViewById(R.id.tv_rank);
            holder.tvName = convertView.findViewById(R.id.tv_name);
            holder.tvScore = convertView.findViewById(R.id.tv_score);
            holder.tvTime = convertView.findViewById(R.id.tv_time);
            holder.btnDelete = convertView.findViewById(R.id.btn_delete);
            // 把行控件缓存进 convertView，下次复用时直接取出
            convertView.setTag(holder);
        } else {
            holder = (ViewHolder) convertView.getTag();
        }

        final ScoreRecord record = records.get(position);
        final int currentPosition = position;

        // ---------- 绑定数据 ----------
        holder.tvRank.setText(String.valueOf(position + 1));
        holder.tvName.setText(record.getUserName());
        holder.tvScore.setText(String.format(Locale.CHINA, "%d", record.getScore()));
        holder.tvTime.setText(record.getFormattedTime());

        // ---------- 第一名高亮 ----------
        if (position == 0) {
            convertView.setBackgroundColor(COLOR_CHAMPION_BG);
            holder.tvRank.setTextColor(COLOR_CHAMPION_TEXT);
            holder.tvScore.setTextColor(COLOR_CHAMPION_TEXT);
            holder.tvName.setTextColor(Color.WHITE);
            holder.tvRank.setText("①");
        } else {
            convertView.setBackgroundColor(Color.TRANSPARENT);
            holder.tvRank.setTextColor(COLOR_NORMAL_RANK_TEXT);
            holder.tvScore.setTextColor(Color.parseColor("#FF6FD3FF"));
            holder.tvName.setTextColor(Color.WHITE);
        }

        // ---------- 绑定控件事件：删除按钮直接在 Adapter 内部绑 ----------
        holder.btnDelete.setOnClickListener(v -> deleteRecord(currentPosition));

        return convertView;
    }

    /**
     * 删除一条记录：先从数据源移除 → notifyDataSetChanged() 刷新视图 → 同步删除数据库记录。
     * （顺序与 PPT 第 4 页「点击行末删除按钮，同步移除数据源并刷新列表」一致）
     */
    private void deleteRecord(int position) {
        if (position < 0 || position >= records.size()) {
            return;
        }
        ScoreRecord removed = records.remove(position);
        notifyDataSetChanged();
        if (dataChangedListener != null) {
            dataChangedListener.onDataChanged(records.size());
        }
        // 数据库按名次删除（ScoreDao 接口签名未变），名次 = position + 1
        scoreDao.deleteRecord(position + 1);
        if (context != null) {
            android.widget.Toast.makeText(context,
                    "已删除：" + removed.getUserName(),
                    android.widget.Toast.LENGTH_SHORT).show();
        }
    }

    /** 行控件缓存，避免重复 findViewById（PPT 第 9 页）。 */
    private static class ViewHolder {
        TextView tvRank;
        TextView tvName;
        TextView tvScore;
        TextView tvTime;
        ImageButton btnDelete;
    }
}
