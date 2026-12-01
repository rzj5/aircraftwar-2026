package edu.hitsz.aircraftwar.net;

import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

/**
 * TCP 联机对战客户端（实验五 PPT 第 10 / 13 / 15 页）。
 * <p>
 * 三条硬约束的落地方式：
 * <ol>
 *   <li><b>主线程不联网</b>：{@link #connect(String, int, Listener)} 内部 {@code new Thread(...)}，
 *       建连与 {@code readLine()} 全在子线程；</li>
 *   <li><b>子线程不碰 UI</b>：每收到一帧报文都用 {@link Handler}({@code Looper.getMainLooper()})
 *       切回主线程再回调 {@link Listener}，调用方可以直接改控件；</li>
 *   <li><b>换行分帧</b>：发端 {@code PrintWriter.println}（末尾自动 \n），收端 {@code BufferedReader.readLine()}。</li>
 * </ol>
 * 报文格式与服务端 {@code server/src/main/java/BattleServer.java} 完全一致：
 * <pre>
 * 客户端 → 服务端：{"type":"SCORE","score":350} / {"type":"DEAD","score":1200} / {"type":"QUIT"}
 * 服务端 → 客户端：{"type":"START","player":1} / {"type":"SCORE","score":350}
 *                  {"type":"GAMEOVER","scores":[1200,900],"winner":1}
 *                  {"type":"ROOM_FULL"} / {"type":"OPPONENT_LEFT"} / {"type":"SERVER_STOP"}
 * </pre>
 */
public class BattleClient {

    private static final String TAG = "BattleClient";

    /** 建连超时：真机连不上的时候不要让用户干等。 */
    private static final int CONNECT_TIMEOUT_MS = 8000;

    /** 服务端 → 客户端的所有事件；回调一律在主线程执行。 */
    public interface Listener {
        /** TCP 建连成功（此时还没开局，等对手）。 */
        void onConnected();

        /** 两人到齐，开局；player 为 1 或 2。 */
        void onStart(int player);

        /** 对手分数变化。 */
        void onOpponentScore(int score);

        /** 双方都阵亡，结算；scores[0]=玩家1、scores[1]=玩家2，winner 为 1/2，同分 0。 */
        void onGameOver(int[] scores, int winner);

        /** 对手掉线 / QUIT。 */
        void onOpponentLeft();

        /** 房间已满（第三人）。 */
        void onRoomFull();

        /** 服务端关闭。 */
        void onServerStop();

        /** 连接失败 / 连接断开，message 是给人看的原因。 */
        void onError(String message);

        /** 连接已关闭（本地主动关闭或对端断开）。 */
        void onClosed();
    }

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final Object writeLock = new Object();

    private volatile Listener listener;
    private volatile Socket socket;
    private volatile PrintWriter out;
    private volatile BufferedReader in;

    /** 本地主动关闭标志：避免关闭后再回调 onError 打扰界面。 */
    private volatile boolean closed = false;
    private volatile boolean connected = false;
    private volatile boolean closeNotified = false;

    private Thread worker;

    // ==================== 对外 API ====================

    /** 异步建连；所有回调在主线程。重复调用会先关掉旧连接。 */
    public void connect(final String host, final int port, Listener callback) {
        this.listener = callback;
        this.closed = false;
        this.connected = false;
        this.closeNotified = false;
        closeSocketQuietly();

        worker = new Thread(new Runnable() {
            @Override
            public void run() {
                doConnect(host, port);
            }
        }, "battle-client");
        worker.setDaemon(true);
        worker.start();
    }

    /** 分数变化：发一行 SCORE 报文（服务端会转发给对手）。 */
    public void sendScore(int score) {
        send("{\"type\":\"SCORE\",\"score\":" + score + "}");
    }

    /** 我方阵亡：发一行 DEAD 报文，带最终分；两人都 DEAD 时服务端结算。 */
    public void sendDead(int score) {
        send("{\"type\":\"DEAD\",\"score\":" + score + "}");
    }

    /** 主动退出对战。 */
    public void sendQuit() {
        send("{\"type\":\"QUIT\"}");
    }

    /** 是否已建立连接。 */
    public boolean isConnected() {
        return connected;
    }

    /** 关闭连接（客户端/服务端任一方都可发起，实验五 PPT 第 14 页③）。 */
    public void close() {
        if (!closed) {
            closed = true;
            closeSocketQuietly();
            connected = false;
            notifyClosed();
        }
    }

    // ==================== 内部实现 ====================

    private void doConnect(String host, int port) {
        try {
            Log.i(TAG, "开始连接 " + host + ":" + port);
            Socket s = new Socket();
            s.connect(new InetSocketAddress(host, port), CONNECT_TIMEOUT_MS);
            s.setTcpNoDelay(true);
            socket = s;
            out = new PrintWriter(new OutputStreamWriter(s.getOutputStream(), StandardCharsets.UTF_8), true);
            in = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
            connected = true;
            Log.i(TAG, "连接成功 " + host + ":" + port);

            final Listener l = listener;
            if (l != null) {
                mainHandler.post(new Runnable() {
                    @Override
                    public void run() {
                        if (!closed) {
                            l.onConnected();
                        }
                    }
                });
            }

            readLoop();
        } catch (Exception e) {
            Log.e(TAG, "连接/接收异常：" + e, e);
            if (!closed) {
                notifyError(describe(e, host, port));
            }
        } finally {
            connected = false;
            closeSocketQuietly();
            notifyClosed();
        }
    }

    /** 阻塞读：一行就是一帧报文（换行分帧）。 */
    private void readLoop() throws Exception {
        BufferedReader reader = in;
        if (reader == null) {
            return;
        }
        String line;
        while (!closed && (line = reader.readLine()) != null) {
            line = line.trim();
            if (line.isEmpty()) {
                continue;
            }
            Log.d(TAG, "← " + line);
            dispatch(line);
        }
        Log.i(TAG, "读循环结束（对端关闭或本地 close）");
        if (!closed) {
            notifyError("连接已被服务器断开");
        }
    }

    /** 解析一帧 JSON 并切回主线程回调。 */
    private void dispatch(String line) {
        final Listener l = listener;
        if (l == null) {
            return;
        }
        String type;
        JsonObject obj;
        try {
            obj = JsonParser.parseString(line).getAsJsonObject();
            type = obj.has("type") ? obj.get("type").getAsString() : "";
        } catch (Exception e) {
            Log.w(TAG, "无法解析的报文，忽略：" + line, e);
            return;
        }

        switch (type) {
            case "START": {
                final int player = obj.has("player") ? obj.get("player").getAsInt() : 0;
                mainHandler.post(new Runnable() {
                    @Override
                    public void run() {
                        l.onStart(player);
                    }
                });
                break;
            }
            case "SCORE": {
                final int score = obj.has("score") ? obj.get("score").getAsInt() : 0;
                mainHandler.post(new Runnable() {
                    @Override
                    public void run() {
                        l.onOpponentScore(score);
                    }
                });
                break;
            }
            case "GAMEOVER": {
                final int[] scores = new int[]{0, 0};
                JsonArray array = obj.has("scores") && obj.get("scores").isJsonArray()
                        ? obj.getAsJsonArray("scores") : null;
                if (array != null) {
                    for (int i = 0; i < array.size() && i < scores.length; i++) {
                        scores[i] = array.get(i).getAsInt();
                    }
                }
                final int winner = obj.has("winner") ? obj.get("winner").getAsInt() : -1;
                mainHandler.post(new Runnable() {
                    @Override
                    public void run() {
                        l.onGameOver(scores, winner);
                    }
                });
                break;
            }
            case "ROOM_FULL":
                mainHandler.post(new Runnable() {
                    @Override
                    public void run() {
                        l.onRoomFull();
                    }
                });
                break;
            case "OPPONENT_LEFT":
                mainHandler.post(new Runnable() {
                    @Override
                    public void run() {
                        l.onOpponentLeft();
                    }
                });
                break;
            case "SERVER_STOP":
                mainHandler.post(new Runnable() {
                    @Override
                    public void run() {
                        l.onServerStop();
                    }
                });
                break;
            default:
                Log.i(TAG, "未知报文类型，忽略：" + line);
                break;
        }
    }

    /** 线程安全地发一帧（println 自带换行，就是帧边界）。 */
    private void send(String frame) {
        PrintWriter writer = out;
        if (writer == null || closed) {
            Log.w(TAG, "连接未就绪，丢弃报文：" + frame);
            return;
        }
        try {
            synchronized (writeLock) {
                writer.println(frame);
                writer.flush();
            }
            Log.d(TAG, "→ " + frame);
        } catch (Exception e) {
            Log.e(TAG, "发送失败：" + frame, e);
            notifyError("发送失败：" + e.getMessage());
        }
    }

    private void notifyError(final String message) {
        final Listener l = listener;
        if (l == null) {
            return;
        }
        mainHandler.post(new Runnable() {
            @Override
            public void run() {
                l.onError(message);
            }
        });
    }

    private void notifyClosed() {
        final Listener l = listener;
        if (l == null || closeNotified) {
            return;
        }
        closeNotified = true;
        mainHandler.post(new Runnable() {
            @Override
            public void run() {
                l.onClosed();
            }
        });
    }

    private void closeSocketQuietly() {
        PrintWriter writer = out;
        if (writer != null) {
            try {
                writer.flush();
            } catch (Exception ignored) {
                // 关闭阶段的异常没有处理价值
            }
        }
        Socket s = socket;
        socket = null;
        out = null;
        in = null;
        if (s != null) {
            try {
                s.close();
            } catch (Exception ignored) {
                // 同上
            }
        }
    }

    /** 把异常翻译成用户能看懂的一句话（真机连不上时最常见的是 UnknownHost / 超时 / 拒绝）。 */
    private String describe(Exception e, String host, int port) {
        String name = e.getClass().getSimpleName();
        String msg = e.getMessage() == null ? "" : e.getMessage();
        String target = host + ":" + port;
        if (name.contains("UnknownHost")) {
            return "找不到服务器 " + target + "（检查 IP 是否写对、手机是否和电脑在同一 WiFi）";
        }
        if (name.contains("Timeout")) {
            return "连接 " + target + " 超时（检查服务端是否已启动、电脑防火墙是否放行 " + port + " 端口）";
        }
        if (name.contains("ConnectException")) {
            return "无法连接 " + target + "（服务端未启动或端口不对）";
        }
        if (name.contains("SocketException") || name.contains("NetworkOnMainThread")) {
            return "网络连接中断 " + target + "：" + msg;
        }
        return "连接 " + target + " 失败：" + name + (msg.isEmpty() ? "" : "（" + msg + "）");
    }
}
