package com.marketing.generator.service;

import com.marketing.generator.dto.WorkspaceMemberAddRequest;
import com.marketing.generator.dto.WorkspaceMemberCandidateVO;
import com.marketing.generator.dto.WorkspaceMemberVO;

import java.util.List;

/**
 * B5 工作空间成员管理。仅提供成员维护能力，不改变既有查询的 user_id 过滤。
 */
public interface WorkspaceMemberService {

    List<WorkspaceMemberVO> list(Long workspaceId, Long operatorId);

    WorkspaceMemberVO add(Long workspaceId, Long operatorId, WorkspaceMemberAddRequest request);

    /**
     * 按邮箱/昵称/用户名搜索可邀请的用户，排除当前空间已有成员。
     */
    List<WorkspaceMemberCandidateVO> searchCandidates(Long workspaceId, Long operatorId, String keyword);

    void updateRole(Long workspaceId, Long memberId, Long operatorId, String role);

    void remove(Long workspaceId, Long memberId, Long operatorId);
}
