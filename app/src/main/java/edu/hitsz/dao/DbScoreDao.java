package edu.hitsz.dao;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.util.Log;

import java.util.ArrayList;
import java.util.List;

import edu.hitsz.entity.ScoreRecord;

/**
 * SQLite 实现（实验最后一步的改造结果）。
 *
 * 和 FileScoreDao 实现同一个 ScoreDao 接口，所以 Activity / Adapter 一行都不用改，
 * 只要换工厂里 new 的实现类——文件存储的三个局限（整体读写、无法条件检索、易损）
 * 在这里都用 SQL 解决了。
 */
public class DbScoreDao implements ScoreDao {

    private static final String TAG = "AircraftWar";

    private final RankDbHelper helper;

    public DbScoreDao(Context context) {
        this.helper = new RankDbHelper(context.getApplicationContext());
    }

    @Override
    public List<ScoreRecord> getAllRecords(String difficulty) {
        List<ScoreRecord> records = new ArrayList<>();
        SQLiteDatabase db = helper.getReadableDatabase();

        String selection = null;
        String[] args = null;
        if (difficulty != null) {
            selection = RankDbHelper.COL_DIFFICULTY + " = ?";
            args = new String[]{difficulty};
        }

        // orderBy 直接交给 SQL 排序：分数降序，同分按时间倒序
        Cursor cursor = db.query(
                RankDbHelper.TABLE,
                null,
                selection,
                args,
                null,
                null,
                RankDbHelper.COL_SCORE + " DESC, " + RankDbHelper.COL_TIME + " DESC");

        try {
            while (cursor.moveToNext()) {
                records.add(new ScoreRecord(
                        cursor.getLong(cursor.getColumnIndexOrThrow(RankDbHelper.COL_ID)),
                        cursor.getString(cursor.getColumnIndexOrThrow(RankDbHelper.COL_NAME)),
                        cursor.getInt(cursor.getColumnIndexOrThrow(RankDbHelper.COL_SCORE)),
                        cursor.getString(cursor.getColumnIndexOrThrow(RankDbHelper.COL_TIME)),
                        cursor.getString(cursor.getColumnIndexOrThrow(RankDbHelper.COL_DIFFICULTY))));
            }
        } catch (Exception e) {
            Log.e(TAG, "query rank failed", e);
        } finally {
            // 指导书要点：Cursor 用完必须 close
            cursor.close();
        }
        return records;
    }

    @Override
    public void addRecord(ScoreRecord record) {
        SQLiteDatabase db = helper.getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put(RankDbHelper.COL_NAME, record.getUserName());
        values.put(RankDbHelper.COL_SCORE, record.getScore());
        values.put(RankDbHelper.COL_TIME, record.getTime());
        values.put(RankDbHelper.COL_DIFFICULTY, record.getDifficulty());

        long id = db.insert(RankDbHelper.TABLE, null, values);
        if (id == -1) {
            Log.e(TAG, "insert rank failed");
        } else {
            record.setId(id);
            Log.d(TAG, "db add record id=" + id + ", score=" + record.getScore());
        }
    }

    @Override
    public void deleteRecord(long id) {
        SQLiteDatabase db = helper.getWritableDatabase();
        int rows = db.delete(RankDbHelper.TABLE,
                RankDbHelper.COL_ID + " = ?", new String[]{String.valueOf(id)});
        Log.d(TAG, "db delete id=" + id + ", rows=" + rows);
    }
}
