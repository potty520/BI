package com.rbi.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

@Data
@TableName("rbi_plugin")
public class Plugin {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String name;
    private String body;
    private Integer enabled;
}
