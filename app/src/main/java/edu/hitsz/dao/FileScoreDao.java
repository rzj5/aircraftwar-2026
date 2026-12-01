package edu.hitsz.dao;

import android.content.Context;
import android.util.Log;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

import edu.hitsz.entity.ScoreRecord;

/**
 * 文件存储实现（第一版）。
 *
 * 对应指导书「文件存储的局限」：新增/删除都要整体读出、改写再写回，
 * 查询只能全量读进内存再排序，无法按条件检索——数据量一大效率就掉。
 * 正是因为这些局限，实验最后一步才改成 SQLite（见 DbScoreDao）。
 *
 * 文件放在应用私有沙箱里，路径通过 context.getFilesDir() 获取，不硬编码。
 */
public class FileScoreDao implements ScoreDao {

    private static final String TAG = "AircraftWar";
    private static final String FILE_NAME = "rank_score.txt";
    /** 字段分隔符：用制表符，避免玩家名里出现逗号把字段切错 */
    private static final String SEP = "\t";

    private final File file;

    public FileScoreDao(Context context) {
        this.file = new File(context.getFilesDir(), FILE_NAME);
        ensureFile();
    }

    private void ensureFile() {
        if (!file.exists()) {
            try {
                //noinspection ResultOfMethodCallIgnored
                file.createNewFile();
            } catch (IOException e) {
                Log.e(TAG, "create rank file failed", e);
            }
        }
    }

    @Override
    public List<ScoreRecord> getAllRecords(String difficulty) {
        List<ScoreRecord> records = readAll();
        List<ScoreRecord> result = new ArrayList<>();
        for (ScoreRecord r : records) {
            if (difficulty == null || difficulty.equals(r.getDifficulty())) {
                result.add(r);
            }
        }
        sortDesc(result);
        return result;
    }

    @Override
    public void addRecord(ScoreRecord record) {
        List<ScoreRecord> records = readAll();
        // 文件版没有数据库自增主键，自己按「当前最大 id + 1」分配
        long nextId = 1;
        for (ScoreRecord r : records) {
            if (r.getId() >= nextId) {
                nextId = r.getId() + 1;
            }
        }
        record.setId(nextId);
        records.add(record);
        writeAll(records);
        Log.d(TAG, "file dao add record id=" + nextId + ", score=" + record.getScore());
    }

    @Override
    public void deleteRecord(long id) {
        List<ScoreRecord> records = readAll();
        boolean removed = records.removeIf(r -> r.getId() == id);
        writeAll(records);
        Log.d(TAG, "file dao delete id=" + id + ", removed=" + removed);
    }

    // ==================== 文件读写 ====================

    private List<ScoreRecord> readAll() {
        List<ScoreRecord> records = new ArrayList<>();
        if (!file.exists()) {
            return records;
        }
        try (BufferedReader br = new BufferedReader(new FileReader(file))) {
            String line;
            while ((line = br.readLine()) != null) {
                if (line.trim().isEmpty()) {
                    continue;
                }
                String[] f = line.split(SEP, -1);
                if (f.length < 5) {
                    continue;
                }
                records.add(new ScoreRecord(
                        Long.parseLong(f[0]),
                        unescape(f[1]),
                        Integer.parseInt(f[2]),
                        f[3],
                        f[4]));
            }
        } catch (Exception e) {
            Log.e(TAG, "read rank file failed", e);
        }
        return records;
    }

    private void writeAll(List<ScoreRecord> records) {
        try (BufferedWriter bw = new BufferedWriter(new FileWriter(file, false))) {
            for (ScoreRecord r : records) {
                bw.write(r.getId() + SEP
                        + escape(r.getUserName()) + SEP
                        + r.getScore() + SEP
                        + r.getTime() + SEP
                        + r.getDifficulty());
                bw.newLine();
            }
        } catch (IOException e) {
            Log.e(TAG, "write rank file failed", e);
        }
    }

    /** 玩家名里若有分隔符或换行，替换掉，保证一行一条记录 */
    private String escape(String s) {
        if (s == null) {
            return "";
        }
        return s.replace(SEP, " ").replace("\n", " ").replace("\r", " ");
    }

    private String unescape(String s) {
        return s == null ? "" : s;
    }

    /** 分数降序，同分按时间倒序（时间字符串按 yyyy-MM-dd HH:mm:ss 排可以直接比字典序） */
    private void sortDesc(List<ScoreRecord> list) {
        Collections.sort(list, new Comparator<ScoreRecord>() {
            @Override
            public int compare(ScoreRecord a, ScoreRecord b) {
                if (a.getScore() != b.getScore()) {
                    return Integer.compare(b.getScore(), a.getScore());
                }
                String ta = a.getTime() == null ? "" : a.getTime();
                String tb = b.getTime() == null ? "" : b.getTime();
                return tb.compareTo(ta);
            }
        });
    }
}
