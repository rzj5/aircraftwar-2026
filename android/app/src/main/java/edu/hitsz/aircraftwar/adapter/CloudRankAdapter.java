package edu.hitsz.aircraftwar.adapter;

import android.content.Context;
import android.graphics.Color;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.TextView;

import java.util.List;
import java.util.Locale;

import edu.hitsz.aircraftwar.R;
import edu.hitsz.aircraftwar.net.CloudRankClient;

/**
 * 云排行榜适配器（实验五 PPT 第 17 页「Gson 解析 → 刷列表」）。
 * <p>
 * 复用实验四的单行布局 {@code item_rank.xml}，同样是 {@link BaseAdapter} + {@link ViewHolder}；
 * 区别是云榜单的条目来自 HTTP 接口，没有本地数据库主键，因此<b>不显示删除按钮</b>，
 * 时间列改为显示数据来源提示（云端）。
 */
public class CloudRankAdapter extends BaseAdapter {

    private static final int COLOR_CHAMPION_BG = 0x33FFC857;
    private static final int COLOR_CHAMPION_TEXT = Color.parseColor("#FFFFC857");
    private static final int COLOR_NORMAL_RANK_TEXT = Color.parseColor("#FF9FB3C8");

    private final List<CloudRankClient.RankEntry> entries;
    private final LayoutInflater inflater;

    public CloudRankAdapter(Context context, List<CloudRankClient.RankEntry> entries) {
        this.entries = entries;
        this.inflater = LayoutInflater.from(context);
    }

    /** 用最新榜单整体替换数据源并刷新。 */
    public void replaceAll(List<CloudRankClient.RankEntry> newEntries) {
        entries.clear();
        if (newEntries != null) {
            entries.addAll(newEntries);
        }
        notifyDataSetChanged();
    }

    @Override
    public int getCount() {
        return entries.size();
    }

    @Override
    public CloudRankClient.RankEntry getItem(int position) {
        return entries.get(position);
    }

    @Override
    public long getItemId(int position) {
        return position;
    }

    @Override
    public View getView(int position, View convertView, ViewGroup parent) {
        ViewHolder holder;
        if (convertView == null) {
            convertView = inflater.inflate(R.layout.item_rank, parent, false);
            holder = new ViewHolder();
            holder.tvRank = convertView.findViewById(R.id.tv_rank);
            holder.tvName = convertView.findViewById(R.id.tv_name);
            holder.tvScore = convertView.findViewById(R.id.tv_score);
            holder.tvTime = convertView.findViewById(R.id.tv_time);
            // 云端榜单不允许在这里删记录：隐藏行末删除按钮
            View btnDelete = convertView.findViewById(R.id.btn_delete);
            if (btnDelete != null) {
                btnDelete.setVisibility(View.GONE);
            }
            convertView.setTag(holder);
        } else {
            holder = (ViewHolder) convertView.getTag();
        }

        CloudRankClient.RankEntry entry = entries.get(position);
        String name = entry == null || entry.name == null ? "匿名玩家" : entry.name;
        int score = entry == null ? 0 : entry.score;

        holder.tvRank.setText(String.valueOf(position + 1));
        holder.tvName.setText(name);
        holder.tvScore.setText(String.format(Locale.CHINA, "%d", score));
        holder.tvTime.setText(R.string.cloud_rank_source);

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
        return convertView;
    }

    /** 行控件缓存，避免重复 findViewById。 */
    private static class ViewHolder {
        TextView tvRank;
        TextView tvName;
        TextView tvScore;
        TextView tvTime;
    }
}
