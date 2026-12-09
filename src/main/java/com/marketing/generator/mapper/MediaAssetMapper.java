package com.marketing.generator.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.marketing.generator.entity.MediaAsset;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface MediaAssetMapper extends BaseMapper<MediaAsset> {

    /**
     * B4 统计工作空间已用存储字节数（不含已删除）。
     */
    @Select("SELECT COALESCE(SUM(size_bytes), 0) FROM media_asset "
            + "WHERE workspace_id = #{workspaceId} AND status <> 'deleted'")
    Long sumSizeByWorkspace(@Param("workspaceId") Long workspaceId);
}
