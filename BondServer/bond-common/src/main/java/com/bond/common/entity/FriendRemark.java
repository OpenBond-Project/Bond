package com.bond.common.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("friend_remarks")
public class FriendRemark {
    private Long userId;
    private Long friendUserId;
    private String remark;
    private LocalDateTime updatedAt;
}
