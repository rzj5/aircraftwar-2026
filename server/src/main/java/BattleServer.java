import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * TCP 联机对战服务端（端口 8888），对应实验五 PPT 第 5 / 10 / 15 页。
 *
 * <h3>协议：一行一帧 JSON</h3>
 * TCP 是字节流，没有消息边界，所以发端 {@code println}（末尾 \n）、收端 {@code readLine}，
 * 一行就是一个完整报文。
 *
 * <h3>客户端 → 服务端</h3>
 * <pre>
 * {"type":"SCORE","score":350}   得分变化
 * {"type":"DEAD","score":1200}   本局阵亡，附带最终分
 * {"type":"QUIT"}                主动退出
 * </pre>
 *
 * <h3>服务端 → 客户端</h3>
 * <pre>
 * {"type":"START","player":1}                              凑齐两人，开局（1 号 / 2 号各收一条）
 * {"type":"SCORE","score":350}                             转发对端的最新得分
 * {"type":"GAMEOVER","scores":[1200,900],"winner":1}       双方阵亡，结算（同分 winner=0）
 * {"type":"ROOM_FULL"}                                     房间已满（第三人）
 * {"type":"OPPONENT_LEFT"}                                 对端掉线（客户端可忽略）
 * </pre>
 *
 * <h3>三个职责</h3>
 * ① 配对开局 ② 消息转发 ③ 结算裁决。房间固定 1 个、2 个位置，先到先得。
 */
public final class BattleServer implements Runnable {

    /** 房间容量：双人对战。 */
    private static final int ROOM_CAPACITY = 2;

    private final int port;
    private final ServerSocket serverSocket;
    private final AtomicInteger connectionSeq = new AtomicInteger();

    /** 房间状态锁：配对、转发、结算都在它里面做，避免两个线程同时改分数。 */
    private final Object roomLock = new Object();

    /** 连接表（索引 0 = 玩家 1，索引 1 = 玩家 2），null 表示该位置空着。 */
    private final ClientHandler[] seats = new ClientHandler[ROOM_CAPACITY];

    /** 本轮得分，按座位号存。 */
    private final int[] scores = new int[ROOM_CAPACITY];

    /** 本轮是否已阵亡。 */
    private final boolean[] dead = new boolean[ROOM_CAPACITY];

    private volatile boolean running = true;

    public BattleServer(int port) throws IOException {
        this.port = port;
        this.serverSocket = new ServerSocket();
        this.serverSocket.setReuseAddress(true);
        this.serverSocket.bind(new InetSocketAddress(port), 50);
        ServerMain.log("[TCP] 监听 0.0.0.0:" + port + " 已就绪");
    }

    public int getPort() {
        return port;
    }

    /** accept 主循环：永不因单个客户端的异常而退出。 */
    @Override
    public void run() {
        while (running) {
            try {
                Socket socket = serverSocket.accept();
                int id = connectionSeq.incrementAndGet();
                ServerMain.log("[TCP] 新连接 #" + id + " 来自 " + socket.getRemoteSocketAddress());
                socket.setTcpNoDelay(true);
                ClientHandler handler = new ClientHandler(id, socket);
                if (trySeat(handler)) {
                    // 每个客户端一条独立线程：阻塞 readLine，读到一帧就转发/结算
                    Thread t = new Thread(handler, "client-" + id);
                    t.setDaemon(true);
                    t.start();
                } else {
                    // 房间已满：回一条 ROOM_FULL 后立刻关闭
                    handler.send("{\"type\":\"ROOM_FULL\"}");
                    ServerMain.log("[TCP] 房间已满，拒绝 #" + id + " 并关闭连接");
                    handler.closeQuietly();
                }
            } catch (IOException e) {
                if (!running) {
                    ServerMain.log("[TCP] ServerSocket 已关闭，accept 循环结束");
                    break;
                }
                // 单次 accept 失败（例如连接在握手时断掉）不致命，记一笔继续
                ServerMain.log("[TCP] accept 异常（继续监听）：" + e);
            } catch (RuntimeException e) {
                ServerMain.log("[TCP] accept 运行时异常（继续监听）：" + e);
            }
        }
        ServerMain.log("[TCP] accept 循环已停止");
    }

    /**
     * 把连接放进空座位；满了返回 false。
     * 两人到齐时广播 START。
     */
    private boolean trySeat(ClientHandler handler) {
        synchronized (roomLock) {
            int seat = -1;
            for (int i = 0; i < ROOM_CAPACITY; i++) {
                if (seats[i] == null) {
                    seat = i;
                    break;
                }
            }
            if (seat < 0) {
                return false;
            }
            seats[seat] = handler;
            handler.seat = seat;
            scores[seat] = 0;
            dead[seat] = false;
            ServerMain.log("[TCP] #" + handler.id + " 入座 玩家" + (seat + 1)
                    + "（当前 " + countSeated() + "/" + ROOM_CAPACITY + "）");

            if (countSeated() == ROOM_CAPACITY) {
                // 职责①：配对开局
                for (int i = 0; i < ROOM_CAPACITY; i++) {
                    seats[i].send("{\"type\":\"START\",\"player\":" + (i + 1) + "}");
                }
                ServerMain.log("[TCP] 双方到齐 → 广播 START（玩家1 / 玩家2）");
            }
            return true;
        }
    }

    /** 处理一帧报文；返回 false 表示连接应当关闭。 */
    private boolean onFrame(ClientHandler handler, String line) {
        String type = Json.str(line, "type");
        int score = Json.integer(line, "score", -1);

        if (type == null) {
            ServerMain.log("[TCP] #" + handler.id + " 报文缺 type，忽略：" + line);
            return true;
        }
        switch (type) {
            case "SCORE": {
                if (score < 0) {
                    // 缺 score 或不是数字：不转发，否则会把对手分数打成 0
                    ServerMain.log("[TCP] #" + handler.id + " SCORE 缺 score 或非法，忽略：" + line);
                    return true;
                }
                int value = score;
                synchronized (roomLock) {
                    if (handler.seat < 0 || seats[handler.seat] != handler) {
                        return true;
                    }
                    scores[handler.seat] = value;
                    ClientHandler rival = rivalOf(handler.seat);
                    ServerMain.log("[TCP] #" + handler.id + "（玩家" + (handler.seat + 1) + "）SCORE=" + value
                            + " → 转发给 " + (rival == null ? "（无对手，丢弃）" : "玩家" + (rival.seat + 1)));
                    if (rival != null) {
                        // 职责②：消息转发
                        rival.send("{\"type\":\"SCORE\",\"score\":" + value + "}");
                    }
                }
                return true;
            }
            case "DEAD": {
                synchronized (roomLock) {
                    if (handler.seat < 0 || seats[handler.seat] != handler) {
                        return true;
                    }
                    if (score >= 0) {
                        scores[handler.seat] = score;
                    }
                    dead[handler.seat] = true;
                    ServerMain.log("[TCP] #" + handler.id + "（玩家" + (handler.seat + 1) + "）DEAD，最终分="
                            + scores[handler.seat]);
                    if (dead[0] && dead[1]) {
                        settle();
                    } else {
                        ServerMain.log("[TCP] 等待另一位玩家阵亡 ...");
                    }
                }
                return true;
            }
            case "QUIT": {
                ServerMain.log("[TCP] #" + handler.id + " 主动 QUIT");
                return false;
            }
            default: {
                // 未知类型只记日志，不踢人（便于客户端灰度升级）
                ServerMain.log("[TCP] #" + handler.id + " 未知报文类型 " + type + "，忽略：" + line);
                return true;
            }
        }
    }

    /** 职责③：结算裁决。双方都 DEAD 时调用。 */
    private void settle() {
        int a = scores[0];
        int b = scores[1];
        int winner = a > b ? 1 : (b > a ? 2 : 0);
        String frame = "{\"type\":\"GAMEOVER\",\"scores\":[" + a + "," + b + "],\"winner\":" + winner + "}";
        for (int i = 0; i < ROOM_CAPACITY; i++) {
            if (seats[i] != null) {
                seats[i].send(frame);
            }
        }
        ServerMain.log("[TCP] 双方阵亡 → 广播 " + frame + "（同分 winner=0）");

        // 本轮结束，重置房间状态，两人不重连也能立刻再开一局
        for (int i = 0; i < ROOM_CAPACITY; i++) {
            scores[i] = 0;
            dead[i] = false;
        }
        ServerMain.log("[TCP] 本轮结束，房间状态已重置，可直接再战");
    }

    /** 连接断开：从连接表移除、关闭 Socket、通知对端。 */
    private void onDisconnect(ClientHandler handler) {
        synchronized (roomLock) {
            int seat = handler.seat;
            if (seat >= 0 && seats[seat] == handler) {
                seats[seat] = null;
                scores[seat] = 0;
                dead[seat] = false;
                ClientHandler rival = rivalOf(seat);
                ServerMain.log("[TCP] #" + handler.id + "（玩家" + (seat + 1) + "）断开，已从连接表移除"
                        + "（剩余 " + countSeated() + "/" + ROOM_CAPACITY + "）");
                if (rival != null) {
                    rival.send("{\"type\":\"OPPONENT_LEFT\"}");
                    ServerMain.log("[TCP] 已通知玩家" + (rival.seat + 1) + " 对端离开");
                }
            }
        }
        handler.closeQuietly();
    }

    private ClientHandler rivalOf(int seat) {
        for (int i = 0; i < ROOM_CAPACITY; i++) {
            if (i != seat && seats[i] != null) {
                return seats[i];
            }
        }
        return null;
    }

    private int countSeated() {
        int n = 0;
        for (ClientHandler c : seats) {
            if (c != null) {
                n++;
            }
        }
        return n;
    }

    /** 关闭监听与所有连接（Ctrl+C 走这里）。 */
    public void stop() {
        running = false;
        try {
            serverSocket.close();
        } catch (IOException ignored) {
        }
        synchronized (roomLock) {
            for (int i = 0; i < ROOM_CAPACITY; i++) {
                if (seats[i] != null) {
                    seats[i].send("{\"type\":\"SERVER_STOP\"}");
                    seats[i].closeQuietly();
                    seats[i] = null;
                }
            }
        }
        ServerMain.log("[TCP] 8888 已停止");
    }

    /**
     * 一个客户端一条线程：阻塞 readLine，读到一帧就交给 {@link #onFrame}。
     */
    private final class ClientHandler implements Runnable {

        final int id;
        final Socket socket;
        final PrintWriter out;
        final BufferedReader in;
        /** 座位号 0/1，-1 表示未入座。仅在该客户端的读线程 + roomLock 下改。 */
        volatile int seat = -1;

        ClientHandler(int id, Socket socket) throws IOException {
            this.id = id;
            this.socket = socket;
            this.in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
            this.out = new PrintWriter(new BufferedWriter(
                    new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8)), true);
        }

        @Override
        public void run() {
            try {
                String line;
                while ((line = in.readLine()) != null) {   // readLine = 按 \n 分帧
                    line = line.trim();
                    if (line.isEmpty()) {
                        continue;
                    }
                    ServerMain.log("[TCP] ← #" + id + " " + line);
                    if (!onFrame(this, line)) {
                        break;
                    }
                }
                ServerMain.log("[TCP] #" + id + " 读循环结束（对端关闭或 QUIT）");
            } catch (IOException e) {
                ServerMain.log("[TCP] #" + id + " 读异常：" + e.getMessage());
            } catch (RuntimeException e) {
                ServerMain.log("[TCP] #" + id + " 处理报文异常：" + e);
            } finally {
                onDisconnect(this);
            }
        }

        /** 线程安全地发一行（println 自带换行，即帧边界）。 */
        void send(String frame) {
            synchronized (out) {
                out.println(frame);
                out.flush();
                ServerMain.log("[TCP] → #" + id + " " + frame);
            }
        }

        void closeQuietly() {
            try {
                socket.close();
            } catch (IOException ignored) {
            }
        }
    }

    /**
     * 极简 JSON 取值：字段固定（type 是字符串、score 是整数），不引第三方库。
     */
    static final class Json {

        private Json() {
        }

        static String str(String json, String field) {
            if (json == null) {
                return null;
            }
            String key = "\"" + field + "\"";
            int k = json.indexOf(key);
            if (k < 0) {
                return null;
            }
            int colon = json.indexOf(':', k + key.length());
            if (colon < 0) {
                return null;
            }
            int q1 = json.indexOf('"', colon + 1);
            if (q1 < 0) {
                return null;
            }
            StringBuilder sb = new StringBuilder();
            for (int i = q1 + 1; i < json.length(); i++) {
                char c = json.charAt(i);
                if (c == '\\' && i + 1 < json.length()) {
                    sb.append(json.charAt(++i));
                } else if (c == '"') {
                    return sb.toString();
                } else {
                    sb.append(c);
                }
            }
            return null;
        }

        static int integer(String json, String field, int def) {
            if (json == null) {
                return def;
            }
            String key = "\"" + field + "\"";
            int k = json.indexOf(key);
            if (k < 0) {
                return def;
            }
            int colon = json.indexOf(':', k + key.length());
            if (colon < 0) {
                return def;
            }
            int i = colon + 1;
            while (i < json.length() && Character.isWhitespace(json.charAt(i))) {
                i++;
            }
            int start = i;
            if (i < json.length() && (json.charAt(i) == '-' || json.charAt(i) == '+')) {
                i++;
            }
            while (i < json.length() && Character.isDigit(json.charAt(i))) {
                i++;
            }
            if (i == start) {
                return def;
            }
            try {
                return Integer.parseInt(json.substring(start, i));
            } catch (NumberFormatException e) {
                return def;
            }
        }
    }
}
