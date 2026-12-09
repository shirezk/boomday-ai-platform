package com.marketing.generator.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.marketing.generator.common.AesUtil;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.dto.MailConfigCreateDTO;
import com.marketing.generator.dto.MailConfigPageQuery;
import com.marketing.generator.dto.MailConfigUpdateDTO;
import com.marketing.generator.dto.MailConfigVO;
import com.marketing.generator.entity.SysMailConfig;
import com.marketing.generator.mapper.SysMailConfigMapper;
import com.marketing.generator.service.MailConfigService;
import jakarta.mail.internet.AddressException;
import jakarta.mail.internet.InternetAddress;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.Properties;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

@Service
public class MailConfigServiceImpl implements MailConfigService {

    private static final long CACHE_TTL_MS = TimeUnit.SECONDS.toMillis(60);
    private static final String ENABLED_CACHE_KEY = "enabled";

    private final SysMailConfigMapper sysMailConfigMapper;
    private final AesUtil aesUtil;
    private final ConcurrentHashMap<String, ConfigCacheEntry> cache = new ConcurrentHashMap<>();

    public MailConfigServiceImpl(SysMailConfigMapper sysMailConfigMapper, AesUtil aesUtil) {
        this.sysMailConfigMapper = sysMailConfigMapper;
        this.aesUtil = aesUtil;
    }

    @Override
    public Page<MailConfigVO> page(MailConfigPageQuery query) {
        long current = query.getCurrent() == null ? 1L : query.getCurrent();
        long size = query.getSize() == null ? 10L : query.getSize();
        Page<SysMailConfig> configPage = new Page<>(current, size);
        LambdaQueryWrapper<SysMailConfig> wrapper = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(query.getProvider())) {
            wrapper.eq(SysMailConfig::getProvider, query.getProvider());
        }
        if (query.getEnabled() != null) {
            wrapper.eq(SysMailConfig::getEnabled, query.getEnabled());
        }
        wrapper.orderByDesc(SysMailConfig::getId);
        sysMailConfigMapper.selectPage(configPage, wrapper);
        Page<MailConfigVO> result = new Page<>(configPage.getCurrent(), configPage.getSize(), configPage.getTotal());
        result.setRecords(configPage.getRecords().stream()
                .map(MailConfigVO::from)
                .collect(Collectors.toList()));
        return result;
    }

    @Override
    public Long create(MailConfigCreateDTO dto) {
        SysMailConfig config = new SysMailConfig();
        config.setName(dto.getName());
        config.setProvider(dto.getProvider());
        config.setHost(dto.getHost());
        config.setPort(dto.getPort());
        config.setUsername(dto.getUsername());
        config.setPassword(aesUtil.encrypt(dto.getPassword()));
        config.setFromAddress(dto.getFromAddress());
        config.setUseSsl(dto.getSsl() == null ? 0 : dto.getSsl());
        config.setEnabled(dto.getEnabled() == null ? 1 : dto.getEnabled());
        config.setRemark(dto.getRemark());
        sysMailConfigMapper.insert(config);
        // 保证同一时间只有一条启用配置，避免默认发信配置不确定
        if (config.getEnabled() != null && config.getEnabled() == 1) {
            disableOthers(config.getId());
        }
        evict();
        return config.getId();
    }

    @Override
    public void update(Long id, MailConfigUpdateDTO dto) {
        SysMailConfig config = requireConfig(id);
        if (StringUtils.hasText(dto.getName())) {
            config.setName(dto.getName());
        }
        if (StringUtils.hasText(dto.getProvider())) {
            config.setProvider(dto.getProvider());
        }
        if (StringUtils.hasText(dto.getHost())) {
            config.setHost(dto.getHost());
        }
        if (dto.getPort() != null) {
            config.setPort(dto.getPort());
        }
        if (StringUtils.hasText(dto.getUsername())) {
            config.setUsername(dto.getUsername());
        }
        if (StringUtils.hasText(dto.getPassword())) {
            config.setPassword(aesUtil.encrypt(dto.getPassword()));
        }
        if (dto.getFromAddress() != null) {
            config.setFromAddress(dto.getFromAddress());
        }
        if (dto.getSsl() != null) {
            config.setUseSsl(dto.getSsl());
        }
        if (dto.getEnabled() != null) {
            config.setEnabled(dto.getEnabled());
        }
        if (dto.getRemark() != null) {
            config.setRemark(dto.getRemark());
        }
        sysMailConfigMapper.updateById(config);
        if (config.getEnabled() != null && config.getEnabled() == 1) {
            disableOthers(config.getId());
        }
        evict();
    }

    @Override
    public void updateStatus(Long id, Integer enabled) {
        SysMailConfig config = requireConfig(id);
        config.setEnabled(enabled);
        sysMailConfigMapper.updateById(config);
        if (enabled != null && enabled == 1) {
            disableOthers(id);
        }
        evict();
    }

    /**
     * 启用某条配置时自动停用其他配置，保证默认邮件配置唯一。
     */
    private void disableOthers(Long keepId) {
        SysMailConfig update = new SysMailConfig();
        update.setEnabled(0);
        sysMailConfigMapper.update(update, new LambdaQueryWrapper<SysMailConfig>()
                .ne(SysMailConfig::getId, keepId)
                .eq(SysMailConfig::getEnabled, 1));
    }

    @Override
    public void delete(Long id) {
        SysMailConfig config = requireConfig(id);
        sysMailConfigMapper.deleteById(id);
        evict();
    }

    @Override
    public SysMailConfig getEnabledConfig() {
        ConfigCacheEntry entry = cache.get(ENABLED_CACHE_KEY);
        if (entry != null && System.currentTimeMillis() < entry.expireAt) {
            return entry.value;
        }
        if (entry != null) {
            cache.remove(ENABLED_CACHE_KEY, entry);
        }
        LambdaQueryWrapper<SysMailConfig> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(SysMailConfig::getEnabled, 1)
                .orderByAsc(SysMailConfig::getId)
                .last("limit 1");
        SysMailConfig config = sysMailConfigMapper.selectOne(wrapper);
        if (config == null) {
            throw new BusinessException(500, "未配置可用的邮件发送服务");
        }
        cache.put(ENABLED_CACHE_KEY, new ConfigCacheEntry(config, System.currentTimeMillis() + CACHE_TTL_MS));
        return config;
    }

    @Override
    public void testSend(Long id, String to) {
        SysMailConfig config = requireConfig(id);
        String password = aesUtil.decrypt(config.getPassword());
        JavaMailSender sender = buildSender(config, password);
        String from = resolveFromAddress(config);
        validateMailAddress(from, "发件地址");
        validateMailAddress(to, "收件地址");
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(from);
        message.setTo(to);
        message.setSubject("测试邮件");
        message.setText("这是一封来自 MarketGen AI 综合平台的测试邮件，收到此邮件说明邮件配置正确。");
        try {
            sender.send(message);
        } catch (Exception e) {
            throw new BusinessException(500, "测试邮件发送失败: " + e.getMessage());
        }
    }

    /**
     * 解析发件地址：优先使用 fromAddress，为空则回退到 username
     */
    private String resolveFromAddress(SysMailConfig config) {
        if (StringUtils.hasText(config.getFromAddress())) {
            return config.getFromAddress().trim();
        }
        if (StringUtils.hasText(config.getUsername())) {
            return config.getUsername().trim();
        }
        throw new BusinessException(400, "发件地址和发件账号均为空，请先完善邮件配置");
    }

    /**
     * 校验邮箱地址格式，避免 Jakarta Mail 解析失败时抛出模糊的 "Could not parse mail"
     */
    private void validateMailAddress(String address, String label) {
        if (!StringUtils.hasText(address)) {
            throw new BusinessException(400, label + "不能为空");
        }
        try {
            InternetAddress[] parsed = InternetAddress.parse(address.trim(), true);
            if (parsed.length == 0 || !StringUtils.hasText(parsed[0].getAddress())) {
                throw new BusinessException(400, label + "格式不合法: " + address);
            }
        } catch (AddressException e) {
            throw new BusinessException(400, label + "格式不合法: " + address + "（" + e.getMessage() + "）");
        }
    }

    private JavaMailSender buildSender(SysMailConfig config, String password) {
        JavaMailSenderImpl sender = new JavaMailSenderImpl();
        sender.setHost(config.getHost());
        sender.setPort(config.getPort());
        sender.setUsername(config.getUsername());
        sender.setPassword(password);
        boolean ssl = config.getUseSsl() != null && config.getUseSsl() == 1;
        Properties props = sender.getJavaMailProperties();
        props.put("mail.smtp.auth", "true");
        props.put("mail.smtp.starttls.enable", String.valueOf(!ssl));
        props.put("mail.smtp.ssl.enable", String.valueOf(ssl));
        props.put("mail.smtp.connectiontimeout", "5000");
        props.put("mail.smtp.timeout", "10000");
        props.put("mail.smtp.writetimeout", "10000");
        return sender;
    }

    private SysMailConfig requireConfig(Long id) {
        SysMailConfig config = sysMailConfigMapper.selectById(id);
        if (config == null) {
            throw new BusinessException(404, "邮件配置不存在");
        }
        return config;
    }

    private void evict() {
        cache.remove(ENABLED_CACHE_KEY);
    }

    private static final class ConfigCacheEntry {
        private final SysMailConfig value;
        private final long expireAt;

        ConfigCacheEntry(SysMailConfig value, long expireAt) {
            this.value = value;
            this.expireAt = expireAt;
        }
    }
}
