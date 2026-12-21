package com.zhixing.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("schedule_template")
public class ScheduleTemplate {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String name;
    private String items;
    private Integer dailyQuestionCount;
    private Integer dailyCardCount;
    private Integer dailyProjectCardCount;
    private Integer dailyProjectQuestionCount;
    private Integer dayResetHour;
    private Integer isDefault;
    private Integer status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
