package com.bond.auth.controller;

import com.bond.auth.service.FriendService;
import com.bond.common.dto.FriendDTO;
import com.bond.common.dto.FriendRequestDTO;
import com.bond.common.dto.Result;
import com.bond.common.dto.UserSearchDTO;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/friends")
@RequiredArgsConstructor
public class FriendController {

    private final FriendService friendService;

    @PostMapping("/request")
    public Result<Void> sendRequest(@RequestHeader("X-User-Id") Long userId,
                                    @RequestBody SendRequest req) {
        friendService.sendRequest(userId, req.getToUserId(), req.getMessage());
        return Result.ok();
    }

    @GetMapping("/requests")
    public Result<List<FriendRequestDTO>> getRequests(@RequestHeader("X-User-Id") Long userId) {
        return Result.ok(friendService.getPendingRequests(userId));
    }

    @GetMapping("/requests/sent")
    public Result<List<FriendRequestDTO>> getSentRequests(@RequestHeader("X-User-Id") Long userId) {
        return Result.ok(friendService.getSentRequests(userId));
    }

    @PostMapping("/requests/{id}/accept")
    public Result<Void> accept(@RequestHeader("X-User-Id") Long userId,
                               @PathVariable Long id) {
        friendService.acceptRequest(userId, id);
        return Result.ok();
    }

    @PostMapping("/requests/{id}/reject")
    public Result<Void> reject(@RequestHeader("X-User-Id") Long userId,
                               @PathVariable Long id) {
        friendService.rejectRequest(userId, id);
        return Result.ok();
    }

    @GetMapping
    public Result<List<FriendDTO>> listFriends(@RequestHeader("X-User-Id") Long userId) {
        return Result.ok(friendService.getFriends(userId));
    }

    @DeleteMapping("/{friendUserId}")
    public Result<Void> remove(@RequestHeader("X-User-Id") Long userId,
                               @PathVariable Long friendUserId) {
        friendService.removeFriend(userId, friendUserId);
        return Result.ok();
    }

    @GetMapping("/search")
    public Result<List<UserSearchDTO>> search(@RequestHeader("X-User-Id") Long userId,
                                              @RequestParam String q) {
        return Result.ok(friendService.searchUsers(userId, q));
    }

    @PostMapping("/{friendUserId}/block")
    public Result<Void> block(@RequestHeader("X-User-Id") Long userId,
                              @PathVariable Long friendUserId) {
        friendService.blockUser(userId, friendUserId);
        return Result.ok();
    }

    @DeleteMapping("/{friendUserId}/block")
    public Result<Void> unblock(@RequestHeader("X-User-Id") Long userId,
                                @PathVariable Long friendUserId) {
        friendService.unblockUser(userId, friendUserId);
        return Result.ok();
    }

    @GetMapping("/blocked")
    public Result<List<UserSearchDTO>> blocked(@RequestHeader("X-User-Id") Long userId) {
        return Result.ok(friendService.getBlockedUsers(userId));
    }

    @PutMapping("/{friendUserId}/remark")
    public Result<Void> setRemark(@RequestHeader("X-User-Id") Long userId,
                                  @PathVariable Long friendUserId,
                                  @RequestBody RemarkRequest req) {
        friendService.setRemark(userId, friendUserId, req.getRemark());
        return Result.ok();
    }

    @PostMapping("/{friendUserId}/report")
    public Result<Void> report(@RequestHeader("X-User-Id") Long userId,
                               @PathVariable Long friendUserId,
                               @RequestBody ReportRequest req) {
        friendService.reportUser(userId, friendUserId, req.getReason());
        return Result.ok();
    }

    @Data
    static class SendRequest {
        private Long toUserId;
        private String message;
    }

    @Data
    static class RemarkRequest {
        private String remark;
    }

    @Data
    static class ReportRequest {
        private String reason;
    }
}
