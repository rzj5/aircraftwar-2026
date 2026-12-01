import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadPoolExecutor;

/**
 * HTTP 云排行榜服务端（端口 8080），对应实验五 PPT 第 16 / 18 页。
 *
 * <p>用 JDK 自带的 {@link HttpServer}，零第三方依赖（不用 Gson / Jackson，字段固定，手写极简 JSON）。
 *
 * <h3>接口</h3>
 * <pre>
 * POST /api/ranks   请求体 {"name":"胡欢欢","score":980}    → 200 {"code":200,"msg":"ok"}
 * GET  /api/ranks                                          → 200 [{"name":"胡欢欢","score":980}, ...]
 * </pre>
 * GET 按 score 降序，最多 20 条；响应头 {@code Content-Type: application/json; charset=utf-8}。
 */
public final class RankHttpServer {

    /** 上下文路径（PPT：两个接口共用一个路由，按请求方法分流）。 */
    public static final String PATH = "/api/ranks";

    /** 名字长度上限，防止有人贴一整篇小说上来。 */
    private static final int MAX_NAME_LENGTH = 32;

    private final HttpServer server;
    private final RankStore store;
    private final ThreadPoolExecutor pool;

    public RankHttpServer(int port, RankStore store) throws IOException {
        this.store = store;
        this.server = HttpServer.create(new InetSocketAddress(port), 50);
        this.pool = (ThreadPoolExecutor) Executors.newFixedThreadPool(4, r -> {
            Thread t = new Thread(r, "http-worker");
            t.setDaemon(true);
            return t;
        });
        server.setExecutor(pool);
        server.createContext(PATH, this::handleRanks);
        ServerMain.log("[HTTP] 注册路由 " + PATH + "（POST 入库 / GET 查询），监听 0.0.0.0:" + port);
    }

    public void start() {
        server.start();
        ServerMain.log("[HTTP] 8080 已启动");
    }

    public void stop() {
        server.stop(0);
        pool.shutdownNow();
        ServerMain.log("[HTTP] 8080 已停止");
    }

    // ------------------------------------------------------------------

    private void handleRanks(HttpExchange ex) throws IOException {
        String method = ex.getRequestMethod();
        String query = ex.getRequestURI().getQuery();
        ServerMain.log("[HTTP] " + method + " " + ex.getRequestURI()
                + " 来自 " + ex.getRemoteAddress().getAddress().getHostAddress());
        try {
            if ("OPTIONS".equalsIgnoreCase(method)) {
                // 浏览器预检（Postman / curl / Android 都用不到，方便网页端联调）
                ex.getResponseHeaders().set("Access-Control-Allow-Methods", "GET, POST, OPTIONS");
                ex.getResponseHeaders().set("Access-Control-Allow-Headers", "Content-Type");
                ex.getResponseHeaders().set("Access-Control-Allow-Origin", "*");
                ex.sendResponseHeaders(204, -1);
                return;
            }
            if ("POST".equalsIgnoreCase(method)) {
                handlePost(ex);
            } else if ("GET".equalsIgnoreCase(method) || "HEAD".equalsIgnoreCase(method)) {
                handleGet(ex, query);
            } else {
                sendJson(ex, 405, "{\"code\":405,\"msg\":\"method not allowed, use GET or POST\"}");
            }
        } catch (RuntimeException e) {
            ServerMain.log("[HTTP] 处理异常：" + e);
            try {
                sendJson(ex, 500, "{\"code\":500,\"msg\":\"internal error\"}");
            } catch (IOException ignored) {
            }
        } finally {
            ex.close();
        }
    }

    /** POST：解析 {"name":"...","score":N} → 入库 → {"code":200}。 */
    private void handlePost(HttpExchange ex) throws IOException {
        String body = readBody(ex.getRequestBody());
        ServerMain.log("[HTTP] 请求体 " + body);

        String name = Json.str(body, "name");
        Integer score = Json.intValue(body, "score");

        if (name == null || name.trim().isEmpty()) {
            sendJson(ex, 400, "{\"code\":400,\"msg\":\"name is required\"}");
            return;
        }
        if (score == null) {
            sendJson(ex, 400, "{\"code\":400,\"msg\":\"score is required and must be an integer\"}");
            return;
        }
        if (score < 0) {
            sendJson(ex, 400, "{\"code\":400,\"msg\":\"score must be >= 0\"}");
            return;
        }
        name = name.trim();
        if (name.length() > MAX_NAME_LENGTH) {
            name = name.substring(0, MAX_NAME_LENGTH);
        }

        store.add(name, score);
        ServerMain.log("[HTTP] 入库 name=" + name + " score=" + score + "，当前榜单 " + store.size() + " 条");
        sendJson(ex, 200, "{\"code\":200,\"msg\":\"ok\",\"name\":\"" + RankStore.jsonEscape(name)
                + "\",\"score\":" + score + "}");
    }

    /** GET：按 score 降序返回最多 20 条。 */
    private void handleGet(HttpExchange ex, String query) throws IOException {
        String limitRaw = Json.queryParam(query, "limit");
        int limit = RankStore.MAX_RETURNED;
        if (limitRaw != null) {
            try {
                limit = Math.max(1, Math.min(RankStore.MAX_RETURNED, Integer.parseInt(limitRaw.trim())));
            } catch (NumberFormatException ignored) {
                // 参数非法就用默认 20
            }
        }
        List<RankStore.Rank> list = store.top();
        StringBuilder sb = new StringBuilder("[");
        int n = Math.min(limit, list.size());
        for (int i = 0; i < n; i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append("{\"name\":\"").append(RankStore.jsonEscape(list.get(i).name))
                    .append("\",\"score\":").append(list.get(i).score).append('}');
        }
        sb.append(']');
        ServerMain.log("[HTTP] 返回榜单 " + n + " 条：" + sb);
        sendJson(ex, 200, sb.toString());
    }

    // ------------------------------------------------------------------

    private static String readBody(InputStream in) throws IOException {
        ByteArrayOutputStream buf = new ByteArrayOutputStream();
        byte[] chunk = new byte[4096];
        int read;
        while ((read = in.read(chunk)) != -1) {
            buf.write(chunk, 0, read);
            if (buf.size() > 64 * 1024) {   // 排行榜请求体很小，防滥用
                break;
            }
        }
        return new String(buf.toByteArray(), StandardCharsets.UTF_8);
    }

    private static void sendJson(HttpExchange ex, int status, String json) throws IOException {
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        Headers headers = ex.getResponseHeaders();
        headers.set("Content-Type", "application/json; charset=utf-8");
        headers.set("Access-Control-Allow-Origin", "*");
        headers.set("Cache-Control", "no-store");
        boolean head = "HEAD".equalsIgnoreCase(ex.getRequestMethod());
        if (head) {
            headers.set("Content-Length", String.valueOf(bytes.length));
            ex.sendResponseHeaders(status, -1);
            return;
        }
        ex.sendResponseHeaders(status, bytes.length);
        try (OutputStream os = ex.getResponseBody()) {
            os.write(bytes);
        }
    }

    /**
     * 极简 JSON 取值：字段固定（name 字符串 / score 整数），不引第三方库。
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
                    char esc = json.charAt(++i);
                    switch (esc) {
                        case 'n':
                            sb.append('\n');
                            break;
                        case 't':
                            sb.append('\t');
                            break;
                        case 'r':
                            sb.append('\r');
                            break;
                        case 'b':
                            sb.append('\b');
                            break;
                        case 'f':
                            sb.append('\f');
                            break;
                        case 'u':
                            if (i + 4 < json.length()) {
                                try {
                                    sb.append((char) Integer.parseInt(json.substring(i + 1, i + 5), 16));
                                    i += 4;
                                } catch (NumberFormatException ignored) {
                                    // 坏转义按字面处理
                                }
                            }
                            break;
                        default:
                            sb.append(esc);
                    }
                } else if (c == '"') {
                    return sb.toString();
                } else {
                    sb.append(c);
                }
            }
            return null;
        }

        /** 取整数；不存在或不是整数返回 null。 */
        static Integer intValue(String json, String field) {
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
                return null;
            }
            try {
                return Integer.valueOf(json.substring(start, i));
            } catch (NumberFormatException e) {
                return null;
            }
        }

        static String queryParam(String query, String name) {
            if (query == null || query.isEmpty()) {
                return null;
            }
            for (String pair : query.split("&")) {
                int eq = pair.indexOf('=');
                String k = eq < 0 ? pair : pair.substring(0, eq);
                if (k.equals(name)) {
                    return eq < 0 ? "" : pair.substring(eq + 1);
                }
            }
            return null;
        }
    }
}
