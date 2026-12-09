package com.marketing.generator.service;

import com.marketing.generator.dto.BrandAssetDTO;
import com.marketing.generator.dto.BrandProfileDTO;
import com.marketing.generator.entity.BrandAsset;
import com.marketing.generator.entity.BrandProfile;

import java.util.List;

/**
 * 品牌资产服务：品牌档案、素材与生成快照。
 */
public interface BrandService {

    List<BrandProfile> list(Long userId);

    BrandProfile getOwned(Long id, Long userId);

    /**
     * 宽松查询：不存在或不属于该用户时返回 null。
     */
    BrandProfile findOwned(Long id, Long userId);

    BrandProfile create(Long userId, BrandProfileDTO dto);

    BrandProfile update(Long id, Long userId, BrandProfileDTO dto);

    void delete(Long id, Long userId);

    /**
     * 生成时品牌快照 JSON，保证品牌后续修改不影响历史任务复现。
     */
    String snapshot(BrandProfile profile);

    /**
     * 品牌档案提示词段落；不存在时返回空字符串。
     */
    String brandContext(Long brandId, Long userId);

    List<BrandAsset> listAssets(Long brandId, Long userId);

    BrandAsset addAsset(Long brandId, Long userId, BrandAssetDTO dto);

    void deleteAsset(Long assetId, Long userId);
}
