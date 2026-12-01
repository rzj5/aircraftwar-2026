package edu.hitsz.aircraftwar.dao;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.util.Log;

import edu.hitsz.aircraftwar.entity.ScoreRecord;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * SQLite 存储版 DAO（实验4 第 4 步：文件存储 → SQLite）。
 * <p>
 * 设计要点（对应 PPT 第 14 页）：{@link ScoreDao} 接口一个字都没改，
 * 只把这个实现类的内部从「txt 文件读写」换成「SQLite 增删改查」，
 * 因此 {@code business/BaseGame.java} 里的 {@code new ScoreDaoImpl(context, difficulty)}
 * 和 {@code RankActivity} 的调用点都不需要改动——这正是面向接口编程的价值。
 * <p>
 * 多难度榜单通过 difficulty 字段 + WHERE 条件过滤实现，
 * 查询时用 ORDER BY score DESC, _id ASC 直接拿到排行榜顺序。
 */
public class ScoreDaoImpl implements ScoreDao {

    private static final String TAG = "ScoreDaoImpl";

    /** 排行榜排序规则：分数降序；同分时按插入顺序（_id 升序）保证名次稳定。 */
    private static final String ORDER_BY = RankDbHelper.COL_SCORE + " DESC, "
            + RankDbHelper.COL_ID + " ASC";

    private final String difficulty;
    private final RankDbHelper helper;
    private final Context appContext;

    /**
     * 构造器签名保持不变（Context, String difficulty），
     * 这样 BaseGame / RankActivity 的调用点完全不用改。
     */
    public ScoreDaoImpl(Context context, String difficulty) {
        this.appContext = context.getApplicationContext();
        this.difficulty = difficulty;
        this.helper = new RankDbHelper(this.appContext);
        migrateLegacyFileIfNeeded();
    }

    // ==================== 查 ====================

    @Override
    public List<ScoreRecord> getAllRecords() {
        List<ScoreRecord> records = new ArrayList<>();
        SQLiteDatabase db = helper.getReadableDatabase();
        Cursor cursor = null;
        try {
            cursor = db.query(RankDbHelper.TABLE_RANK, null,
                    RankDbHelper.COL_DIFFICULTY + "=?",
                    new String[]{difficulty}, null, null, ORDER_BY);
            while (cursor.moveToNext()) {
                String name = cursor.getString(cursor.getColumnIndexOrThrow(RankDbHelper.COL_NAME));
                int score = cursor.getInt(cursor.getColumnIndexOrThrow(RankDbHelper.COL_SCORE));
                String time = cursor.getString(cursor.getColumnIndexOrThrow(RankDbHelper.COL_TIME));
                String diff = cursor.getString(cursor.getColumnIndexOrThrow(RankDbHelper.COL_DIFFICULTY));
                records.add(new ScoreRecord(name, score, parseTimeSafely(time), diff));
            }
        } catch (Exception e) {
            Log.e(TAG, "查询排行榜失败", e);
        } finally {
            if (cursor != null) {
                cursor.close();
            }
        }
        return records;
    }

    /** 时间列解析失败时退化为当前时间，避免一条脏数据让整个榜单崩掉。 */
    private static java.util.Date parseTimeSafely(String time) {
        try {
            return ScoreRecord.parseTime(time);
        } catch (Exception e) {
            return new java.util.Date();
        }
    }

    // ==================== 增 ====================

    @Override
    public void addRecord(ScoreRecord record) {
        SQLiteDatabase db = helper.getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put(RankDbHelper.COL_NAME, record.getUserName());
        values.put(RankDbHelper.COL_SCORE, record.getScore());
        values.put(RankDbHelper.COL_TIME, record.getFormattedTime());
        values.put(RankDbHelper.COL_DIFFICULTY,
                record.getDifficulty() == null ? difficulty : record.getDifficulty());
        long id = db.insert(RankDbHelper.TABLE_RANK, null, values);
        if (id == -1) {
            Log.e(TAG, "插入成绩失败: " + record);
        }
    }

    // ==================== 删 ====================

    /**
     * 按名次删除（接口方法名 deleteRecord(int rank) 保持不变）。
     * 名次来自 getAllRecords() 的排序结果，因此先按同样顺序定位到该行的 _id，再按主键删除。
     */
    @Override
    public void deleteRecord(int rank) {
        if (rank < 1) {
            Log.w(TAG, "要删除的名次不存在: " + rank);
            return;
        }
        SQLiteDatabase db = helper.getWritableDatabase();
        long targetId = -1L;
        Cursor cursor = null;
        try {
            cursor = db.query(RankDbHelper.TABLE_RANK,
                    new String[]{RankDbHelper.COL_ID},
                    RankDbHelper.COL_DIFFICULTY + "=?",
                    new String[]{difficulty}, null, null, ORDER_BY);
            if (cursor.moveToPosition(rank - 1)) {
                targetId = cursor.getLong(0);
            }
        } catch (Exception e) {
            Log.e(TAG, "定位待删除记录失败", e);
        } finally {
            if (cursor != null) {
                cursor.close();
            }
        }
        if (targetId < 0) {
            Log.w(TAG, "要删除的名次不存在: " + rank);
            return;
        }
        int rows = db.delete(RankDbHelper.TABLE_RANK,
                RankDbHelper.COL_ID + "=?", new String[]{String.valueOf(targetId)});
        Log.i(TAG, "删除第 " + rank + " 名，影响行数=" + rows);
    }

    // ==================== 打印 ====================

    @Override
    public void printRankingList() {
        List<ScoreRecord> records = getAllRecords();
        Log.i(TAG, "===== 得分排行榜(" + difficulty + ") =====");
        if (records.isEmpty()) {
            Log.i(TAG, "暂无游戏记录");
            return;
        }
        for (int i = 0; i < records.size(); i++) {
            Log.i(TAG, "第" + (i + 1) + "名：" + records.get(i));
        }
    }

    // ==================== 旧数据迁移（可选增强） ====================

    /**
     * 实验3 的成绩存放在 files/&lt;difficulty&gt;_score.txt。首次切到 SQLite 时，
     * 若该难度在数据库里还没有任何记录，就把老文件里的记录导入一次，然后重命名为 .migrated，
     * 保证从实验3 升级上来的用户不会看到空榜单。
     */
    private void migrateLegacyFileIfNeeded() {
        File legacy = new File(appContext.getFilesDir(), difficulty + "_score.txt");
        if (!legacy.exists() || legacy.length() == 0) {
            return;
        }
        if (countRecords() > 0) {
            return;
        }
        List<ScoreRecord> imported = new ArrayList<>();
        try (BufferedReader br = new BufferedReader(new FileReader(legacy))) {
            String line;
            while ((line = br.readLine()) != null) {
                String[] fields = line.split(",");
                if (fields.length == 4) {
                    try {
                        imported.add(new ScoreRecord(fields[0], Integer.parseInt(fields[1]),
                                ScoreRecord.parseTime(fields[2]), difficulty));
                    } catch (Exception ignored) {
                        // 单行格式异常时跳过
                    }
                }
            }
        } catch (IOException e) {
            Log.e(TAG, "读取旧成绩文件失败", e);
            return;
        }
        if (imported.isEmpty()) {
            return;
        }
        SQLiteDatabase db = helper.getWritableDatabase();
        db.beginTransaction();
        try {
            for (ScoreRecord record : imported) {
                ContentValues values = new ContentValues();
                values.put(RankDbHelper.COL_NAME, record.getUserName());
                values.put(RankDbHelper.COL_SCORE, record.getScore());
                values.put(RankDbHelper.COL_TIME, record.getFormattedTime());
                values.put(RankDbHelper.COL_DIFFICULTY, difficulty);
                db.insert(RankDbHelper.TABLE_RANK, null, values);
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
        File backup = new File(appContext.getFilesDir(), difficulty + "_score.txt.migrated");
        //noinspection ResultOfMethodCallIgnored
        legacy.renameTo(backup);
        Log.i(TAG, "已从旧文件迁移 " + imported.size() + " 条记录到 SQLite");
    }

    /** 当前难度在数据库中的记录条数。 */
    private int countRecords() {
        SQLiteDatabase db = helper.getReadableDatabase();
        Cursor cursor = null;
        try {
            cursor = db.rawQuery("SELECT COUNT(*) FROM " + RankDbHelper.TABLE_RANK
                    + " WHERE " + RankDbHelper.COL_DIFFICULTY + "=?", new String[]{difficulty});
            if (cursor.moveToFirst()) {
                return cursor.getInt(0);
            }
        } catch (Exception e) {
            Log.e(TAG, "统计记录条数失败", e);
        } finally {
            if (cursor != null) {
                cursor.close();
            }
        }
        return 0;
    }
}
