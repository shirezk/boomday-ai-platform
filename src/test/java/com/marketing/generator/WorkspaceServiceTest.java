package com.marketing.generator;

import com.marketing.generator.entity.Workspace;
import com.marketing.generator.mapper.WorkspaceMapper;
import com.marketing.generator.mapper.WorkspaceMemberMapper;
import com.marketing.generator.service.WorkspaceService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class WorkspaceServiceTest {

    @Mock
    private WorkspaceMapper workspaceMapper;
    @Mock
    private WorkspaceMemberMapper workspaceMemberMapper;

    private WorkspaceService service;

    @BeforeEach
    void setUp() {
        service = new WorkspaceService(workspaceMapper, workspaceMemberMapper);
    }

    @Test
    void returnsExistingDefaultWorkspace() {
        Workspace workspace = new Workspace();
        workspace.setId(8L);
        workspace.setOwnerUserId(10L);
        when(workspaceMapper.selectOne(any())).thenReturn(workspace);

        assertEquals(8L, service.defaultWorkspaceId(10L));
        verify(workspaceMapper, never()).insert(any(Workspace.class));
    }

    @Test
    void createsDefaultWorkspaceWhenMissing() {
        when(workspaceMapper.selectOne(any())).thenReturn(null);
        when(workspaceMapper.insert(any(Workspace.class))).thenAnswer(invocation -> {
            ((Workspace) invocation.getArgument(0)).setId(9L);
            return 1;
        });

        assertEquals(9L, service.defaultWorkspaceId(10L));

        ArgumentCaptor<Workspace> captor = ArgumentCaptor.forClass(Workspace.class);
        verify(workspaceMapper).insert(captor.capture());
        assertEquals(10L, captor.getValue().getOwnerUserId());
        assertEquals("free", captor.getValue().getPlan());
        assertEquals(1, captor.getValue().getSeatLimit());
    }
}
