package edu.hitsz.ui;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

import edu.hitsz.R;
import edu.hitsz.dao.ScoreDao;
import edu.hitsz.entity.ScoreRecord;

/**
 * 排行榜适配器（对应实验四的 ListView + 自定义 BaseAdapter）。
 *
 * 职责就是把「数据源」映射成「行视图」：
 *  - getCount/getItem/getItemId 三个必须重写；
 *  - getView 是核心：创建/复用行视图（ViewHolder 缓存控件），绑定数据，绑定删除事件；
 *  - 数据变化后调 notifyDataSetChanged() 让 ListView 重新刷新。
 */
public class RankAdapter extends BaseAdapter {

    /** 列表数据被删到空时通知页面显示空态 */
    public interface OnDataChangedListener {
        void onDataChanged(int count);
    }

    private final Context context;
    private final ScoreDao dao;
    private final List<ScoreRecord> records = new ArrayList<>();
    private final OnDataChangedListener listener;

    public RankAdapter(Context context, ScoreDao dao, OnDataChangedListener listener) {
        this.context = context;
        this.dao = dao;
        this.listener = listener;
    }

    /** 换一批数据（切换难度筛选时用） */
    public void setRecords(List<ScoreRecord> newRecords) {
        records.clear();
        if (newRecords != null) {
            records.addAll(newRecords);
        }
        notifyDataSetChanged();
        if (listener != null) {
            listener.onDataChanged(records.size());
        }
    }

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
        return records.get(position).getId();
    }

    @Override
    public View getView(int position, View convertView, ViewGroup parent) {
        ViewHolder holder;
        if (convertView == null) {
            // 首次创建：加载行布局，缓存行内控件，避免每次都 findViewById
            convertView = LayoutInflater.from(context).inflate(R.layout.item_rank, parent, false);
            holder = new ViewHolder();
            holder.tvRank = convertView.findViewById(R.id.tv_rank);
            holder.tvName = convertView.findViewById(R.id.tv_name);
            holder.tvTime = convertView.findViewById(R.id.tv_time);
            holder.tvDifficulty = convertView.findViewById(R.id.tv_difficulty);
            holder.tvScore = convertView.findViewById(R.id.tv_score);
            holder.btnDelete = convertView.findViewById(R.id.btn_delete);
            convertView.setTag(holder);
        } else {
            // 复用：直接取出缓存的控件
            holder = (ViewHolder) convertView.getTag();
        }

        // 绑定数据
        final ScoreRecord record = records.get(position);
        int rank = position + 1;
        holder.tvRank.setText(String.valueOf(rank));
        holder.tvRank.setBackgroundResource(badgeRes(rank));
        holder.tvName.setText(record.getUserName());
        holder.tvTime.setText(record.getTime());
        holder.tvDifficulty.setText(record.getDifficultyLabel());
        holder.tvScore.setText(String.valueOf(record.getScore()));

        // 绑定控件事件：删除后同步数据源并刷新列表
        holder.btnDelete.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                int pos = records.indexOf(record);
                if (pos < 0) {
                    return;
                }
                dao.deleteRecord(record.getId());
                records.remove(pos);
                notifyDataSetChanged();
                if (listener != null) {
                    listener.onDataChanged(records.size());
                }
            }
        });

        return convertView;
    }

    /** 前三名用金银铜，其余用暗色 */
    private int badgeRes(int rank) {
        switch (rank) {
            case 1:
                return R.drawable.bg_badge_gold;
            case 2:
                return R.drawable.bg_badge_silver;
            case 3:
                return R.drawable.bg_badge_bronze;
            default:
                return R.drawable.bg_badge_normal;
        }
    }

    /** 行内控件缓存，避免反复 findViewById */
    static class ViewHolder {
        TextView tvRank;
        TextView tvName;
        TextView tvTime;
        TextView tvDifficulty;
        TextView tvScore;
        TextView btnDelete;
    }
}
