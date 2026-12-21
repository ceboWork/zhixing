package com.zhixing.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

import java.util.List;

/** 请求体集合 */
public class Req {

    @Data
    public static class Login {
        private String username;
        private String password;
    }

    @Data
    public static class Register {
        private String username;
        private String password;
        private String nickname;
    }

    @Data
    public static class HabitSave {
        private String name;
        private String icon;
        private Integer required;
        private String remindTime;
    }

    @Data
    public static class Sort {
        private List<Long> ids;
    }

    @Data
    public static class Settings {
        private Integer dailyQuestionCount;
        private Integer dailyCardCount;
        private Integer dailyProjectCardCount;
        private Integer dailyProjectQuestionCount;
        private Integer dayResetHour;
    }

    @Data
    public static class Password {
        private String oldPassword;
        private String newPassword;
    }

    @Data
    public static class ResetPassword {
        private String password;
    }

    @Data
    public static class Status {
        private Integer status;
    }

    @Data
    public static class GradeCard {
        private Long cardId;
        private Integer grade;
        /** true 时只回进度统计（考核流用），缺省回全量计划 */
        private Boolean slim;
    }

    @Data
    public static class GradeQuestion {
        private Long questionId;
        private Integer grade;
        private Boolean slim;
    }

    /** 用户端修改答案：直接覆盖，不留历史 */
    @Data
    public static class AnswerFix {
        private Long cardId;
        private Long questionId;
        /** 记忆卡背面 */
        private String back;
        /** 面试题 / 场景题答案 */
        private String answer;
        /** 项目卡五段 */
        private String projBackground;
        private String projDuty;
        private String projSolution;
        private String projTradeoff;
        private String projResult;
    }

    @Data
    public static class QuestionSave {
        private String direction;
        /** 0 面试题 / 1 项目场景题，为空时按类型默认值 */
        @JsonProperty("qType")
        private Integer qType;
        private String category;
        private String subCategory;
        private String title;
        private String answer;
        private String followups;
        private String pitfalls;
        private String difficulty;
    }

    @Data
    public static class GroupSave {
        private String direction;
        private String name;
        private String description;
    }

    @Data
    public static class CardSave {
        private Long groupId;
        /** 0 记忆卡 / 1 项目卡，为空时按类型默认值 */
        private Integer cardType;
        private String front;
        private String back;
        private String projBackground;
        private String projDuty;
        private String projSolution;
        private String projTradeoff;
        private String projResult;
        private String tags;
    }

    /** 编辑时更换大类：题目 ↔ 卡片跨表转换（同表换类型走各自保存接口） */
    @Data
    public static class Convert {
        /** question / scenario / card / projectCard */
        private String sourceKind;
        private Long sourceId;
        private String targetKind;
        /** 源为题目时的表单字段 */
        private QuestionSave question;
        /** 源为卡片时的表单字段 */
        private CardSave card;
    }

    @Data
    public static class CardImport {
        private Long groupId;
        private Integer cardType;
        private Boolean dryRun;
        private List<CardSave> items;
    }

    @Data
    public static class QuestionImport {
        @JsonProperty("qType")
        private Integer qType;
        private Boolean dryRun;
        private List<QuestionSave> items;
    }

    @Data
    public static class TemplateSave {
        private String name;
        private List<TemplateItem> items;
        private Integer dailyQuestionCount;
        private Integer dailyCardCount;
        private Integer dailyProjectCardCount;
        private Integer dailyProjectQuestionCount;
        private Integer dayResetHour;
        private Integer status;
    }

    @Data
    public static class TemplateItem {
        private String name;
        private String icon;
        private String time;
        private Integer required;
    }
}
