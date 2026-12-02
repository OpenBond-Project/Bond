package com.bond.common.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 单向拉黑关系：blocker 拉黑 blocked。
 * 与 friendships 分离，避免拉黑覆盖好友关系；解除拉黑后好友关系仍在。
 */
@Data
@TableName("friend_blocks")
public class FriendBlock {
    private Long blockerId;
    private Long blockedId;
    private LocalDateTime createdAt;
}
