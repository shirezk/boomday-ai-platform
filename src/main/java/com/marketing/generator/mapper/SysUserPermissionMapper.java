package com.marketing.generator.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.marketing.generator.entity.SysUserPermission;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface SysUserPermissionMapper extends BaseMapper<SysUserPermission> {

    @Select("SELECT p.code FROM sys_user_permission up " +
            "INNER JOIN sys_permission p ON up.permission_id = p.id " +
            "WHERE up.user_id = #{userId} " +
            "UNION " +
            "SELECT CONVERT(jt.code USING utf8mb4) COLLATE utf8mb4_unicode_ci AS code FROM membership_benefit mb " +
            "INNER JOIN sys_user u ON u.id = #{userId} AND u.membership_level = mb.level " +
            "JOIN JSON_TABLE(mb.permission_codes, '$[*]' COLUMNS(code VARCHAR(128) PATH '$')) jt")
    List<String> selectPermissionCodesByUserId(@Param("userId") Long userId);

    /**
     * 只查询用户在 sys_user_permission 表中手动授予的权限码
     * （不包含 membership_permission 动态生效的会员等级权限），
     * 用于合并授权时去重，避免把会员等级权限固化到手动授权表。
     */
    @Select("SELECT p.code FROM sys_user_permission up " +
            "INNER JOIN sys_permission p ON up.permission_id = p.id " +
            "WHERE up.user_id = #{userId}")
    List<String> selectManualPermissionCodesByUserId(@Param("userId") Long userId);
}
