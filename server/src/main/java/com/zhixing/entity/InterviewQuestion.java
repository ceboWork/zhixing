package com.zhixing.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("interview_question")
public class InterviewQuestion {

    public static final int TYPE_INTERVIEW = 0;
    public static final int TYPE_SCENARIO = 1;

    @TableId(type = IdType.AUTO)
    private Long id;
    private String direction;
    /** 0 面试题 / 1 项目场景题；JsonProperty 固定名，避免 getQType 被 Jackson 误读为 qtype */
    @JsonProperty("qType")
    private Integer qType;
    private String category;
    private String subCategory;
    private String title;
    private String answer;
    /** 场景题附加解析：常见追问、踩坑点，每行一条 */
    private String followups;
    private String pitfalls;
    private String difficulty;
    private Integer status;
    private Long updatedBy;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
