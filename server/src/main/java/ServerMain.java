import java.io.File;
import java.io.FileDescriptor;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * 实验五 · 服务端入口（纯 Java，零第三方依赖）。
 *
 * <p>一个进程里同时跑两个服务：
 * <ul>
 *   <li>TCP 8888  —— 联机对战（{@link BattleServer}）</li>
 *   <li>HTTP 8080 —— 云排行榜（{@link RankHttpServer}）</li>
 * </ul>
 *
 * <p>编译：{@code bash build.sh}　运行：{@code bash run.sh}　退出：Ctrl+C（走 shutdown hook，端口会被释放）。
 *
 * <p>可选参数：{@code --ranks-file <path>}，或系统属性 {@code -Dranks.file=<path>}，或环境变量 {@code RANKS_FILE}，
 * 缺省为工作目录下的 {@code ranks.txt}。
 */
public final class ServerMain {

    /** 联机对战端口（实验五 PPT 第 5 页）。 */
    public static final int BATTLE_PORT = 8888;

    /** 云排行榜端口（实验五 PPT 第 18 页）。 */
    public static final int HTTP_PORT = 8080;

    private static final DateTimeFormatter TS = DateTimeFormatter.ofPattern("HH:mm:ss.SSS");

    private ServerMain() {
    }

    public static void main(String[] args) {
        forceUtf8Stdout();

        File rankFile = resolveRankFile(args);
        log("==================================================");
        log("飞机大战 · 实验五 服务端启动");
        log("JDK " + System.getProperty("java.version") + " | 工作目录 " + System.getProperty("user.dir"));
        log("排行榜数据文件 " + rankFile.getAbsolutePath());

        RankStore store;
        BattleServer battle;
        RankHttpServer http;
        try {
            store = new RankStore(rankFile);
            battle = new BattleServer(BATTLE_PORT);
            http = new RankHttpServer(HTTP_PORT, store);
        } catch (IOException e) {
            log("启动失败：" + e.getMessage());
            log("常见原因：8888 / 8080 已被占用（上一次没退干净），或端口被安全软件拦截。");
            System.exit(1);
            return;
        }

        log("排行榜已有 " + store.size() + " 条记录");

        Thread battleThread = new Thread(battle, "battle-server");
        battleThread.setDaemon(false);
        battleThread.start();
        http.start();

        log("--------------------------------------------------");
        log("TCP  联机对战 : " + BATTLE_PORT + "   （模拟器访问 10.0.2.2:" + BATTLE_PORT + "）");
        log("HTTP 云排行榜 : " + HTTP_PORT + "   GET/POST http://127.0.0.1:" + HTTP_PORT + "/api/ranks");
        log("按 Ctrl+C 退出");
        log("==================================================");

        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            log("收到退出信号，正在关闭 8888 / 8080 ...");
            battle.stop();
            http.stop();
            log("两个端口已释放，服务端已退出。");
        }, "shutdown"));

        try {
            battleThread.join();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        log("主线程结束");
    }

    /** 统一日志格式：[HH:mm:ss.SSS] 文本。 */
    static void log(String msg) {
        System.out.println("[" + LocalDateTime.now().format(TS) + "] " + msg);
    }

    /**
     * 强制 stdout/stderr 用 UTF-8，避免 Windows 默认 GBK 把中文日志写花
     * （MSYS bash / 重定向到文件 / CI 里读到的都是 UTF-8）。
     */
    private static void forceUtf8Stdout() {
        try {
            System.setOut(new PrintStream(new FileOutputStream(FileDescriptor.out), true, StandardCharsets.UTF_8));
            System.setErr(new PrintStream(new FileOutputStream(FileDescriptor.err), true, StandardCharsets.UTF_8));
        } catch (Exception ignored) {
            // 拿不到文件描述符就退回默认流，不影响服务
        }
    }

    private static File resolveRankFile(String[] args) {
        String path = System.getProperty("ranks.file");
        if (isBlank(path)) {
            path = System.getenv("RANKS_FILE");
        }
        for (int i = 0; i + 1 < args.length; i++) {
            if ("--ranks-file".equals(args[i])) {
                path = args[i + 1];
            }
        }
        if (isBlank(path)) {
            path = "ranks.txt";
        }
        return new File(path).getAbsoluteFile();
    }

    private static boolean isBlank(String s) {
        return s == null || s.trim().isEmpty();
    }
}
