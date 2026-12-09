package com.marketing.generator;

import com.marketing.generator.common.BusinessException;
import com.marketing.generator.engine.BrandPromptContext;
import com.marketing.generator.entity.BrandAsset;
import com.marketing.generator.entity.BrandProfile;
import com.marketing.generator.mapper.BrandAssetMapper;
import com.marketing.generator.mapper.BrandProfileMapper;
import com.marketing.generator.service.impl.BrandServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BrandServiceImplTest {

    @Mock
    private BrandProfileMapper brandProfileMapper;
    @Mock
    private BrandAssetMapper brandAssetMapper;

    private BrandServiceImpl brandService;

    @BeforeEach
    void setUp() {
        brandService = new BrandServiceImpl(brandProfileMapper, brandAssetMapper);
    }

    @Test
    void snapshotContainsBrandVoiceAndAssets() {
        BrandProfile profile = new BrandProfile();
        profile.setId(1L);
        profile.setName("花西子");
        profile.setIndustry("美妆");
        profile.setAudience("年轻女性");
        profile.setTone("东方美学");
        profile.setBannedWords("[\"最\",\"第一\"]");
        profile.setPalette("[\"#000000\",\"#ffffff\"]");

        String snapshot = brandService.snapshot(profile);

        assertNotNull(snapshot);
        assertTrue(snapshot.contains("花西子"));
        assertTrue(snapshot.contains("东方美学"));
        assertTrue(snapshot.contains("最"));
        assertTrue(snapshot.contains("#000000"));
    }

    @Test
    void snapshotIncludesBrandAssetRefs() {
        BrandProfile profile = new BrandProfile();
        profile.setId(1L);
        profile.setName("花西子");

        BrandAsset asset = new BrandAsset();
        asset.setId(11L);
        asset.setAssetType("image");
        asset.setName("主视觉");
        asset.setUrl("https://x/a.png");
        when(brandAssetMapper.selectList(any())).thenReturn(List.of(asset));

        String snapshot = brandService.snapshot(profile);

        assertNotNull(snapshot);
        assertTrue(snapshot.contains("\"assets\""));
        List<Map<String, Object>> refs = BrandPromptContext.parseAssets(snapshot);
        assertEquals(1, refs.size());
        assertEquals(11, ((Number) refs.get(0).get("id")).intValue());
        assertEquals("image", refs.get(0).get("assetType"));
        assertEquals("主视觉", refs.get(0).get("name"));
        assertEquals("https://x/a.png", refs.get(0).get("url"));
    }

    @Test
    void findOwnedRejectsOtherUsersBrand() {
        BrandProfile profile = new BrandProfile();
        profile.setId(1L);
        profile.setUserId(20L);
        when(brandProfileMapper.selectById(1L)).thenReturn(profile);

        assertNull(brandService.findOwned(1L, 10L));
        assertThrows(BusinessException.class, () -> brandService.getOwned(1L, 10L));
    }
}
