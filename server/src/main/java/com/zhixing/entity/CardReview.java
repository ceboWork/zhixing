package com.zhixing.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@TableName("card_review")
public class CardReview {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long userId;
    private Long cardId;
    private LocalDate bizDate;
    private Integer grade;
    private Integer intervalDays;
    private LocalDate dueDate;
    private Integer round;
    private LocalDateTime reviewedAt;
}
