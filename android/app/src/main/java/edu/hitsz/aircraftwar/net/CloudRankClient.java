package edu.hitsz.aircraftwar.net;

import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.reflect.TypeToken;

import java.io.IOException;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.TimeUnit;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * 云排行榜 HTTP 客户端（实验五 PPT 第 16~18 页）。
 * <p>
 * 两个接口，与服务端 {@code server/src/main/java/RankHttpServer.java} 一致：
 * <ul>
 *   <li>{@code POST /api/ranks} 请求体 {@code {"name":"胡欢欢","score":980}} —— 上传成绩；</li>
 *   <li>{@code GET  /api/ranks} 响应 {@code [{"name":"胡欢欢","score":980}]} —— 拉取榜单（服务端已按分降序）。</li>
 * </ul>
 * 三个必守规则的落地：
 * <ol>
 *   <li>联网放子线程：用 {@code enqueue()}（OkHttp 自带线程池），不用 {@code execute()}；</li>
 *   <li>回调切主线程：{@code onResponse}/{@code onFailure} 都在子线程，统一
 *       {@link Handler}({@code Looper.getMainLooper()}) 转发后才回调业务层；</li>
 *   <li>地址不写死：{@code baseUrl} 由调用方传入（{@link NetConfig} 里可改）。</li>
 * </ol>
 */
public final class CloudRankClient {

    private static final String TAG = "CloudRankClient";

    private static final MediaType JSON_MEDIA = MediaType.parse("application/json; charset=utf-8");

    /** 路径：与服务端路由 {@code /api/ranks} 对齐。 */
    private static final String PATH_RANKS = "/api/ranks";

    /** 全局复用一个 OkHttpClient（PPT 第 16 页第 1 步）。 */
    private static volatile OkHttpClient client;

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final Gson gson = new Gson();

    /** 榜单条目：与服务端返回的 JSON 字段一一对应。 */
    public static class RankEntry {
        public String name;
        public int score;

        public RankEntry() {
        }

        public RankEntry(String name, int score) {
            this.name = name;
            this.score = score;
        }
    }

    /** 异步结果回调，一律在主线程执行。 */
    public interface ResultCallback<T> {
        void onSuccess(T data);

        void onFailure(String message);
    }

    private static OkHttpClient client() {
        OkHttpClient c = client;
        if (c == null) {
            synchronized (CloudRankClient.class) {
                c = client;
                if (c == null) {
                    c = new OkHttpClient.Builder()
                            .connectTimeout(8, TimeUnit.SECONDS)
                            .readTimeout(8, TimeUnit.SECONDS)
                            .writeTimeout(8, TimeUnit.SECONDS)
                            .build();
                    client = c;
                }
            }
        }
        return c;
    }

    /** 把 baseUrl 规范成不带结尾斜杠的形式，再拼路径。 */
    public static String buildUrl(String baseUrl) {
        String base = baseUrl == null ? "" : baseUrl.trim();
        if (base.isEmpty()) {
            base = NetConfig.DEFAULT_CLOUD_BASE;
        }
        if (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        if (!base.startsWith("http://") && !base.startsWith("https://")) {
            base = "http://" + base;
        }
        return base + PATH_RANKS;
    }

    // ==================== GET：拉取榜单 ====================

    public void fetchRanks(String baseUrl, final ResultCallback<List<RankEntry>> callback) {
        final String url = buildUrl(baseUrl);
        Log.i(TAG, "GET " + url);
        Request request = new Request.Builder().url(url).get().build();

        client().newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, IOException e) {
                Log.e(TAG, "GET 失败：" + e, e);
                postFailure(callback, describe(e, url));
            }

            @Override
            public void onResponse(Call call, Response response) {
                try (ResponseBody body = response.body()) {
                    String text = body == null ? "" : body.string();
                    Log.d(TAG, "GET 响应 " + response.code() + "：" + text);
                    if (!response.isSuccessful()) {
                        postFailure(callback, "服务器返回 HTTP " + response.code() + "：" + brief(text));
                        return;
                    }
                    Type type = new TypeToken<List<RankEntry>>() {
                    }.getType();
                    List<RankEntry> list = gson.fromJson(text, type);
                    final List<RankEntry> result = list == null
                            ? new ArrayList<RankEntry>() : new ArrayList<>(list);
                    // 服务端已按分数降序返回；这里再兜一次，避免服务端实现差异导致榜单乱序
                    Collections.sort(result, (a, b) -> Integer.compare(b.score, a.score));
                    postSuccess(callback, result);
                } catch (Exception e) {
                    Log.e(TAG, "解析榜单失败", e);
                    postFailure(callback, "解析榜单失败：" + e.getMessage());
                }
            }
        });
    }

    // ==================== POST：上传成绩 ====================

    public void uploadScore(String baseUrl, String name, int score,
                            final ResultCallback<RankEntry> callback) {
        final String url = buildUrl(baseUrl);
        String playerName = (name == null || name.trim().isEmpty()) ? "匿名玩家" : name.trim();
        JsonObject json = new JsonObject();
        json.addProperty("name", playerName);
        json.addProperty("score", score);

        RequestBody body = RequestBody.create(gson.toJson(json), JSON_MEDIA);
        Request request = new Request.Builder().url(url).post(body).build();
        Log.i(TAG, "POST " + url + " " + gson.toJson(json));

        client().newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, IOException e) {
                Log.e(TAG, "POST 失败：" + e, e);
                postFailure(callback, describe(e, url));
            }

            @Override
            public void onResponse(Call call, Response response) {
                try (ResponseBody responseBody = response.body()) {
                    String text = responseBody == null ? "" : responseBody.string();
                    Log.d(TAG, "POST 响应 " + response.code() + "：" + text);
                    if (!response.isSuccessful()) {
                        postFailure(callback, "上传失败 HTTP " + response.code() + "：" + brief(text));
                        return;
                    }
                    postSuccess(callback, new RankEntry(playerName, score));
                } catch (Exception e) {
                    Log.e(TAG, "解析上传响应失败", e);
                    postFailure(callback, "解析响应失败：" + e.getMessage());
                }
            }
        });
    }

    // ==================== 主线程转发 ====================

    private <T> void postSuccess(final ResultCallback<T> callback, final T data) {
        if (callback == null) {
            return;
        }
        mainHandler.post(new Runnable() {
            @Override
            public void run() {
                callback.onSuccess(data);
            }
        });
    }

    private <T> void postFailure(final ResultCallback<T> callback, final String message) {
        if (callback == null) {
            return;
        }
        mainHandler.post(new Runnable() {
            @Override
            public void run() {
                callback.onFailure(message);
            }
        });
    }

    private static String brief(String text) {
        if (text == null) {
            return "";
        }
        String t = text.trim();
        return t.length() > 120 ? t.substring(0, 120) + "…" : t;
    }

    /** 把网络异常翻译成用户能看懂的原因（真机上最常见：IP 错、服务端没开、防火墙）。 */
    private static String describe(IOException e, String url) {
        String name = e.getClass().getSimpleName();
        String msg = e.getMessage() == null ? "" : e.getMessage();
        if (name.contains("UnknownHost")) {
            return "找不到主机（检查地址是否写对、手机与电脑是否同一 WiFi）：" + url;
        }
        if (name.contains("Timeout") || name.contains("SocketTimeout")) {
            return "连接超时（检查服务端是否已启动、电脑防火墙是否放行 8080）：" + url;
        }
        if (name.contains("ConnectException")) {
            return "无法连接服务器（服务端未启动或地址/端口不对）：" + url;
        }
        return "网络错误：" + (msg.isEmpty() ? name : msg);
    }
}
