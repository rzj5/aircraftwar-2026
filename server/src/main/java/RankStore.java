import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * 云排行榜存储（实验五 PPT 第 16 / 18 页）：内存 List + 落盘文件，零第三方依赖。
 *
 * <p>落盘格式：纯文本，一行一条 {@code name,score}（UTF-8）。
 * 名字里若含逗号或反斜杠，用反斜杠转义，读回来时还原。重启后自动加载，排行榜不丢。
 *
 * <p>写盘用「临时文件 + 原子替换」，避免进程被杀时留下半截文件。
 */
public final class RankStore {

    /** GET 最多返回多少条（PPT：ORDER BY score DESC LIMIT 20）。 */
    public static final int MAX_RETURNED = 20;

    /** 落盘保留多少条，防止文件无限增长。 */
    private static final int MAX_PERSISTED = 200;

    /** 一条成绩。 */
    public static final class Rank {
        public final String name;
        public final int score;
        /** 插入顺序，用于同分时稳定排序（先到先上）。 */
        final long seq;

        Rank(String name, int score, long seq) {
            this.name = name;
            this.score = score;
            this.seq = seq;
        }
    }

    private final File file;
    private final List<Rank> ranks = new ArrayList<>();
    private long seqCounter = 0;

    public RankStore(File file) {
        this.file = file;
        load();
    }

    public File getFile() {
        return file;
    }

    public synchronized int size() {
        return ranks.size();
    }

    /** 入库一条成绩，并立刻落盘。 */
    public synchronized void add(String name, int score) {
        ranks.add(new Rank(name, score, seqCounter++));
        sort();
        if (ranks.size() > MAX_PERSISTED) {
            ranks.subList(MAX_PERSISTED, ranks.size()).clear();
        }
        save();
    }

    /** 按分数降序取前 {@link #MAX_RETURNED} 条。 */
    public synchronized List<Rank> top() {
        sort();
        int n = Math.min(MAX_RETURNED, ranks.size());
        return new ArrayList<>(ranks.subList(0, n));
    }

    private void sort() {
        ranks.sort(Comparator.comparingInt((Rank r) -> r.score).reversed()
                .thenComparingLong(r -> r.seq));
    }

    // ------------------------------------------------------------------
    // 落盘 / 加载
    // ------------------------------------------------------------------

    private void load() {
        if (file == null || !file.isFile()) {
            return;
        }
        int skipped = 0;
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(Files.newInputStream(file.toPath()), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty() || line.startsWith("#")) {
                    continue;
                }
                int comma = lastUnescapedComma(line);
                if (comma <= 0) {
                    skipped++;
                    continue;
                }
                String rawName = line.substring(0, comma);
                String rawScore = line.substring(comma + 1).trim();
                try {
                    int score = Integer.parseInt(rawScore);
                    String name = unescape(rawName);
                    if (!name.isEmpty()) {
                        ranks.add(new Rank(name, score, seqCounter++));
                    } else {
                        skipped++;
                    }
                } catch (NumberFormatException e) {
                    skipped++;
                }
            }
            sort();
            ServerMain.log("[HTTP] 已从 " + file.getAbsolutePath() + " 载入 " + ranks.size() + " 条成绩"
                    + (skipped > 0 ? "（跳过 " + skipped + " 行脏数据）" : ""));
        } catch (IOException e) {
            ServerMain.log("[HTTP] 读取排行榜文件失败，按空榜启动：" + e.getMessage());
        }
    }

    private void save() {
        if (file == null) {
            return;
        }
        try {
            Path target = file.toPath();
            Path dir = target.getParent();
            if (dir != null) {
                Files.createDirectories(dir);
            }
            Path tmp = target.resolveSibling(target.getFileName() + ".tmp");
            StringBuilder sb = new StringBuilder();
            sb.append("# 飞机大战 云排行榜：每行 name,score（UTF-8），逗号与反斜杠以反斜杠转义\n");
            for (Rank r : ranks) {
                sb.append(escape(r.name)).append(',').append(r.score).append('\n');
            }
            try (OutputStream os = Files.newOutputStream(tmp)) {
                os.write(sb.toString().getBytes(StandardCharsets.UTF_8));
            }
            try {
                Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (IOException atomicUnsupported) {
                Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            throw new UncheckedIOException("写排行榜文件失败：" + file, e);
        }
    }

    private static int lastUnescapedComma(String line) {
        for (int i = line.length() - 1; i >= 0; i--) {
            char c = line.charAt(i);
            if (c == ',' && !isEscaped(line, i)) {
                return i;
            }
        }
        return -1;
    }

    private static boolean isEscaped(String s, int index) {
        int backslashes = 0;
        for (int i = index - 1; i >= 0 && s.charAt(i) == '\\'; i--) {
            backslashes++;
        }
        return backslashes % 2 == 1;
    }

    private static String escape(String name) {
        StringBuilder sb = new StringBuilder(name.length() + 4);
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            if (c == '\\' || c == ',') {
                sb.append('\\');
            }
            if (c == '\n' || c == '\r') {
                sb.append(' ');
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    private static String unescape(String raw) {
        StringBuilder sb = new StringBuilder(raw.length());
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (c == '\\' && i + 1 < raw.length()) {
                sb.append(raw.charAt(++i));
            } else {
                sb.append(c);
            }
        }
        return sb.toString().trim();
    }

    /** 仅供测试/工具使用：把当前榜单转成 JSON 数组字符串。 */
    public synchronized String toJson() {
        StringBuilder sb = new StringBuilder("[");
        List<Rank> list = top();
        for (int i = 0; i < list.size(); i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append("{\"name\":\"").append(jsonEscape(list.get(i).name))
                    .append("\",\"score\":").append(list.get(i).score).append('}');
        }
        return sb.append(']').toString();
    }

    /** 最小 JSON 字符串转义。 */
    public static String jsonEscape(String s) {
        StringBuilder sb = new StringBuilder(s.length() + 8);
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"':
                    sb.append("\\\"");
                    break;
                case '\\':
                    sb.append("\\\\");
                    break;
                case '\n':
                    sb.append("\\n");
                    break;
                case '\r':
                    sb.append("\\r");
                    break;
                case '\t':
                    sb.append("\\t");
                    break;
                default:
                    if (c < 0x20) {
                        sb.append(String.format("\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
            }
        }
        return sb.toString();
    }

    /** 空榜单也返回 [] 而不是 null。 */
    public static List<Rank> emptyList() {
        return Collections.emptyList();
    }
}
