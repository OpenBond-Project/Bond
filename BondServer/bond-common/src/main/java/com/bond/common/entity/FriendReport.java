package com.bond.common.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("friend_reports")
public class FriendReport {
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;
    private Long reporterId;
    private Long targetUserId;
    private String reason;
    private LocalDateTime createdAt;
}
