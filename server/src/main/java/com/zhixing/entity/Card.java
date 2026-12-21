package com.zhixing.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("card")
public class Card {

    public static final int TYPE_MEMORY = 0;
    public static final int TYPE_PROJECT = 1;

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long groupId;
    private Long userId;
    /** 0 记忆卡 / 1 项目卡 */
    private Integer cardType;
    private String front;
    private String back;
    /** 项目卡五段：背景 / 我的职责 / 方案 / 难点与取舍 / 结果 */
    private String projBackground;
    private String projDuty;
    private String projSolution;
    private String projTradeoff;
    private String projResult;
    private String tags;
    private Integer status;
    private Long updatedBy;
    private LocalDateTime createdAt;
}
