package com.marketing.generator.service;

import com.marketing.generator.common.BusinessException;
import com.marketing.generator.entity.Workspace;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.marketing.generator.entity.WorkspaceMember;
import com.marketing.generator.mapper.WorkspaceMapper;
import com.marketing.generator.mapper.WorkspaceMemberMapper;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 工作空间：每个用户拥有一个默认空间，并支持创建多个空间（成员空间查询后续接入）。
 */
@Slf4j
@Service
public class WorkspaceService {

    private static final int NAME_MAX_LENGTH = 50;

    private final WorkspaceMapper workspaceMapper;
    private final WorkspaceMemberMapper workspaceMemberMapper;

    public WorkspaceService(WorkspaceMapper workspaceMapper,
                            WorkspaceMemberMapper workspaceMemberMapper) {
        this.workspaceMapper = workspaceMapper;
        this.workspaceMemberMapper = workspaceMemberMapper;
    }

    public Long defaultWorkspaceId(Long userId) {
        return ensureDefault(userId).getId();
    }

    public Workspace ensureDefault(Long userId) {
        if (userId == null) {
            return null;
        }
        Workspace existing = findByOwner(userId);
        if (existing != null) {
            return existing;
        }
        Workspace workspace = new Workspace();
        workspace.setName("默认空间-" + userId);
        workspace.setOwnerUserId(userId);
        workspace.setPlan("free");
        workspace.setSeatLimit(1);
        workspace.setStatus(1);
        try {
            workspaceMapper.insert(workspace);
            return workspace;
        } catch (DuplicateKeyException e) {
            Workspace concurrent = findByOwner(userId);
            if (concurrent != null) {
                return concurrent;
            }
            throw e;
        }
    }

    /**
     * 当前用户可见的工作空间列表：自己拥有的空间 + 已加入的团队空间。
     */
    public List<Workspace> listWorkspaces(Long userId) {
        if (userId == null) {
            return Collections.emptyList();
        }
        Map<Long, Workspace> merged = new LinkedHashMap<>();
        List<Workspace> owned = workspaceMapper.selectList(new LambdaQueryWrapper<Workspace>()
                .eq(Workspace::getOwnerUserId, userId)
                .orderByAsc(Workspace::getId));
        if (owned != null) {
            owned.forEach(workspace -> merged.put(workspace.getId(), workspace));
        }
        // 补齐已加入的团队空间，避免成员只能看到自己创建的空间
        List<WorkspaceMember> memberships = workspaceMemberMapper.selectList(
                new LambdaQueryWrapper<WorkspaceMember>()
                        .eq(WorkspaceMember::getUserId, userId)
                        .eq(WorkspaceMember::getStatus, 1));
        if (memberships != null && !memberships.isEmpty()) {
            List<Long> joinedIds = memberships.stream()
                    .map(WorkspaceMember::getWorkspaceId)
                    .filter(id -> id != null && !merged.containsKey(id))
                    .distinct()
                    .collect(Collectors.toList());
            if (!joinedIds.isEmpty()) {
                List<Workspace> joined = workspaceMapper.selectBatchIds(joinedIds);
                if (joined != null) {
                    joined.stream()
                            .filter(w -> w.getStatus() == null || w.getStatus() == 1)
                            .forEach(w -> merged.put(w.getId(), w));
                }
            }
        }
        return new ArrayList<>(merged.values());
    }

    /**
     * 创建新的工作空间，允许一人拥有多个空间。
     */
    @Transactional(rollbackFor = Exception.class)
    public Workspace createWorkspace(Long userId, String name) {
        if (userId == null) {
            throw new BusinessException(401, "请先登录");
        }
        String trimmed = name == null ? "" : name.trim();
        if (!StringUtils.hasText(trimmed)) {
            throw new BusinessException(400, "空间名称不能为空");
        }
        if (trimmed.length() > NAME_MAX_LENGTH) {
            throw new BusinessException(400, "空间名称不能超过" + NAME_MAX_LENGTH + "个字符");
        }
        Workspace workspace = new Workspace();
        workspace.setName(trimmed);
        workspace.setOwnerUserId(userId);
        workspace.setPlan("free");
        workspace.setSeatLimit(1);
        workspace.setStatus(1);
        workspaceMapper.insert(workspace);
        return workspace;
    }

    private Workspace findByOwner(Long userId) {
        return workspaceMapper.selectOne(new LambdaQueryWrapper<Workspace>()
                .eq(Workspace::getOwnerUserId, userId)
                .last("LIMIT 1"));
    }
}
