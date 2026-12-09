package com.marketing.generator.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.marketing.generator.integration.mcp.McpConfig;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface McpConfigMapper extends BaseMapper<McpConfig> {
}
