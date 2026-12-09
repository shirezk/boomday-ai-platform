package com.marketing.generator.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.dto.WorkspaceMemberAddRequest;
import com.marketing.generator.dto.WorkspaceMemberCandidateVO;
import com.marketing.generator.dto.WorkspaceMemberVO;
import com.marketing.generator.entity.SysUser;
import com.marketing.generator.entity.Workspace;
import com.marketing.generator.entity.WorkspaceMember;
import com.marketing.generator.mapper.SysUserMapper;
import com.marketing.generator.mapper.WorkspaceMapper;
import com.marketing.generator.mapper.WorkspaceMemberMapper;
import com.marketing.generator.service.NotificationService;
import com.marketing.generator.service.WorkspaceMemberService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class WorkspaceMemberServiceImpl implements WorkspaceMemberService {

    private static final String ROLE_OWNER = "owner";
    private static final String ROLE_ADMIN = "admin";
    private static final String ROLE_MEMBER = "member";

    private final WorkspaceMemberMapper memberMapper;
    private final WorkspaceMapper workspaceMapper;
    private final SysUserMapper sysUserMapper;
    private final NotificationService notificationService;

    public WorkspaceMemberServiceImpl(WorkspaceMemberMapper memberMapper,
                                      WorkspaceMapper workspaceMapper,
                                      SysUserMapper sysUserMapper,
                                      NotificationService notificationService) {
        this.memberMapper = memberMapper;
        this.workspaceMapper = workspaceMapper;
        this.sysUserMapper = sysUserMapper;
        this.notificationService = notificationService;
    }

    @Override
    public List<WorkspaceMemberVO> list(Long workspaceId, Long operatorId) {
        requireManageable(workspaceId, operatorId);
        List<WorkspaceMember> members = memberMapper.selectList(new LambdaQueryWrapper<WorkspaceMember>()
                .eq(WorkspaceMember::getWorkspaceId, workspaceId)
                .orderByAsc(WorkspaceMember::getId));
        if (members.isEmpty()) {
            return new ArrayList<>();
        }
        List<Long> userIds = members.stream().map(WorkspaceMember::getUserId).collect(Collectors.toList());
        Map<Long, SysUser> users = sysUserMapper.selectBatchIds(userIds).stream()
                .collect(Collectors.toMap(SysUser::getId, Function.identity(), (a, b) -> a));
        return members.stream().map(m -> toVO(m, users.get(m.getUserId()))).collect(Collectors.toList());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public WorkspaceMemberVO add(Long workspaceId, Long operatorId, WorkspaceMemberAddRequest request) {
        Workspace workspace = requireManageable(workspaceId, operatorId);
        SysUser user = sysUserMapper.selectById(request.getUserId());
        if (user == null) {
            throw new BusinessException(404, "用户不存在");
        }
        String role = normalizeRole(request.getRole());
        Long exists = memberMapper.selectCount(new LambdaQueryWrapper<WorkspaceMember>()
                .eq(WorkspaceMember::getWorkspaceId, workspaceId)
                .eq(WorkspaceMember::getUserId, request.getUserId()));
        if (exists != null && exists > 0) {
            throw new BusinessException(409, "该用户已是空间成员");
        }
        Long activeCount = memberMapper.selectCount(new LambdaQueryWrapper<WorkspaceMember>()
                .eq(WorkspaceMember::getWorkspaceId, workspaceId)
                .eq(WorkspaceMember::getStatus, 1));
        int seatLimit = workspace.getSeatLimit() == null ? 1 : workspace.getSeatLimit();
        if (activeCount != null && activeCount >= seatLimit) {
            throw new BusinessException(400, "席位数已满（上限 " + seatLimit + "），请扩容后再添加成员");
        }

        WorkspaceMember member = new WorkspaceMember();
        member.setWorkspaceId(workspaceId);
        member.setUserId(request.getUserId());
        member.setRole(role);
        member.setStatus(1);
        memberMapper.insert(member);
        // 给被邀请人写入站内通知，便于其从消息中心进入工作空间
        notificationService.notifyWithBiz(request.getUserId(), "workspace", "已加入工作空间",
                "你已被邀请加入「" + workspace.getName() + "」工作空间，角色："
                        + (ROLE_ADMIN.equals(role) ? "管理员" : "成员") + "。",
                "workspace", workspaceId, false);
        return toVO(member, user);
    }

    @Override
    public List<WorkspaceMemberCandidateVO> searchCandidates(Long workspaceId, Long operatorId, String keyword) {
        requireManageable(workspaceId, operatorId);
        if (!StringUtils.hasText(keyword)) {
            return new ArrayList<>();
        }
        String kw = keyword.trim();
        List<Long> existingUserIds = memberMapper.selectList(new LambdaQueryWrapper<WorkspaceMember>()
                        .eq(WorkspaceMember::getWorkspaceId, workspaceId))
                .stream().map(WorkspaceMember::getUserId).collect(Collectors.toList());

        LambdaQueryWrapper<SysUser> wrapper = new LambdaQueryWrapper<SysUser>()
                .and(w -> w.like(SysUser::getUsername, kw)
                        .or().like(SysUser::getNickname, kw)
                        .or().like(SysUser::getEmail, kw))
                .eq(SysUser::getStatus, 1)
                .last("LIMIT 10");
        if (!existingUserIds.isEmpty()) {
            wrapper.notIn(SysUser::getId, existingUserIds);
        }
        return sysUserMapper.selectList(wrapper).stream().map(u -> {
            WorkspaceMemberCandidateVO vo = new WorkspaceMemberCandidateVO();
            vo.setUserId(u.getId());
            vo.setUsername(u.getUsername());
            vo.setNickname(u.getNickname());
            vo.setEmail(u.getEmail());
            return vo;
        }).collect(Collectors.toList());
    }

    @Override
    public void updateRole(Long workspaceId, Long memberId, Long operatorId, String role) {
        requireManageable(workspaceId, operatorId);
        WorkspaceMember member = requireMember(workspaceId, memberId);
        if (ROLE_OWNER.equals(member.getRole())) {
            throw new BusinessException(400, "空间所有者的角色不可修改");
        }
        WorkspaceMember update = new WorkspaceMember();
        update.setId(memberId);
        update.setRole(normalizeRole(role));
        memberMapper.updateById(update);
    }

    @Override
    public void remove(Long workspaceId, Long memberId, Long operatorId) {
        requireManageable(workspaceId, operatorId);
        WorkspaceMember member = requireMember(workspaceId, memberId);
        if (ROLE_OWNER.equals(member.getRole())) {
            throw new BusinessException(400, "空间所有者不可移除");
        }
        memberMapper.deleteById(memberId);
    }

    private Workspace requireManageable(Long workspaceId, Long operatorId) {
        Workspace workspace = workspaceMapper.selectById(workspaceId);
        if (workspace == null) {
            throw new BusinessException(404, "工作空间不存在");
        }
        if (workspace.getOwnerUserId() != null && workspace.getOwnerUserId().equals(operatorId)) {
            return workspace;
        }
        WorkspaceMember member = memberMapper.selectOne(new LambdaQueryWrapper<WorkspaceMember>()
                .eq(WorkspaceMember::getWorkspaceId, workspaceId)
                .eq(WorkspaceMember::getUserId, operatorId)
                .last("LIMIT 1"));
        if (member == null || !(ROLE_OWNER.equals(member.getRole()) || ROLE_ADMIN.equals(member.getRole()))) {
            throw new BusinessException(403, "仅空间所有者或管理员可管理成员");
        }
        if (member.getStatus() != null && member.getStatus() != 1) {
            throw new BusinessException(403, "成员已停用");
        }
        return workspace;
    }

    private WorkspaceMember requireMember(Long workspaceId, Long memberId) {
        WorkspaceMember member = memberMapper.selectById(memberId);
        if (member == null || !workspaceId.equals(member.getWorkspaceId())) {
            throw new BusinessException(404, "成员不存在");
        }
        return member;
    }

    private String normalizeRole(String role) {
        if (!StringUtils.hasText(role)) {
            return ROLE_MEMBER;
        }
        String normalized = role.trim().toLowerCase();
        if (ROLE_OWNER.equals(normalized)) {
            throw new BusinessException(400, "不可通过成员接口设置所有者角色");
        }
        if (!ROLE_ADMIN.equals(normalized) && !ROLE_MEMBER.equals(normalized)) {
            throw new BusinessException(400, "角色仅支持 admin/member");
        }
        return normalized;
    }

    private WorkspaceMemberVO toVO(WorkspaceMember member, SysUser user) {
        WorkspaceMemberVO vo = new WorkspaceMemberVO();
        vo.setId(member.getId());
        vo.setWorkspaceId(member.getWorkspaceId());
        vo.setUserId(member.getUserId());
        vo.setRole(member.getRole());
        vo.setStatus(member.getStatus());
        vo.setCreatedAt(member.getCreatedAt());
        if (user != null) {
            vo.setUsername(user.getUsername());
            vo.setNickname(user.getNickname());
        }
        return vo;
    }
}
