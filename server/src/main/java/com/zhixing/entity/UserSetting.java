package com.zhixing.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("user_setting")
public class UserSetting {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long userId;
    private Integer dailyQuestionCount;
    private Integer dailyCardCount;
    private Integer dailyProjectCardCount;
    private Integer dailyProjectQuestionCount;
    private Integer dayResetHour;
    private Long templateId;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
