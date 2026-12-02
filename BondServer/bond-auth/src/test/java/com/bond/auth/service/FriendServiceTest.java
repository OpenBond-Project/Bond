package com.bond.auth.service;

import com.bond.auth.mapper.DeviceMapper;
import com.bond.auth.mapper.FriendBlockMapper;
import com.bond.auth.mapper.FriendRemarkMapper;
import com.bond.auth.mapper.FriendReportMapper;
import com.bond.auth.mapper.FriendshipMapper;
import com.bond.auth.mapper.UserMapper;
import com.bond.common.dto.FriendRequestDTO;
import com.bond.common.dto.UserSearchDTO;
import com.bond.common.entity.FriendBlock;
import com.bond.common.entity.FriendReport;
import com.bond.common.entity.Friendship;
import com.bond.common.entity.User;
import com.bond.common.exception.BusinessException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FriendServiceTest {

    @Mock FriendshipMapper friendshipMapper;
    @Mock UserMapper userMapper;
    @Mock DeviceMapper deviceMapper;
    @Mock FriendRemarkMapper friendRemarkMapper;
    @Mock FriendReportMapper friendReportMapper;
    @Mock FriendBlockMapper friendBlockMapper;
    @Mock ConfigService configService;
    @InjectMocks FriendService service;

    @Test
    void rejectedReverseRequestSwapsDirectionAndStoresMessage() {
        Long me = 1L;
        Long other = 2L;
        Friendship existing = new Friendship();
        existing.setId(10L);
        existing.setRequesterId(other);
        existing.setAddresseeId(me);
        existing.setStatus(2);

        when(userMapper.selectById(other)).thenReturn(user(other, "other"));
        when(friendshipMapper.selectOne(any())).thenReturn(null, existing);

        service.sendRequest(me, other, "  hi  ");

        assertEquals(me, existing.getRequesterId());
        assertEquals(other, existing.getAddresseeId());
        assertEquals(0, existing.getStatus());
        assertEquals("hi", existing.getMessage());
        verify(friendshipMapper).updateById(existing);
    }

    @Test
    void sendRequestRejectsWhenFriendLimitReached() {
        Long me = 1L;
        Long other = 2L;
        when(userMapper.selectById(other)).thenReturn(user(other, "other"));
        when(friendshipMapper.selectOne(any())).thenReturn(null);
        when(configService.getInt("friend.max_friends", 500)).thenReturn(500);
        when(friendshipMapper.selectCount(any())).thenReturn(500L);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.sendRequest(me, other, null));
        assertEquals(400, ex.getCode());
        verify(friendshipMapper, never()).insert(any(Friendship.class));
    }

    @Test
    void rejectRequestRejectsAlreadyAcceptedRequest() {
        Friendship accepted = new Friendship();
        accepted.setId(10L);
        accepted.setRequesterId(2L);
        accepted.setAddresseeId(1L);
        accepted.setStatus(1);
        when(friendshipMapper.selectById(10L)).thenReturn(accepted);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.rejectRequest(1L, 10L));
        assertEquals(400, ex.getCode());
        verify(friendshipMapper, never()).updateById(any(Friendship.class));
    }

    @Test
    void pendingRequestIncludesMessage() {
        Friendship pending = new Friendship();
        pending.setId(10L);
        pending.setRequesterId(2L);
        pending.setAddresseeId(1L);
        pending.setStatus(0);
        pending.setMessage("hello");
        when(friendshipMapper.selectList(any())).thenReturn(List.of(pending));
        when(userMapper.selectById(2L)).thenReturn(user(2L, "other"));

        List<FriendRequestDTO> result = service.getPendingRequests(1L);

        assertEquals(1, result.size());
        assertEquals("hello", result.get(0).getMessage());
    }

    @Test
    void searchExcludesSelfAndExistingFriend() {
        User me = user(1L, "me");
        User friend = user(2L, "friend");
        User stranger = user(3L, "stranger");
        when(userMapper.selectList(any())).thenReturn(List.of(me, friend, stranger));

        Friendship accepted = new Friendship();
        accepted.setRequesterId(1L);
        accepted.setAddresseeId(2L);
        accepted.setStatus(1);
        when(friendshipMapper.selectOne(any())).thenReturn(accepted, null, null);

        List<UserSearchDTO> result = service.searchUsers(1L, "str");

        assertEquals(1, result.size());
        assertEquals(3L, result.get(0).getId());
        assertTrue(result.stream().noneMatch(u -> u.getId().equals(1L)));
    }

    @Test
    void blockUserCreatesBlockedRelationAndKeepsFriendship() {
        when(userMapper.selectById(2L)).thenReturn(user(2L, "other"));
        when(friendBlockMapper.selectOne(any())).thenReturn(null);

        service.blockUser(1L, 2L);

        verify(friendBlockMapper).insert(any(FriendBlock.class));
    }

    @Test
    void unblockDeletesBlockOnlyAndKeepsFriendship() {
        when(friendBlockMapper.delete(any())).thenReturn(1);

        service.unblockUser(1L, 2L);

        verify(friendBlockMapper).delete(any());
        verifyNoInteractions(friendshipMapper);
    }

    @Test
    void setRemarkRejectsNonFriend() {
        when(friendshipMapper.selectOne(any())).thenReturn(null);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.setRemark(1L, 2L, "备注"));
        assertEquals(404, ex.getCode());
    }

    @Test
    void reportUserInsertsReport() {
        when(userMapper.selectById(2L)).thenReturn(user(2L, "other"));

        service.reportUser(1L, 2L, "spam");

        verify(friendReportMapper).insert(any(FriendReport.class));
    }

    private static User user(Long id, String username) {
        User user = new User();
        user.setId(id);
        user.setUsername(username);
        user.setNickname(username);
        return user;
    }
}
