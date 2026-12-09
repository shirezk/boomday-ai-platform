package com.marketing.generator.engine;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BrandPromptContextTest {

    @Test
    void formatRendersBrandAssetsInContext() {
        String snapshot = "{\"name\":\"花西子\","
                + "\"assets\":[{\"assetType\":\"image\",\"name\":\"主视觉\",\"url\":\"https://x/a.png\"},"
                + "{\"assetType\":\"video\",\"name\":\"品牌片\",\"url\":\"https://x/b.mp4\"}]}";

        String context = BrandPromptContext.format(snapshot);

        assertTrue(context.contains("【品牌档案】"));
        assertTrue(context.contains("品牌素材"));
        assertTrue(context.contains("《主视觉》"));
        assertTrue(context.contains("https://x/a.png"));
        assertTrue(context.contains("《品牌片》"));
    }

    @Test
    void formatOmitsAssetsSectionWhenEmpty() {
        String snapshot = "{\"name\":\"花西子\",\"assets\":[]}";
        String context = BrandPromptContext.format(snapshot);
        assertTrue(context.contains("花西子"));
        assertTrue(!context.contains("品牌素材"));
    }

    @Test
    void parseAssetsReturnsReferencedAssets() {
        String snapshot = "{\"assets\":[{\"id\":11,\"assetType\":\"image\",\"name\":\"logo\",\"url\":\"https://x/a.png\"}]}";

        List<Map<String, Object>> refs = BrandPromptContext.parseAssets(snapshot);

        assertEquals(1, refs.size());
        assertEquals("image", refs.get(0).get("assetType"));
        assertEquals("logo", refs.get(0).get("name"));
        assertEquals("https://x/a.png", refs.get(0).get("url"));
    }

    @Test
    void parseAssetsReturnsEmptyForBlankOrMalformed() {
        assertEquals(0, BrandPromptContext.parseAssets(null).size());
        assertEquals(0, BrandPromptContext.parseAssets("").size());
        assertEquals(0, BrandPromptContext.parseAssets("not-json").size());
        assertEquals(0, BrandPromptContext.parseAssets("{\"name\":\"x\"}").size());
    }
}
