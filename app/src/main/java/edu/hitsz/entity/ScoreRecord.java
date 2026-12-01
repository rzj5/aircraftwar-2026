package edu.hitsz.entity;

/**
 * 排行榜记录实体（对应实验四的「数据源」）。
 * 复用 Windows 端的 ScoreRecord 结构，按 Android 需要补了两项：
 *  - id：删除记录用的唯一标识（文件版自己分配，数据库版对应 SQLite 的 _id）
 *  - time 改为字符串，避免 java.time 在低版本上的兼容问题
 */
public class ScoreRecord {

    private long id;
    private String userName;
    private int score;
    private String time;
    /** easy / normal / hard，对应三个难度 */
    private String difficulty;

    public ScoreRecord(String userName, int score, String time, String difficulty) {
        this(-1, userName, score, time, difficulty);
    }

    public ScoreRecord(long id, String userName, int score, String time, String difficulty) {
        this.id = id;
        this.userName = userName;
        this.score = score;
        this.time = time;
        this.difficulty = difficulty;
    }

    public long getId() {
        return id;
    }

    public void setId(long id) {
        this.id = id;
    }

    public String getUserName() {
        return userName;
    }

    public void setUserName(String userName) {
        this.userName = userName;
    }

    public int getScore() {
        return score;
    }

    public void setScore(int score) {
        this.score = score;
    }

    public String getTime() {
        return time;
    }

    public void setTime(String time) {
        this.time = time;
    }

    public String getDifficulty() {
        return difficulty;
    }

    public void setDifficulty(String difficulty) {
        this.difficulty = difficulty;
    }

    /** 难度代码转中文，列表里显示用 */
    public String getDifficultyLabel() {
        if (difficulty == null) {
            return "";
        }
        switch (difficulty) {
            case "easy":
                return "简单";
            case "normal":
                return "中等";
            case "hard":
                return "困难";
            default:
                return difficulty;
        }
    }
}
