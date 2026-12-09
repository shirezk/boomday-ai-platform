package com.marketing.generator.controller.user;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.common.Result;
import com.marketing.generator.common.SecurityUtil;
import com.marketing.generator.dto.FaqVO;
import com.marketing.generator.dto.TutorialVO;
import com.marketing.generator.entity.HelpTicket;
import com.marketing.generator.mapper.HelpTicketMapper;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 帮助中心：FAQ、视频教程、帮助搜索与工单
 */
@Tag(name = "帮助中心")
@SecurityRequirement(name = "Bearer JWT")
@RestController
@RequestMapping("/api/help")
public class HelpController {

    /** 全量 FAQ 数据（覆盖各模块，至少 15 条） */
    private static final List<FaqVO> FAQ_LIST = buildFaqList();

    /** 全量教程数据（至少 5 个） */
    private static final List<TutorialVO> TUTORIAL_LIST = buildTutorialList();

    private final HelpTicketMapper helpTicketMapper;

    public HelpController(HelpTicketMapper helpTicketMapper) {
        this.helpTicketMapper = helpTicketMapper;
    }

    @Operation(summary = "FAQ 列表", description = "返回按分类组织的常见问题")
    @GetMapping("/faqs")
    public Result<Map<String, List<FaqVO>>> faqs() {
        // 按分类分组，保持插入顺序
        Map<String, List<FaqVO>> grouped = FAQ_LIST.stream()
                .collect(Collectors.groupingBy(
                        FaqVO::getCategory,
                        LinkedHashMap::new,
                        Collectors.toList()));
        return Result.success(grouped);
    }

    @Operation(summary = "视频教程列表", description = "返回视频教程列表")
    @GetMapping("/tutorials")
    public Result<List<TutorialVO>> tutorials() {
        return Result.success(TUTORIAL_LIST);
    }

    @Operation(summary = "帮助搜索", description = "根据关键词匹配 FAQ 与教程")
    @PostMapping("/search")
    public Result<Map<String, Object>> search(@RequestBody Map<String, String> body) {
        String keyword = body == null ? "" : body.getOrDefault("keyword", "").trim();
        Map<String, Object> result = new LinkedHashMap<>();
        if (keyword.isEmpty()) {
            result.put("faqs", FAQ_LIST);
            result.put("tutorials", TUTORIAL_LIST);
            return Result.success(result);
        }
        String kw = keyword.toLowerCase();
        List<FaqVO> matchedFaqs = FAQ_LIST.stream()
                .filter(f -> contains(f.getQuestion(), kw)
                        || contains(f.getAnswer(), kw)
                        || contains(f.getCategory(), kw))
                .collect(Collectors.toList());
        List<TutorialVO> matchedTutorials = TUTORIAL_LIST.stream()
                .filter(t -> contains(t.getTitle(), kw)
                        || contains(t.getDescription(), kw)
                        || contains(t.getCategory(), kw))
                .collect(Collectors.toList());
        result.put("faqs", matchedFaqs);
        result.put("tutorials", matchedTutorials);
        return Result.success(result);
    }

    @Operation(summary = "提交工单", description = "登录用户提交问题工单，返回工单号与状态")
    @PostMapping("/tickets")
    public Result<Map<String, Object>> createTicket(@RequestBody Map<String, String> body) {
        Long userId = requireLogin();
        String title = body == null ? null : trimToNull(body.get("title"));
        String description = body == null ? null : trimToNull(body.get("description"));
        String contact = body == null ? null : trimToNull(body.get("contact"));
        if (title == null) {
            throw new BusinessException(400, "请填写问题标题");
        }
        if (title.length() > 100) {
            throw new BusinessException(400, "问题标题不能超过 100 字");
        }
        if (description == null) {
            throw new BusinessException(400, "请填写问题描述");
        }
        if (description.length() > 2000) {
            throw new BusinessException(400, "问题描述不能超过 2000 字");
        }
        if (contact != null && contact.length() > 100) {
            throw new BusinessException(400, "联系方式不能超过 100 字");
        }
        HelpTicket ticket = new HelpTicket();
        ticket.setUserId(userId);
        ticket.setTitle(title);
        ticket.setDescription(description);
        ticket.setContact(contact);
        ticket.setStatus("pending");
        helpTicketMapper.insert(ticket);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", ticket.getId());
        result.put("ticketNo", ticketNo(ticket.getId()));
        result.put("status", ticket.getStatus());
        return Result.success(result);
    }

    @Operation(summary = "我的工单", description = "返回当前用户最近 20 条工单及处理状态")
    @GetMapping("/tickets")
    public Result<List<Map<String, Object>>> myTickets() {
        Long userId = requireLogin();
        List<HelpTicket> tickets = helpTicketMapper.selectList(
                new LambdaQueryWrapper<HelpTicket>()
                        .eq(HelpTicket::getUserId, userId)
                        .orderByDesc(HelpTicket::getCreatedAt)
                        .last("LIMIT 20"));
        List<Map<String, Object>> result = tickets.stream().map(t -> {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", t.getId());
            item.put("ticketNo", ticketNo(t.getId()));
            item.put("title", t.getTitle());
            item.put("description", t.getDescription());
            item.put("contact", t.getContact());
            item.put("status", t.getStatus());
            item.put("reply", t.getReply());
            item.put("createdAt", t.getCreatedAt());
            item.put("updatedAt", t.getUpdatedAt());
            return item;
        }).collect(Collectors.toList());
        return Result.success(result);
    }

    private String ticketNo(Long id) {
        return id == null ? "" : String.format("HT%06d", id);
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private Long requireLogin() {
        Long userId = SecurityUtil.currentUserId();
        if (userId == null) {
            throw new BusinessException(401, "请先登录后再提交工单");
        }
        return userId;
    }

    private boolean contains(String text, String keyword) {
        return text != null && text.toLowerCase().contains(keyword);
    }

    private static List<FaqVO> buildFaqList() {
        List<FaqVO> list = new ArrayList<>();
        // 账号与登录
        list.add(new FaqVO("账号与登录", "如何注册账号？", "点击登录页“注册”按钮，填写邮箱/手机号并设置密码，完成验证即可注册成功。"));
        list.add(new FaqVO("账号与登录", "忘记密码怎么办？", "在登录页点击“忘记密码”，输入注册邮箱，按邮件引导完成密码重置。"));
        list.add(new FaqVO("账号与登录", "如何修改个人信息？", "登录后进入“个人中心”，可修改昵称、头像及联系方式等基础资料。"));
        // 内容生成
        list.add(new FaqVO("内容生成", "支持哪些平台的营销内容生成？", "目前支持小红书、抖音、B站、公众号、微博、知乎等主流平台，以及 AI 图片与 AI 视频生成。"));
        list.add(new FaqVO("内容生成", "生成一篇文案消耗多少积分？", "积分消耗与所选大模型及生成内容长度相关，提交前会在生成页“积分预估”中展示具体消耗。"));
        list.add(new FaqVO("内容生成", "如何生成配图？", "在内容生成页勾选“生成配图”，选择图片模型、风格与比例，提交后系统将自动生成对应配图。"));
        list.add(new FaqVO("内容生成", "生成的视频任务为什么需要等待？", "AI 视频生成耗时较长，任务提交后进入异步队列，完成后可在任务历史查看结果或通过邮件接收通知。"));
        // 智能客服
        list.add(new FaqVO("智能客服", "如何上传知识库文档？", "进入“智能客服 > 知识库”，点击上传文档，支持 PDF、Word、TXT、Markdown、Excel 等格式，上传后自动解析并索引。"));
        list.add(new FaqVO("智能客服", "知识库文档为什么一直显示“处理中”？", "大文件解析与向量化需要一定时间，若长时间未完成可在文档列表点击“重新索引”重试。"));
        // 数据分析
        list.add(new FaqVO("数据分析", "支持哪些数据源？", "当前支持 MySQL 等关系型数据库，可在“数据源管理”中配置连接信息后进行自然语言查询。"));
        list.add(new FaqVO("数据分析", "如何用自然语言查询数据？", "在“数据分析”页输入问题（如“近7天各平台生成量”），系统将自动转换为 SQL 并返回图表结果。"));
        // 内容审核
        list.add(new FaqVO("内容审核", "文本审核支持哪些风险类型？", "支持涉政、涉黄、暴恐、违禁、广告引流等多类风险识别，可在“文本审核”页粘贴内容即时检测。"));
        list.add(new FaqVO("内容审核", "图像审核的图片格式有什么限制？", "支持 JPG、PNG、WEBP 等常见格式，单张图片大小不超过 10MB。"));
        // 语音服务
        list.add(new FaqVO("语音服务", "TTS 语音合成支持哪些音色？", "内置多款标准与情感音色，可在“语音合成”页试听后选择合适的音色生成音频。"));
        // 积分与会员
        list.add(new FaqVO("积分与会员", "如何获取更多积分？", "可通过积分充值页面购买积分套餐，或升级会员享受更高额度与折扣。"));
        list.add(new FaqVO("积分与会员", "会员有哪些等级与权益？", "会员分为基础、专业、企业等层级，不同等级享有不同生成额度、并发数与专属功能。"));
        return list;
    }

    private static List<TutorialVO> buildTutorialList() {
        return Arrays.asList(
                new TutorialVO("5分钟快速上手", "从0到1认识平台核心功能，快速生成第一篇营销内容。", "https://example.com/tutorials/quick-start.mp4", 300, "快速入门"),
                new TutorialVO("内容生成进阶玩法", "掌握多平台文案生成、配图与视频脚本的进阶技巧。", "https://example.com/tutorials/generate-advanced.mp4", 480, "内容生成"),
                new TutorialVO("搭建专属智能客服", "上传知识库文档并配置客服规则，打造你的专属AI客服。", "https://example.com/tutorials/chatbot.mp4", 420, "智能客服"),
                new TutorialVO("自然语言数据分析", "用一句话问数据，自动生成图表与报表。", "https://example.com/tutorials/data-analysis.mp4", 360, "数据分析"),
                new TutorialVO("视频脚本与异步任务", "了解视频脚本生成与异步任务队列的完整流程。", "https://example.com/tutorials/video-script.mp4", 540, "视频脚本")
        );
    }
}
