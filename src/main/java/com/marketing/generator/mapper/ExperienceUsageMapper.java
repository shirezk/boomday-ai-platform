package com.marketing.generator.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.marketing.generator.entity.ExperienceUsage;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDate;

@Mapper
public interface ExperienceUsageMapper extends BaseMapper<ExperienceUsage> {

    /**
     * 原子累加当日调用次数；首次调用时插入，已存在时 +1。
     */
    @Insert("INSERT INTO sys_experience_usage (user_id, usage_date, category, used_count) "
            + "VALUES (#{userId}, #{usageDate}, #{category}, 1) "
            + "ON DUPLICATE KEY UPDATE used_count = used_count + 1")
    int increment(@Param("userId") Long userId,
                  @Param("usageDate") LocalDate usageDate,
                  @Param("category") String category);
}
