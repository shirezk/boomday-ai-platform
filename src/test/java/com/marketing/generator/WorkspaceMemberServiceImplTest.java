package com.marketing.generator;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.dto.WorkspaceMemberAddRequest;
import com.marketing.generator.dto.WorkspaceMemberVO;
import com.marketing.generator.entity.SysUser;
import com.marketing.generator.entity.Workspace;
import com.marketing.generator.entity.WorkspaceMember;
import com.marketing.generator.mapper.SysUserMapper;
import com.marketing.generator.mapper.WorkspaceMapper;
import com.marketing.generator.mapper.WorkspaceMemberMapper;
import com.marketing.generator.service.NotificationService;
import com.marketing.generator.service.impl.WorkspaceMemberServiceImpl;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class WorkspaceMemberServiceImplTest {

    @Mock
    private WorkspaceMemberMapper memberMapper;
    @Mock
    private WorkspaceMapper workspaceMapper;
    @Mock
    private SysUserMapper sysUserMapper;
    @Mock
    private NotificationService notificationService;

    private WorkspaceMemberServiceImpl service;

    @BeforeAll
    static void initTableInfo() {
        MybatisConfiguration cfg = new MybatisConfiguration();
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(cfg, "");
        assistant.setCurrentNamespace("test");
        TableInfoHelper.initTableInfo(assistant, WorkspaceMember.class);
        TableInfoHelper.initTableInfo(assistant, Workspace.class);
    }

    @BeforeEach
    void setUp() {
        service = new WorkspaceMemberServiceImpl(memberMapper, workspaceMapper, sysUserMapper,
                notificationService);
    }

    private Workspace workspace(Long id, Long ownerId, int seatLimit) {
        Workspace w = new Workspace();
        w.setId(id);
        w.setOwnerUserId(ownerId);
        w.setSeatLimit(seatLimit);
        w.setStatus(1);
        return w;
    }

    private WorkspaceMember member(Long id, Long workspaceId, Long userId, String role) {
        WorkspaceMember m = new WorkspaceMember();
        m.setId(id);
        m.setWorkspaceId(workspaceId);
        m.setUserId(userId);
        m.setRole(role);
        m.setStatus(1);
        return m;
    }

    private SysUser user(Long id, String username) {
        SysUser u = new SysUser();
        u.setId(id);
        u.setUsername(username);
        u.setNickname(username + "-nick");
        return u;
    }

    @Test
    void list_owner_seesMembersWithUsernames() {
        when(workspaceMapper.selectById(1L)).thenReturn(workspace(1L, 10L, 5));
        when(memberMapper.selectList(any())).thenReturn(List.of(
                member(1L, 1L, 10L, "owner"),
                member(2L, 1L, 11L, "member")));
        when(sysUserMapper.selectBatchIds(anyList())).thenReturn(List.of(user(10L, "alice"), user(11L, "bob")));

        List<WorkspaceMemberVO> result = service.list(1L, 10L);

        assertEquals(2, result.size());
        assertEquals("alice", result.get(0).getUsername());
        assertEquals("bob", result.get(1).getUsername());
    }

    @Test
    void list_stranger_throws403() {
        when(workspaceMapper.selectById(1L)).thenReturn(workspace(1L, 10L, 5));
        when(memberMapper.selectOne(any())).thenReturn(null);

        BusinessException ex = assertThrows(BusinessException.class, () -> service.list(1L, 99L));
        assertEquals(403, ex.getCode());
    }

    @Test
    void list_workspaceNotFound_throws404() {
        when(workspaceMapper.selectById(1L)).thenReturn(null);

        BusinessException ex = assertThrows(BusinessException.class, () -> service.list(1L, 10L));
        assertEquals(404, ex.getCode());
    }

    @Test
    void add_success_defaultsToMember() {
        when(workspaceMapper.selectById(1L)).thenReturn(workspace(1L, 10L, 5));
        when(sysUserMapper.selectById(11L)).thenReturn(user(11L, "bob"));
        when(memberMapper.selectCount(any())).thenReturn(0L);

        WorkspaceMemberAddRequest req = new WorkspaceMemberAddRequest();
        req.setUserId(11L);
        WorkspaceMemberVO vo = service.add(1L, 10L, req);

        assertEquals("member", vo.getRole());
        assertEquals("bob", vo.getUsername());
        ArgumentCaptor<WorkspaceMember> captor = ArgumentCaptor.forClass(WorkspaceMember.class);
        verify(memberMapper).insert(captor.capture());
        assertEquals(1, captor.getValue().getStatus());
    }

    @Test
    void add_duplicateMember_throws409() {
        when(workspaceMapper.selectById(1L)).thenReturn(workspace(1L, 10L, 5));
        when(sysUserMapper.selectById(11L)).thenReturn(user(11L, "bob"));
        when(memberMapper.selectCount(any())).thenReturn(1L);

        WorkspaceMemberAddRequest req = new WorkspaceMemberAddRequest();
        req.setUserId(11L);
        BusinessException ex = assertThrows(BusinessException.class, () -> service.add(1L, 10L, req));
        assertEquals(409, ex.getCode());
        verify(memberMapper, never()).insert(any(WorkspaceMember.class));
    }

    @Test
    void add_seatLimitReached_throws400() {
        when(workspaceMapper.selectById(1L)).thenReturn(workspace(1L, 10L, 1));
        when(sysUserMapper.selectById(11L)).thenReturn(user(11L, "bob"));
        when(memberMapper.selectCount(any())).thenReturn(0L, 1L);

        WorkspaceMemberAddRequest req = new WorkspaceMemberAddRequest();
        req.setUserId(11L);
        BusinessException ex = assertThrows(BusinessException.class, () -> service.add(1L, 10L, req));
        assertEquals(400, ex.getCode());
    }

    @Test
    void add_userNotFound_throws404() {
        when(workspaceMapper.selectById(1L)).thenReturn(workspace(1L, 10L, 5));
        when(sysUserMapper.selectById(11L)).thenReturn(null);

        WorkspaceMemberAddRequest req = new WorkspaceMemberAddRequest();
        req.setUserId(11L);
        BusinessException ex = assertThrows(BusinessException.class, () -> service.add(1L, 10L, req));
        assertEquals(404, ex.getCode());
    }

    @Test
    void add_ownerRole_throws400() {
        when(workspaceMapper.selectById(1L)).thenReturn(workspace(1L, 10L, 5));
        when(sysUserMapper.selectById(11L)).thenReturn(user(11L, "bob"));

        WorkspaceMemberAddRequest req = new WorkspaceMemberAddRequest();
        req.setUserId(11L);
        req.setRole("owner");
        BusinessException ex = assertThrows(BusinessException.class, () -> service.add(1L, 10L, req));
        assertEquals(400, ex.getCode());
    }

    @Test
    void updateRole_success() {
        when(workspaceMapper.selectById(1L)).thenReturn(workspace(1L, 10L, 5));
        when(memberMapper.selectById(2L)).thenReturn(member(2L, 1L, 11L, "member"));

        service.updateRole(1L, 2L, 10L, "admin");

        ArgumentCaptor<WorkspaceMember> captor = ArgumentCaptor.forClass(WorkspaceMember.class);
        verify(memberMapper).updateById(captor.capture());
        assertEquals("admin", captor.getValue().getRole());
    }

    @Test
    void updateRole_ownerRole_throws400() {
        when(workspaceMapper.selectById(1L)).thenReturn(workspace(1L, 10L, 5));
        when(memberMapper.selectById(1L)).thenReturn(member(1L, 1L, 10L, "owner"));

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.updateRole(1L, 1L, 10L, "member"));
        assertEquals(400, ex.getCode());
    }

    @Test
    void updateRole_memberFromOtherWorkspace_throws404() {
        when(workspaceMapper.selectById(1L)).thenReturn(workspace(1L, 10L, 5));
        when(memberMapper.selectById(2L)).thenReturn(member(2L, 2L, 11L, "member"));

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.updateRole(1L, 2L, 10L, "admin"));
        assertEquals(404, ex.getCode());
    }

    @Test
    void remove_owner_throws400() {
        when(workspaceMapper.selectById(1L)).thenReturn(workspace(1L, 10L, 5));
        when(memberMapper.selectById(1L)).thenReturn(member(1L, 1L, 10L, "owner"));

        BusinessException ex = assertThrows(BusinessException.class, () -> service.remove(1L, 1L, 10L));
        assertEquals(400, ex.getCode());
        verify(memberMapper, never()).deleteById(any(Long.class));
    }

    @Test
    void remove_success() {
        when(workspaceMapper.selectById(1L)).thenReturn(workspace(1L, 10L, 5));
        when(memberMapper.selectById(2L)).thenReturn(member(2L, 1L, 11L, "member"));

        service.remove(1L, 2L, 10L);

        verify(memberMapper).deleteById(2L);
    }

    @Test
    void list_adminMember_canManage() {
        when(workspaceMapper.selectById(1L)).thenReturn(workspace(1L, 10L, 5));
        when(memberMapper.selectOne(any())).thenReturn(member(3L, 1L, 12L, "admin"));
        when(memberMapper.selectList(any())).thenReturn(List.of());
        when(sysUserMapper.selectBatchIds(anyList())).thenReturn(List.of());

        assertEquals(0, service.list(1L, 12L).size());
    }
}
