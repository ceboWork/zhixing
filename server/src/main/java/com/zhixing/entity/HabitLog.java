package com.zhixing.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@TableName("habit_log")
public class HabitLog {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long userId;
    private Long habitItemId;
    private LocalDate bizDate;
    private Integer done;
    private LocalDateTime doneAt;
}
