package com.bond.auth.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.bond.auth.mapper.DeviceMapper;
import com.bond.auth.mapper.FriendRemarkMapper;
import com.bond.auth.mapper.FriendReportMapper;
import com.bond.auth.mapper.FriendshipMapper;
import com.bond.auth.mapper.UserMapper;
import com.bond.common.dto.FriendDTO;
import com.bond.common.dto.FriendRequestDTO;
import com.bond.common.dto.UserSearchDTO;
import com.bond.common.entity.Device;
import com.bond.common.entity.FriendRemark;
import com.bond.common.entity.FriendReport;
import com.bond.common.entity.Friendship;
import com.bond.common.entity.User;
import com.bond.common.exception.BusinessException;
import com.bond.common.utils.SnowflakeId;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class FriendService {

    private final FriendshipMapper friendshipMapper;
    private final UserMapper userMapper;
    private final DeviceMapper deviceMapper;
    private final FriendRemarkMapper friendRemarkMapper;
    private final FriendReportMapper friendReportMapper;
    private final ConfigService configService;

    private static final int STATUS_PENDING = 0;
    private static final int STATUS_ACCEPTED = 1;
    private static final int STATUS_REJECTED = 2;
    private static final int STATUS_BLOCKED = 3;

    public void sendRequest(Long fromUserId, Long toUserId, String message) {
        if (fromUserId.equals(toUserId)) {
            throw new BusinessException(400, "不能添加自己为好友");
        }
        User target = userMapper.selectById(toUserId);
        if (target == null) throw new BusinessException(404, "用户不存在");

        String normalizedMessage = normalizeMessage(message);

        // Check if friendship already exists (either direction)
        Friendship existing = findFriendship(fromUserId, toUserId);
        if (existing != null) {
            if (existing.getStatus() == STATUS_ACCEPTED) {
                throw new BusinessException(400, "已经是好友");
            }
            if (existing.getStatus() == STATUS_PENDING) {
                throw new BusinessException(400, "已发送过好友请求");
            }
            if (existing.getStatus() == STATUS_BLOCKED) {
                throw new BusinessException(400, "无法添加该用户");
            }
            // If rejected, allow re-request by updating. 反向请求必须交换方向，
            // 否则请求会落在错误一方的待处理列表里。
            if (!existing.getRequesterId().equals(fromUserId)) {
                existing.setRequesterId(fromUserId);
                existing.setAddresseeId(toUserId);
            }
            existing.setStatus(STATUS_PENDING);
            existing.setMessage(normalizedMessage);
            existing.setUpdatedAt(LocalDateTime.now());
            friendshipMapper.updateById(existing);
            return;
        }

        ensureFriendLimit(fromUserId);

        Friendship f = new Friendship();
        f.setId(SnowflakeId.nextId());
        f.setRequesterId(fromUserId);
        f.setAddresseeId(toUserId);
        f.setStatus(STATUS_PENDING);
        f.setMessage(normalizedMessage);
        friendshipMapper.insert(f);
    }

    public void acceptRequest(Long userId, Long friendshipId) {
        Friendship f = friendshipMapper.selectById(friendshipId);
        if (f == null || !f.getAddresseeId().equals(userId)) {
            throw new BusinessException(404, "好友请求不存在");
        }
        if (f.getStatus() != STATUS_PENDING) {
            throw new BusinessException(400, "该请求已处理");
        }
        ensureFriendLimit(userId);
        ensureFriendLimit(f.getRequesterId());
        f.setStatus(STATUS_ACCEPTED);
        f.setUpdatedAt(LocalDateTime.now());
        friendshipMapper.updateById(f);
    }

    public void rejectRequest(Long userId, Long friendshipId) {
        Friendship f = friendshipMapper.selectById(friendshipId);
        if (f == null || !f.getAddresseeId().equals(userId)) {
            throw new BusinessException(404, "好友请求不存在");
        }
        if (f.getStatus() != STATUS_PENDING) {
            throw new BusinessException(400, "该请求已处理");
        }
        f.setStatus(STATUS_REJECTED);
        f.setUpdatedAt(LocalDateTime.now());
        friendshipMapper.updateById(f);
    }

    public List<FriendRequestDTO> getPendingRequests(Long userId) {
        List<Friendship> list = friendshipMapper.selectList(
                new LambdaQueryWrapper<Friendship>()
                        .eq(Friendship::getAddresseeId, userId)
                        .eq(Friendship::getStatus, STATUS_PENDING)
                        .orderByDesc(Friendship::getCreatedAt));

        return list.stream().map(f -> {
            User sender = userMapper.selectById(f.getRequesterId());
            FriendRequestDTO dto = new FriendRequestDTO();
            dto.setId(f.getId());
            dto.setFromUserId(f.getRequesterId());
            dto.setFromUsername(sender != null ? sender.getUsername() : "");
            dto.setFromNickname(sender != null ? sender.getNickname() : "");
            dto.setMessage(f.getMessage());
            dto.setStatus(f.getStatus());
            dto.setCreatedAt(f.getCreatedAt() != null
                    ? f.getCreatedAt().atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli() : null);
            return dto;
        }).collect(Collectors.toList());
    }

    public List<FriendRequestDTO> getSentRequests(Long userId) {
        List<Friendship> list = friendshipMapper.selectList(
                new LambdaQueryWrapper<Friendship>()
                        .eq(Friendship::getRequesterId, userId)
                        .eq(Friendship::getStatus, STATUS_PENDING)
                        .orderByDesc(Friendship::getCreatedAt));

        return list.stream().map(f -> {
            User target = userMapper.selectById(f.getAddresseeId());
            FriendRequestDTO dto = new FriendRequestDTO();
            dto.setId(f.getId());
            dto.setFromUserId(userId);
            dto.setToUserId(f.getAddresseeId());
            dto.setToUsername(target != null ? target.getUsername() : "");
            dto.setToNickname(target != null ? target.getNickname() : "");
            dto.setMessage(f.getMessage());
            dto.setStatus(f.getStatus());
            dto.setCreatedAt(f.getCreatedAt() != null
                    ? f.getCreatedAt().atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli() : null);
            return dto;
        }).collect(Collectors.toList());
    }

    public List<FriendDTO> getFriends(Long userId) {
        // Get all accepted friendships (both directions)
        List<Friendship> asRequester = friendshipMapper.selectList(
                new LambdaQueryWrapper<Friendship>()
                        .eq(Friendship::getRequesterId, userId)
                        .eq(Friendship::getStatus, STATUS_ACCEPTED));
        List<Friendship> asAddressee = friendshipMapper.selectList(
                new LambdaQueryWrapper<Friendship>()
                        .eq(Friendship::getAddresseeId, userId)
                        .eq(Friendship::getStatus, STATUS_ACCEPTED));

        List<FriendDTO> result = new ArrayList<>();
        for (Friendship f : asRequester) {
            User u = userMapper.selectById(f.getAddresseeId());
            if (u != null) result.add(toFriendDTO(userId, u, f));
        }
        for (Friendship f : asAddressee) {
            User u = userMapper.selectById(f.getRequesterId());
            if (u != null) result.add(toFriendDTO(userId, u, f));
        }
        return result;
    }

    public void removeFriend(Long userId, Long friendUserId) {
        Friendship f = findFriendship(userId, friendUserId);
        if (f == null || f.getStatus() != STATUS_ACCEPTED) {
            throw new BusinessException(404, "好友关系不存在");
        }
        friendshipMapper.deleteById(f.getId());
    }

    public void blockUser(Long userId, Long targetUserId) {
        if (userId.equals(targetUserId)) {
            throw new BusinessException(400, "不能拉黑自己");
        }
        User target = userMapper.selectById(targetUserId);
        if (target == null) throw new BusinessException(404, "用户不存在");

        Friendship existing = findFriendship(userId, targetUserId);
        if (existing == null) {
            Friendship f = new Friendship();
            f.setId(SnowflakeId.nextId());
            f.setRequesterId(userId);
            f.setAddresseeId(targetUserId);
            f.setStatus(STATUS_BLOCKED);
            friendshipMapper.insert(f);
            return;
        }

        // 拉黑是“当前用户 -> 目标用户”的单向关系；覆盖原好友/申请方向。
        existing.setRequesterId(userId);
        existing.setAddresseeId(targetUserId);
        existing.setStatus(STATUS_BLOCKED);
        existing.setMessage(null);
        existing.setUpdatedAt(LocalDateTime.now());
        friendshipMapper.updateById(existing);
    }

    public void unblockUser(Long userId, Long targetUserId) {
        Friendship f = friendshipMapper.selectOne(
                new LambdaQueryWrapper<Friendship>()
                        .eq(Friendship::getRequesterId, userId)
                        .eq(Friendship::getAddresseeId, targetUserId)
                        .eq(Friendship::getStatus, STATUS_BLOCKED));
        if (f == null) throw new BusinessException(404, "未拉黑该用户");
        friendshipMapper.deleteById(f.getId());
    }

    public List<UserSearchDTO> getBlockedUsers(Long userId) {
        return friendshipMapper.selectList(
                        new LambdaQueryWrapper<Friendship>()
                                .eq(Friendship::getRequesterId, userId)
                                .eq(Friendship::getStatus, STATUS_BLOCKED)
                                .orderByDesc(Friendship::getUpdatedAt))
                .stream()
                .map(f -> userMapper.selectById(f.getAddresseeId()))
                .filter(u -> u != null)
                .map(this::toUserSearchDTO)
                .collect(Collectors.toList());
    }

    @Transactional
    public void setRemark(Long userId, Long friendUserId, String remark) {
        if (!areFriends(userId, friendUserId)) {
            throw new BusinessException(404, "好友关系不存在");
        }
        String normalized = remark == null ? "" : remark.trim();
        if (normalized.length() > 50) {
            throw new BusinessException(400, "备注不能超过 50 字");
        }

        friendRemarkMapper.delete(new LambdaQueryWrapper<FriendRemark>()
                .eq(FriendRemark::getUserId, userId)
                .eq(FriendRemark::getFriendUserId, friendUserId));
        if (normalized.isEmpty()) return;

        FriendRemark r = new FriendRemark();
        r.setUserId(userId);
        r.setFriendUserId(friendUserId);
        r.setRemark(normalized);
        r.setUpdatedAt(LocalDateTime.now());
        friendRemarkMapper.insert(r);
    }

    public void reportUser(Long userId, Long targetUserId, String reason) {
        if (userId.equals(targetUserId)) {
            throw new BusinessException(400, "不能举报自己");
        }
        if (userMapper.selectById(targetUserId) == null) {
            throw new BusinessException(404, "用户不存在");
        }
        String normalized = reason == null ? "" : reason.trim();
        if (normalized.isEmpty() || normalized.length() > 500) {
            throw new BusinessException(400, "举报原因需为 1-500 字");
        }

        FriendReport report = new FriendReport();
        report.setId(SnowflakeId.nextId());
        report.setReporterId(userId);
        report.setTargetUserId(targetUserId);
        report.setReason(normalized);
        report.setCreatedAt(LocalDateTime.now());
        friendReportMapper.insert(report);
    }

    public boolean areFriends(Long userId1, Long userId2) {
        Friendship f = findFriendship(userId1, userId2);
        return f != null && f.getStatus() == STATUS_ACCEPTED;
    }

    public List<UserSearchDTO> searchUsers(Long currentUserId, String keyword) {
        String normalized = keyword == null ? "" : keyword.trim();
        if (normalized.isEmpty()) return List.of();

        return userMapper.selectList(
                new LambdaQueryWrapper<User>()
                        .and(w -> w
                                .like(User::getUsername, normalized)
                                .or()
                                .like(User::getNickname, normalized))
                        .last("LIMIT 50"))
                .stream()
                .filter(u -> !u.getId().equals(currentUserId))
                .filter(u -> {
                    Friendship f = findFriendship(currentUserId, u.getId());
                    return f == null || (f.getStatus() != STATUS_ACCEPTED && f.getStatus() != STATUS_BLOCKED);
                })
                .limit(20)
                .map(this::toUserSearchDTO)
                .collect(Collectors.toList());
    }

    private UserSearchDTO toUserSearchDTO(User u) {
        UserSearchDTO dto = new UserSearchDTO();
        dto.setId(u.getId());
        dto.setUsername(u.getUsername());
        dto.setNickname(u.getNickname());
        dto.setAvatarUrl(u.getAvatarUrl());
        return dto;
    }

    private static String normalizeMessage(String message) {
        if (message == null) return null;
        String trimmed = message.trim();
        if (trimmed.isEmpty()) return null;
        if (trimmed.length() > 200) {
            throw new BusinessException(400, "好友申请留言不能超过 200 字");
        }
        return trimmed;
    }

    private void ensureFriendLimit(Long userId) {
        int maxFriends = configService.getInt("friend.max_friends", 500);
        long count = friendshipMapper.selectCount(
                new LambdaQueryWrapper<Friendship>()
                        .eq(Friendship::getStatus, STATUS_ACCEPTED)
                        .and(w -> w.eq(Friendship::getRequesterId, userId)
                                .or()
                                .eq(Friendship::getAddresseeId, userId)));
        if (count >= maxFriends) {
            throw new BusinessException(400, "好友数已达上限");
        }
    }

    private Friendship findFriendship(Long userId1, Long userId2) {
        Friendship f = friendshipMapper.selectOne(
                new LambdaQueryWrapper<Friendship>()
                        .eq(Friendship::getRequesterId, userId1)
                        .eq(Friendship::getAddresseeId, userId2));
        if (f != null) return f;
        return friendshipMapper.selectOne(
                new LambdaQueryWrapper<Friendship>()
                        .eq(Friendship::getRequesterId, userId2)
                        .eq(Friendship::getAddresseeId, userId1));
    }

    private FriendDTO toFriendDTO(Long viewerId, User u, Friendship f) {
        FriendDTO dto = new FriendDTO();
        dto.setId(f.getId());
        dto.setUserId(u.getId());
        dto.setUsername(u.getUsername());
        dto.setNickname(u.getNickname());
        dto.setAvatarUrl(u.getAvatarUrl());
        FriendRemark remark = friendRemarkMapper.selectOne(
                new LambdaQueryWrapper<FriendRemark>()
                        .eq(FriendRemark::getUserId, viewerId)
                        .eq(FriendRemark::getFriendUserId, u.getId()));
        dto.setRemark(remark != null ? remark.getRemark() : null);
        dto.setStatus(f.getStatus());
        dto.setCreatedAt(f.getCreatedAt() != null
                ? f.getCreatedAt().atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli() : null);

        long onlineCount = deviceMapper.selectCount(
                new LambdaQueryWrapper<Device>()
                        .eq(Device::getUserId, u.getId())
                        .eq(Device::getIsOnline, true));
        dto.setOnline(onlineCount > 0);

        return dto;
    }
}
