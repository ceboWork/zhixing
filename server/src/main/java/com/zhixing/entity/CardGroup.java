package com.zhixing.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("card_group")
public class CardGroup {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long userId;
    private String direction;
    private String name;
    private String description;
    private Integer status;
    private Long updatedBy;
    private LocalDateTime createdAt;
}
