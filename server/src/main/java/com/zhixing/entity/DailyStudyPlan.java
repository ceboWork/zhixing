package com.zhixing.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@TableName("daily_study_plan")
public class DailyStudyPlan {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long userId;
    private LocalDate bizDate;
    private String questionIds;
    private String cardIds;
    private String projectQuestionIds;
    private String projectCardIds;
    /** 复习位 id（昨日自评「忘了/模糊」的重现题），其余为新学位 */
    private String questionReviewIds;
    private String cardReviewIds;
    private String projectQuestionReviewIds;
    private String projectCardReviewIds;
    private Integer questionTotal;
    private Integer questionDone;
    private Integer cardTotal;
    private Integer cardDone;
    private Integer projectQuestionTotal;
    private Integer projectQuestionDone;
    private Integer projectCardTotal;
    private Integer projectCardDone;
    private LocalDateTime updatedAt;
}
