package com.marketing.generator.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.marketing.generator.entity.SysPlatformChannel;

import java.util.List;

public interface PlatformChannelService {

    // 管理后台：分页查询频道列表（可按平台筛选）
    Page<SysPlatformChannel> page(String platform, int current, int size);

    // 管理后台：查全部频道（不分页，用于下拉）
    List<SysPlatformChannel> listAll(String platform);

    // 用户端：查启用频道列表
    List<SysPlatformChannel> listEnabledByPlatform(String platform);

    // 管理后台：新增频道（自动创建 fallback+skill 空模板）
    SysPlatformChannel create(SysPlatformChannel channel);

    // 管理后台：更新频道
    void update(SysPlatformChannel channel);

    // 管理后台：删除频道（同步删除 sys_prompt 中对应 channel 的记录）
    void delete(Long id);

    // 管理后台：切换启用状态
    void toggleStatus(Long id, Integer enabled);
}
