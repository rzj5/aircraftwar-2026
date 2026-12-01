package edu.hitsz.dao;

import java.util.List;

import edu.hitsz.entity.ScoreRecord;

/**
 * 排行榜数据访问接口（对应实验四的「复用 Windows 代码的 DAO 模式」）。
 *
 * 文件存储和 SQLite 存储都实现这一套接口，页面只依赖接口，
 * 换实现类不需要改 Activity 和 Adapter——这就是面向接口编程的价值。
 */
public interface ScoreDao {

    /**
     * 查询记录，按分数降序（同分按时间倒序）。
     *
     * @param difficulty 难度代码；传 null 表示查全部难度（总榜）
     */
    List<ScoreRecord> getAllRecords(String difficulty);

    /** 新增一条记录，id 由实现类分配/回填 */
    void addRecord(ScoreRecord record);

    /** 按记录 id 删除一条 */
    void deleteRecord(long id);
}
