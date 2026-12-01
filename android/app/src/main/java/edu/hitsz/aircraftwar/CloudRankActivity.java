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

import java.util.ArrayList;
import java.util.List;

import edu.hitsz.aircraftwar.adapter.CloudRankAdapter;
import edu.hitsz.aircraftwar.net.CloudRankClient;
import edu.hitsz.aircraftwar.net.NetConfig;

/**
 * 云排行榜页面（实验五「其他网络功能」必做项：OkHttp 请求—响应）。
 * <p>
 * 流程（PPT 第 17 页）：构造 GET → {@code enqueue()} 异步 → 回调里 Gson 解析 →
 * 切主线程刷 ListView。上传成绩用同一路由的 POST 分支，页面上给一个「上传本机最高分」按钮演示。
 * <p>
 * 服务器地址可改：顶部显示当前地址，点「服务器设置」即可修改并持久化，
 * 换 WiFi / 换电脑 / 从模拟器换真机都不用重新打包。
 */
public class CloudRankActivity extends AppCompatActivity {

    private final CloudRankClient client = new CloudRankClient();
    private final List<CloudRankClient.RankEntry> entries = new ArrayList<>();

    private CloudRankAdapter adapter;
    private ListView listView;
    private TextView tvEmpty;
    private TextView tvStatus;
    private TextView tvServer;
    private Button refreshButton;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_cloud_rank);

        listView = findViewById(R.id.lv_cloud_rank);
        tvEmpty = findViewById(R.id.tv_cloud_empty);
        tvStatus = findViewById(R.id.tv_cloud_status);
        tvServer = findViewById(R.id.tv_cloud_server);
        refreshButton = findViewById(R.id.button_cloud_refresh);

        adapter = new CloudRankAdapter(this, entries);
        listView.setAdapter(adapter);

        updateServerLabel();
        updateEmptyView();

        refreshButton.setOnClickListener(v -> loadRanks());

        Button upload = findViewById(R.id.button_cloud_upload);
        upload.setOnClickListener(v -> showUploadDialog());

        Button serverButton = findViewById(R.id.button_cloud_server);
        serverButton.setOnClickListener(v -> showServerDialog());

        Button back = findViewById(R.id.button_cloud_back);
        back.setOnClickListener(v -> finish());
    }

    @Override
    protected void onResume() {
        super.onResume();
        updateServerLabel();
        // 进页面自动拉一次（enqueue 异步，不阻塞主线程）
        loadRanks();
    }

    private void updateServerLabel() {
        if (tvServer != null) {
            tvServer.setText(getString(R.string.cloud_server_current, NetConfig.getCloudBase(this)));
        }
    }

    /** GET /api/ranks：enqueue 异步 → 回调已切主线程 → 刷列表。 */
    private void loadRanks() {
        final String base = NetConfig.getCloudBase(this);
        setLoading(true);
        tvStatus.setText(R.string.cloud_loading);
        client.fetchRanks(base, new CloudRankClient.ResultCallback<List<CloudRankClient.RankEntry>>() {
            @Override
            public void onSuccess(List<CloudRankClient.RankEntry> data) {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                setLoading(false);
                adapter.replaceAll(data);
                updateEmptyView();
                tvStatus.setText(getString(R.string.cloud_loaded_count, data.size()));
            }

            @Override
            public void onFailure(String message) {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                setLoading(false);
                // 网络失败要有可见提示：状态栏文字 + Toast，内容带上实际尝试的地址与原因
                String text = getString(R.string.cloud_load_failed, message,
                        CloudRankClient.buildUrl(base));
                tvStatus.setText(text);
                updateEmptyView();
                Toast.makeText(CloudRankActivity.this, text, Toast.LENGTH_LONG).show();
            }
        });
    }

    /** POST /api/ranks：上传一条成绩后重新拉榜单。 */
    private void showUploadDialog() {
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
        etScore.setInputType(InputType.TYPE_CLASS_NUMBER);
        etScore.setSingleLine(true);
        container.addView(etScore);

        new AlertDialog.Builder(this)
                .setTitle(R.string.cloud_upload_title)
                .setView(container)
                .setPositiveButton(R.string.rank_dialog_ok, (dialog, which) -> {
                    String name = etName.getText().toString().trim();
                    String scoreText = etScore.getText().toString().trim();
                    int score = 0;
                    if (!scoreText.isEmpty()) {
                        try {
                            score = Integer.parseInt(scoreText);
                        } catch (NumberFormatException e) {
                            score = 0;
                        }
                    }
                    uploadScore(name, score);
                })
                .setNegativeButton(R.string.rank_dialog_cancel, null)
                .show();
    }

    private void uploadScore(String name, int score) {
        final String base = NetConfig.getCloudBase(this);
        tvStatus.setText(R.string.cloud_uploading);
        client.uploadScore(base, name, score,
                new CloudRankClient.ResultCallback<CloudRankClient.RankEntry>() {
                    @Override
                    public void onSuccess(CloudRankClient.RankEntry data) {
                        if (isFinishing() || isDestroyed()) {
                            return;
                        }
                        Toast.makeText(CloudRankActivity.this,
                                getString(R.string.cloud_upload_ok, data.name, data.score),
                                Toast.LENGTH_SHORT).show();
                        loadRanks();
                    }

                    @Override
                    public void onFailure(String message) {
                        if (isFinishing() || isDestroyed()) {
                            return;
                        }
                        String text = getString(R.string.cloud_upload_failed, message,
                                CloudRankClient.buildUrl(base));
                        tvStatus.setText(text);
                        Toast.makeText(CloudRankActivity.this, text, Toast.LENGTH_LONG).show();
                    }
                });
    }

    /** 服务器地址设置：默认值可编辑，并给出模拟器 / 真机的填写说明。 */
    private void showServerDialog() {
        final EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        input.setSingleLine(true);
        input.setText(NetConfig.getCloudBase(this));
        input.setSelection(input.getText().length());

        new AlertDialog.Builder(this)
                .setTitle(R.string.cloud_server_title)
                .setMessage(R.string.cloud_server_hint)
                .setView(input)
                .setPositiveButton(R.string.rank_dialog_ok, (dialog, which) -> {
                    String base = input.getText().toString().trim();
                    if (base.isEmpty()) {
                        base = NetConfig.DEFAULT_CLOUD_BASE;
                    }
                    NetConfig.saveCloudBase(this, base);
                    updateServerLabel();
                    loadRanks();
                })
                .setNegativeButton(R.string.rank_dialog_cancel, null)
                .show();
    }

    private void setLoading(boolean loading) {
        if (refreshButton != null) {
            refreshButton.setEnabled(!loading);
        }
    }

    private void updateEmptyView() {
        if (listView == null || tvEmpty == null) {
            return;
        }
        boolean empty = entries.isEmpty();
        listView.setVisibility(empty ? View.GONE : View.VISIBLE);
        tvEmpty.setVisibility(empty ? View.VISIBLE : View.GONE);
    }
}
