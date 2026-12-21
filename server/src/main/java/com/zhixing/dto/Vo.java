package com.zhixing.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/** 响应视图集合 */
public class Vo {

    @Data
    public static class Auth {
        private Long userId;
        private String username;
        private String nickname;
        private String role;
        private String token;
    }

    @Data
    public static class HabitRow {
        private Long habitId;
        private String name;
        private String icon;
        private Integer required;
        private Integer done;
        private LocalDateTime doneAt;
    }

    @Data
    public static class WeekCell {
        private LocalDate date;
        private Integer status;
    }

    @Data
    public static class Today {
        private LocalDate bizDate;
        private Boolean inGrace;
        private Integer checkinStatus;
        private Integer lifeDone;
        private Integer lifeTotal;
        private Integer studyDone;
        private Integer studyTotal;
        private Integer cardDone;
        private Integer cardTotal;
        private Integer questionDone;
        private Integer questionTotal;
        private Integer projectCardDone;
        private Integer projectCardTotal;
        private Integer projectQuestionDone;
        private Integer projectQuestionTotal;
        private Integer streak;
        private List<HabitRow> habits;
        private List<WeekCell> week;
        /** 下一项打卡必做（全部必做完成时为 null） */
        private NextItem nextItem;
    }

    @Data
    public static class NextItem {
        private String pool;
        private String kind;
        private Long id;
        private String title;
    }

    @Data
    public static class QueueItem {
        /** question / card / projectQuestion / projectCard */
        private String pool;
        /** review 复习位 / new 新学必做 / extra 可选加练 */
        private String kind;
        private Integer required;
        private PlanCard card;
        private PlanQuestion question;
    }

    @Data
    public static class Queue {
        private LocalDate bizDate;
        /** items[0..checkpoint-1] 为打卡必做，其余为可选加练 */
        private Integer checkpoint;
        private List<QueueItem> items;
        private PoolStat cardStat;
        private PoolStat questionStat;
        private PoolStat projectCardStat;
        private PoolStat projectQuestionStat;
        private Integer checkinStatus;
    }

    /** slim 自评响应：只回进度统计，不回全量计划行 */
    @Data
    public static class GradeResult {
        private PoolStat cardStat;
        private PoolStat questionStat;
        private PoolStat projectCardStat;
        private PoolStat projectQuestionStat;
        private Integer checkinStatus;
        private Integer studyDone;
        private Integer studyTotal;
    }

    @Data
    public static class Page<T> {
        private List<T> rows;
        private Integer total;
    }

    @Data
    public static class PlanCard {
        private Long cardId;
        private Long groupId;
        private String groupName;
        private String direction;
        private Integer cardType;
        private String front;
        private String back;
        private String projBackground;
        private String projDuty;
        private String projSolution;
        private String projTradeoff;
        private String projResult;
        private String tags;
        private String kind;
        private Integer round;
        private Integer graded;
        /** 1 = 复习位（上次自评忘了/模糊或已到期），打卡时必须清完 */
        private Integer review;
        /** 1 = 打卡必做（复习位或新学达标线内），0 = 可选加练 */
        private Integer required;
    }

    @Data
    public static class PlanQuestion {
        private Long questionId;
        private String direction;
        @JsonProperty("qType")
        private Integer qType;
        private String category;
        private String difficulty;
        private String title;
        private String answer;
        private String followups;
        private String pitfalls;
        private Integer graded;
        /** 1 = 复习位（上次自评忘了/模糊），打卡时必须清完 */
        private Integer review;
        private String kind;
        /** 1 = 打卡必做（复习位或新学达标线内），0 = 可选加练 */
        private Integer required;
    }

    @Data
    public static class PoolStat {
        private int reviewTotal;
        private int reviewDone;
        private int newTotal;
        private int newDone;
        /** 打卡门槛：新学位至少完成这么多（复习位另算，必须全清） */
        private int newNeed;
    }

    @Data
    public static class Plan {
        private LocalDate bizDate;
        private Integer cardTotal;
        private Integer cardDone;
        private Integer questionTotal;
        private Integer questionDone;
        private Integer projectCardTotal;
        private Integer projectCardDone;
        private Integer projectQuestionTotal;
        private Integer projectQuestionDone;
        private Integer poolSize;
        private Boolean poolShort;
        private Integer projectPoolSize;
        private Boolean projectPoolShort;
        private List<PlanCard> cards;
        private List<PlanQuestion> questions;
        private List<PlanCard> projectCards;
        private List<PlanQuestion> projectQuestions;
        private PoolStat cardStat;
        private PoolStat questionStat;
        private PoolStat projectCardStat;
        private PoolStat projectQuestionStat;
        /** 复习欠账：今日之后仍到期的卡片数，用于「我的」页提示清账 */
        private Integer reviewDebt;
    }

    @Data
    public static class Month {
        private String ym;
        private List<WeekCell> days;
        private Integer fullCount;
        private Integer halfCount;
        private Integer streak;
        private Integer total;
    }

    @Data
    public static class DayDetail {
        private LocalDate date;
        private Integer status;
        private List<HabitRow> habits;
        private Integer cardDone;
        private Integer cardTotal;
        private Integer questionDone;
        private Integer questionTotal;
        private Integer projectCardDone;
        private Integer projectCardTotal;
        private Integer projectQuestionDone;
        private Integer projectQuestionTotal;
    }

    @Data
    public static class Stats {
        private Integer total;
        private Integer streak;
        private Integer longest;
        private Integer monthCount;
        private Integer monthRate;
        private Integer learnedCards;
        private Integer totalCards;
    }

    @Data
    public static class GroupRow {
        private Long id;
        private String direction;
        private String name;
        private String description;
        private Integer status;
        private Integer cardCount;
    }

    @Data
    public static class UserRow {
        private Long userId;
        private String username;
        private String nickname;
        private String role;
        private LocalDate createdAt;
        private Integer status;
        private Integer checkinTotal;
        private Integer streak;
        private Integer monthRate;
        private Integer learnedCards;
    }

    @Data
    public static class ImportResult {
        private Integer total;
        private Integer success;
        private Integer fail;
        private List<Map<String, Object>> fails;
    }

    @Data
    public static class TemplateRow {
        private Long id;
        private String name;
        private List<Req.TemplateItem> items;
        private Integer dailyQuestionCount;
        private Integer dailyCardCount;
        private Integer dailyProjectCardCount;
        private Integer dailyProjectQuestionCount;
        private Integer dayResetHour;
        private Integer isDefault;
        private Integer status;
    }

    @Data
    public static class Meta {
        private String appName;
        private Boolean openRegister;
    }

    @Data
    public static class AccessInfo {
        private List<String> lanIps;
        private Integer serverPort;
        private String hostName;
    }
}
