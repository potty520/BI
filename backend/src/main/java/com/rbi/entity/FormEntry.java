package com.rbi.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.util.Date;

@Data
@TableName("rbi_form_entry")
public class FormEntry {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long formId;
    private String status;
    private String payloadJson;
    private String submitter;
    private String reviewer;
    private String remark;
    private Date createTime;
}
