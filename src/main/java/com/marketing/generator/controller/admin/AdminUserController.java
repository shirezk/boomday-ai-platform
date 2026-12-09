package com.marketing.generator.controller.admin;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.marketing.generator.common.Result;
import com.marketing.generator.dto.UserCreateDTO;
import com.marketing.generator.dto.UserPageVO;
import com.marketing.generator.dto.UserUpdateDTO;
import com.marketing.generator.entity.OperationLog;
import com.marketing.generator.entity.SysUserLoginLog;
import com.marketing.generator.mapper.OperationLogMapper;
import com.marketing.generator.mapper.SysUserLoginLogMapper;
import com.marketing.generator.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.io.PrintWriter;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.format.DateTimeFormatter;
import java.util.List;

@Tag(name = "C端用户管理")
@SecurityRequirement(name = "Bearer JWT")
@RestController
@RequestMapping("/api/admin/users")
public class AdminUserController {

    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final UserService userService;
    private final SysUserLoginLogMapper sysUserLoginLogMapper;
    private final OperationLogMapper operationLogMapper;

    public AdminUserController(UserService userService, SysUserLoginLogMapper sysUserLoginLogMapper,
                               OperationLogMapper operationLogMapper) {
        this.userService = userService;
        this.sysUserLoginLogMapper = sysUserLoginLogMapper;
        this.operationLogMapper = operationLogMapper;
    }

    @Operation(summary = "创建C端用户", description = "管理员创建C端用户，用户名唯一校验，密码BCrypt加密")
    @PostMapping
    public Result<Long> create(@RequestBody @Valid UserCreateDTO dto) {
        return Result.success(userService.create(dto));
    }

    @Operation(summary = "更新C端用户", description = "更新昵称/状态，password 为空则不修改")
    @PutMapping("/{id}")
    public Result<Void> update(@Parameter(description = "用户ID") @PathVariable Long id,
                               @RequestBody @Valid UserUpdateDTO dto) {
        userService.update(id, dto);
        return Result.success();
    }

    @Operation(summary = "分页查询C端用户", description = "按 username/nickname 模糊查询")
    @GetMapping
    public Result<Page<UserPageVO>> page(@Parameter(description = "页码") @RequestParam(defaultValue = "1") long current,
                                         @Parameter(description = "每页条数") @RequestParam(defaultValue = "10") long size,
                                         @Parameter(description = "搜索关键字") @RequestParam(required = false) String keyword) {
        return Result.success(userService.page(current, size, keyword));
    }

    @Operation(summary = "导出C端用户", description = "按当前搜索关键字导出 CSV，最多 10000 条")
    @GetMapping("/export")
    public void export(@Parameter(description = "搜索关键字") @RequestParam(required = false) String keyword,
                       HttpServletResponse response) throws IOException {
        List<UserPageVO> users = userService.page(1, 10000, keyword).getRecords();
        response.setContentType("text/csv;charset=UTF-8");
        response.setHeader("Content-Disposition",
                "attachment; filename=" + URLEncoder.encode("users.csv", StandardCharsets.UTF_8));
        PrintWriter writer = response.getWriter();
        writer.write('\ufeff');
        writer.println("ID,用户名,昵称,邮箱,状态,会员等级,积分余额,会员到期,注册时间");
        for (UserPageVO user : users) {
            writer.println(String.join(",",
                    csv(user.getId()), csv(user.getUsername()), csv(user.getNickname()), csv(user.getEmail()),
                    csv(user.getStatus() != null && user.getStatus() == 1 ? "启用" : "禁用"),
                    csv(user.getMembershipLevel()),
                    csv(user.getPoints()),
                    csv(user.getMembershipExpire() == null ? "" : user.getMembershipExpire().format(TIME_FORMAT)),
                    csv(user.getCreateTime() == null ? "" : user.getCreateTime().format(TIME_FORMAT))));
        }
        writer.flush();
    }

    @Operation(summary = "查询C端用户详情")
    @GetMapping("/{id}")
    public Result<UserPageVO> getById(@Parameter(description = "用户ID") @PathVariable Long id) {
        return Result.success(userService.getById(id));
    }

    @Operation(summary = "用户登录记录", description = "按用户ID分页查询登录成功/失败记录")
    @GetMapping("/{id}/login-logs")
    public Result<Page<SysUserLoginLog>> loginLogs(
            @Parameter(description = "用户ID") @PathVariable Long id,
            @Parameter(description = "页码") @RequestParam(defaultValue = "1") long current,
            @Parameter(description = "每页条数") @RequestParam(defaultValue = "10") long size) {
        LambdaQueryWrapper<SysUserLoginLog> wrapper = new LambdaQueryWrapper<SysUserLoginLog>()
                .eq(SysUserLoginLog::getUserId, id)
                .orderByDesc(SysUserLoginLog::getCreateTime)
                .orderByDesc(SysUserLoginLog::getId);
        return Result.success(sysUserLoginLogMapper.selectPage(new Page<>(current, size), wrapper));
    }

    @Operation(summary = "用户操作时间线", description = "聚合管理端针对该用户写操作的审计日志")
    @GetMapping("/{id}/timeline")
    public Result<Page<OperationLog>> timeline(
            @Parameter(description = "用户ID") @PathVariable Long id,
            @Parameter(description = "页码") @RequestParam(defaultValue = "1") long current,
            @Parameter(description = "每页条数") @RequestParam(defaultValue = "10") long size) {
        String userIdText = String.valueOf(id);
        LambdaQueryWrapper<OperationLog> wrapper = new LambdaQueryWrapper<OperationLog>()
                .and(w -> w.eq(OperationLog::getTargetId, userIdText)
                        .or().like(OperationLog::getDetail, "\"userId\":" + id))
                .orderByDesc(OperationLog::getCreateTime)
                .orderByDesc(OperationLog::getId);
        return Result.success(operationLogMapper.selectPage(new Page<>(current, size), wrapper));
    }

    @Operation(summary = "删除C端用户")
    @DeleteMapping("/{id}")
    public Result<Void> delete(@Parameter(description = "用户ID") @PathVariable Long id) {
        userService.delete(id);
        return Result.success();
    }

    @Operation(summary = "更新C端用户状态", description = "启用/禁用用户: 1启用 0禁用")
    @PatchMapping("/{id}/status")
    public Result<Void> updateStatus(@Parameter(description = "用户ID") @PathVariable Long id,
                                     @Parameter(description = "状态: 1启用 0禁用") @RequestParam Integer status) {
        userService.updateStatus(id, status);
        return Result.success();
    }

    private String csv(Object value) {
        if (value == null) {
            return "";
        }
        return "\"" + String.valueOf(value).replace("\"", "\"\"") + "\"";
    }
}
