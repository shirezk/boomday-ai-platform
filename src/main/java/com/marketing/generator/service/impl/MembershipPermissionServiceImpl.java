package com.marketing.generator.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.marketing.generator.entity.MembershipPermission;
import com.marketing.generator.mapper.MembershipPermissionMapper;
import com.marketing.generator.service.MembershipPermissionService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Slf4j
@Service
public class MembershipPermissionServiceImpl
        extends ServiceImpl<MembershipPermissionMapper, MembershipPermission>
        implements MembershipPermissionService {

    @Override
    public List<String> getPermissionCodesByLevel(Integer level) {
        if (level == null) {
            return Collections.emptyList();
        }
        List<MembershipPermission> list = list(new LambdaQueryWrapper<MembershipPermission>()
                .eq(MembershipPermission::getMembershipLevel, level));
        if (list == null || list.isEmpty()) {
            return Collections.emptyList();
        }
        return list.stream()
                .map(MembershipPermission::getPermissionCode)
                .collect(Collectors.toList());
    }

    @Override
    public Map<Integer, List<String>> getAllMappings() {
        List<MembershipPermission> all = baseMapper.selectList(null);
        Map<Integer, List<String>> mappings = new LinkedHashMap<>();
        // 确保三个等级都在 Map 中（即使为空）
        mappings.put(1, new ArrayList<>());
        mappings.put(2, new ArrayList<>());
        mappings.put(3, new ArrayList<>());
        if (all == null || all.isEmpty()) {
            return mappings;
        }
        Map<Integer, List<String>> grouped = all.stream()
                .collect(Collectors.groupingBy(
                        MembershipPermission::getMembershipLevel,
                        LinkedHashMap::new,
                        Collectors.mapping(
                                MembershipPermission::getPermissionCode,
                                Collectors.toList())));
        mappings.putAll(grouped);
        return mappings;
    }

    @Override
    public void saveBatch(Integer level, List<String> codes) {
        // 先删除旧记录
        deleteByLevel(level);
        if (codes == null || codes.isEmpty()) {
            return;
        }
        List<MembershipPermission> entities = codes.stream().map(code -> {
            MembershipPermission entity = new MembershipPermission();
            entity.setMembershipLevel(level);
            entity.setPermissionCode(code);
            return entity;
        }).collect(Collectors.toList());
        saveBatch(entities);
        log.info("会员等级 {} 权限映射已更新, 共 {} 项", level, entities.size());
    }

    @Override
    public void deleteByLevel(Integer level) {
        remove(new LambdaQueryWrapper<MembershipPermission>()
                .eq(MembershipPermission::getMembershipLevel, level));
    }
}
