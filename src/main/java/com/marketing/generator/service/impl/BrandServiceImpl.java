package com.marketing.generator.service.impl;

import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.dto.BrandAssetDTO;
import com.marketing.generator.dto.BrandProfileDTO;
import com.marketing.generator.engine.BrandPromptContext;
import com.marketing.generator.entity.BrandAsset;
import com.marketing.generator.entity.BrandProfile;
import com.marketing.generator.mapper.BrandAssetMapper;
import com.marketing.generator.mapper.BrandProfileMapper;
import com.marketing.generator.service.BrandService;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class BrandServiceImpl implements BrandService {

    private final BrandProfileMapper brandProfileMapper;
    private final BrandAssetMapper brandAssetMapper;

    public BrandServiceImpl(BrandProfileMapper brandProfileMapper,
                            BrandAssetMapper brandAssetMapper) {
        this.brandProfileMapper = brandProfileMapper;
        this.brandAssetMapper = brandAssetMapper;
    }

    @Override
    public List<BrandProfile> list(Long userId) {
        return brandProfileMapper.selectList(new LambdaQueryWrapper<BrandProfile>()
                .eq(BrandProfile::getUserId, userId)
                .eq(BrandProfile::getStatus, 1)
                .orderByDesc(BrandProfile::getUpdatedAt));
    }

    @Override
    public BrandProfile getOwned(Long id, Long userId) {
        BrandProfile profile = findOwned(id, userId);
        if (profile == null) {
            throw new BusinessException(404, "品牌不存在或无权访问");
        }
        return profile;
    }

    @Override
    public BrandProfile findOwned(Long id, Long userId) {
        if (id == null || userId == null) {
            return null;
        }
        BrandProfile profile = brandProfileMapper.selectById(id);
        if (profile == null || !userId.equals(profile.getUserId())) {
            return null;
        }
        return profile;
    }

    @Override
    public BrandProfile create(Long userId, BrandProfileDTO dto) {
        BrandProfile profile = new BrandProfile();
        profile.setUserId(userId);
        apply(profile, dto);
        profile.setStatus(dto.getStatus() == null ? 1 : dto.getStatus());
        profile.setCreatedAt(LocalDateTime.now());
        profile.setUpdatedAt(LocalDateTime.now());
        brandProfileMapper.insert(profile);
        return profile;
    }

    @Override
    public BrandProfile update(Long id, Long userId, BrandProfileDTO dto) {
        BrandProfile profile = getOwned(id, userId);
        apply(profile, dto);
        if (dto.getStatus() != null) {
            profile.setStatus(dto.getStatus());
        }
        profile.setUpdatedAt(LocalDateTime.now());
        brandProfileMapper.updateById(profile);
        return profile;
    }

    @Override
    public void delete(Long id, Long userId) {
        BrandProfile profile = getOwned(id, userId);
        profile.setStatus(0);
        profile.setUpdatedAt(LocalDateTime.now());
        brandProfileMapper.updateById(profile);
        brandAssetMapper.delete(new LambdaQueryWrapper<BrandAsset>()
                .eq(BrandAsset::getBrandId, profile.getId())
                .eq(BrandAsset::getUserId, userId));
    }

    @Override
    public String snapshot(BrandProfile profile) {
        if (profile == null) {
            return null;
        }
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("id", profile.getId());
        snapshot.put("name", profile.getName());
        snapshot.put("industry", profile.getIndustry());
        snapshot.put("audience", profile.getAudience());
        snapshot.put("tone", profile.getTone());
        snapshot.put("bannedWords", parseList(profile.getBannedWords()));
        snapshot.put("logoUrl", profile.getLogoUrl());
        snapshot.put("palette", parseList(profile.getPalette()));
        snapshot.put("fonts", parseList(profile.getFonts()));
        snapshot.put("cases", profile.getCases());
        // 品牌知识库 2.0：产品目录/视觉规范/语气规范/禁用声明原样注入快照
        snapshot.put("productCatalog", profile.getProductCatalog());
        snapshot.put("visualSpec", profile.getVisualSpec());
        snapshot.put("toneGuidelines", profile.getToneGuidelines());
        snapshot.put("forbiddenClaims", profile.getForbiddenClaims());
        // A7: 品牌素材库注入快照，使生成上下文与生成结果可关联素材
        snapshot.put("assets", loadAssetRefs(profile.getId()));
        return JSONUtil.toJsonStr(snapshot);
    }

    /**
     * A7: 读取品牌下全部素材的精简引用（id/类型/名称/URL），写入快照。
     */
    private List<Map<String, Object>> loadAssetRefs(Long brandId) {
        List<Map<String, Object>> refs = new ArrayList<>();
        if (brandId == null) {
            return refs;
        }
        List<BrandAsset> assets = brandAssetMapper.selectList(
                new LambdaQueryWrapper<BrandAsset>()
                        .eq(BrandAsset::getBrandId, brandId)
                        .orderByAsc(BrandAsset::getId));
        if (assets == null) {
            return refs;
        }
        for (BrandAsset a : assets) {
            Map<String, Object> ref = new LinkedHashMap<>();
            ref.put("id", a.getId());
            ref.put("assetType", a.getAssetType());
            ref.put("name", a.getName());
            ref.put("url", a.getUrl());
            refs.add(ref);
        }
        return refs;
    }

    @Override
    public String brandContext(Long brandId, Long userId) {
        BrandProfile profile = findOwned(brandId, userId);
        if (profile == null) {
            return "";
        }
        String base = BrandPromptContext.format(snapshot(profile));
        StringBuilder extra = new StringBuilder();
        appendSection(extra, "产品目录", profile.getProductCatalog());
        appendSection(extra, "视觉规范", profile.getVisualSpec());
        appendSection(extra, "语气规范", profile.getToneGuidelines());
        appendSection(extra, "禁用声明", profile.getForbiddenClaims());
        if (extra.length() == 0) {
            return base;
        }
        if (!StringUtils.hasText(base)) {
            return "【品牌档案】\n" + extra;
        }
        return base + extra;
    }

    /**
     * 品牌知识库 2.0：把扩展字段拼成可读段落追加到生成提示词上下文。
     */
    private void appendSection(StringBuilder sb, String label, String value) {
        if (StringUtils.hasText(value)) {
            sb.append(label).append('：').append(value.trim()).append('\n');
        }
    }

    @Override
    public List<BrandAsset> listAssets(Long brandId, Long userId) {
        getOwned(brandId, userId);
        return brandAssetMapper.selectList(new LambdaQueryWrapper<BrandAsset>()
                .eq(BrandAsset::getBrandId, brandId)
                .eq(BrandAsset::getUserId, userId)
                .orderByDesc(BrandAsset::getId));
    }

    @Override
    public BrandAsset addAsset(Long brandId, Long userId, BrandAssetDTO dto) {
        getOwned(brandId, userId);
        BrandAsset asset = new BrandAsset();
        asset.setBrandId(brandId);
        asset.setUserId(userId);
        asset.setAssetType(dto.getAssetType());
        asset.setName(dto.getName());
        asset.setUrl(dto.getUrl());
        asset.setMetadata(dto.getMetadata());
        asset.setCreatedAt(LocalDateTime.now());
        brandAssetMapper.insert(asset);
        return asset;
    }

    @Override
    public void deleteAsset(Long assetId, Long userId) {
        BrandAsset asset = brandAssetMapper.selectById(assetId);
        if (asset == null || !userId.equals(asset.getUserId())) {
            throw new BusinessException(404, "素材不存在或无权访问");
        }
        brandAssetMapper.deleteById(assetId);
    }

    private void apply(BrandProfile profile, BrandProfileDTO dto) {
        profile.setName(dto.getName());
        if (dto.getIndustry() != null) {
            profile.setIndustry(dto.getIndustry());
        }
        if (dto.getAudience() != null) {
            profile.setAudience(dto.getAudience());
        }
        if (dto.getTone() != null) {
            profile.setTone(dto.getTone());
        }
        if (dto.getBannedWords() != null) {
            profile.setBannedWords(JSONUtil.toJsonStr(dto.getBannedWords()));
        }
        if (dto.getLogoUrl() != null) {
            profile.setLogoUrl(dto.getLogoUrl());
        }
        if (dto.getPalette() != null) {
            profile.setPalette(JSONUtil.toJsonStr(dto.getPalette()));
        }
        if (dto.getFonts() != null) {
            profile.setFonts(JSONUtil.toJsonStr(dto.getFonts()));
        }
        if (dto.getCases() != null) {
            profile.setCases(dto.getCases());
        }
        if (dto.getProductCatalog() != null) {
            profile.setProductCatalog(storeJsonOrText(dto.getProductCatalog()));
        }
        if (dto.getVisualSpec() != null) {
            profile.setVisualSpec(storeJsonOrText(dto.getVisualSpec()));
        }
        if (dto.getToneGuidelines() != null) {
            profile.setToneGuidelines(dto.getToneGuidelines());
        }
        if (dto.getForbiddenClaims() != null) {
            profile.setForbiddenClaims(storeJsonOrText(dto.getForbiddenClaims()));
        }
    }

    /**
     * JSON 列兼容纯文本输入：合法 JSON 原样保存，纯文本包装为 JSON 字符串避免写入失败。
     */
    private String storeJsonOrText(String value) {
        if (!StringUtils.hasText(value)) {
            return value;
        }
        String trimmed = value.trim();
        try {
            JSONUtil.parse(trimmed);
            return trimmed;
        } catch (Exception e) {
            return JSONUtil.quote(trimmed);
        }
    }

    private List<String> parseList(String json) {
        if (!StringUtils.hasText(json)) {
            return new ArrayList<>();
        }
        try {
            return JSONUtil.toList(json, String.class);
        } catch (Exception e) {
            return new ArrayList<>();
        }
    }
}
