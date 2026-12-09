package com.marketing.generator;

import com.marketing.generator.dto.GenerateRequest;
import com.marketing.generator.integration.BrandSearchClient;
import com.marketing.generator.service.BrandResearchService;
import com.marketing.generator.service.BrandService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class BrandResearchServiceTest {

    @Mock
    private BrandSearchClient brandSearchClient;
    @Mock
    private BrandService brandService;

    private BrandResearchService service;

    @BeforeEach
    void setUp() {
        service = new BrandResearchService(brandSearchClient, brandService);
    }

    private GenerateRequest request() {
        GenerateRequest req = new GenerateRequest();
        req.setBrand("花西子");
        req.setPlatform("小红书");
        return req;
    }

    private BrandSearchClient.SearchHit hit() {
        return new BrandSearchClient.SearchHit("花西子品牌介绍", "https://example.com/a",
                "示例站点", "2026-01-01", "花西子专注东方彩妆，近年推出多款联名产品。");
    }

    @Test
    void enrich_switchOff_skipsSearch() {
        GenerateRequest req = request();
        req.setEnableBrandSearch(false);

        BrandResearchService.Research research = service.enrich(req, 1L);

        assertFalse(research.used());
        assertNull(req.getBrandContext());
        verifyNoInteractions(brandSearchClient);
    }

    @Test
    void enrich_blankBrand_skipsSearch() {
        GenerateRequest req = request();
        req.setBrand("  ");

        BrandResearchService.Research research = service.enrich(req, 1L);

        assertFalse(research.used());
        verifyNoInteractions(brandSearchClient);
    }

    @Test
    void enrich_searchQueryOverridesBrandName() {
        when(brandSearchClient.search(anyString())).thenReturn(List.of(hit()));
        GenerateRequest req = request();
        req.setSearchQuery("敏感肌 氨基酸洁面");

        BrandResearchService.Research research = service.enrich(req, 1L);

        assertTrue(research.used());
        verify(brandSearchClient).search(contains("敏感肌 氨基酸洁面"));
    }

    @Test
    void enrich_searchQueryWorksWithoutBrand() {
        when(brandSearchClient.search(anyString())).thenReturn(List.of(hit()));
        GenerateRequest req = request();
        req.setBrand("");
        req.setSearchQuery("便携榨汁杯");

        BrandResearchService.Research research = service.enrich(req, 1L);

        assertTrue(research.used());
        verify(brandSearchClient).search(contains("便携榨汁杯"));
    }

    @Test
    void enrich_mergesBrandProfileAndSearchContext() {
        when(brandSearchClient.search(anyString())).thenReturn(List.of(hit()));
        when(brandService.brandContext(eq(9L), eq(1L))).thenReturn("【品牌档案】\n品牌：花西子");
        GenerateRequest req = request();
        req.setBrandId(9L);

        BrandResearchService.Research research = service.enrich(req, 1L);

        assertTrue(research.used());
        assertEquals(1, research.sources().size());
        assertEquals("花西子品牌介绍", research.sources().get(0).getTitle());
        String context = req.getBrandContext();
        assertTrue(context.contains("【品牌档案】"));
        assertTrue(context.contains("【品牌联网信息"));
        assertTrue(context.contains("https://example.com/a"));
    }

    @Test
    void enrich_existingContextAppendedNotOverwritten() {
        when(brandSearchClient.search(anyString())).thenReturn(List.of(hit()));
        GenerateRequest req = request();
        req.setBrandContext("【品牌档案】\n品牌：花西子\n语气：温柔");

        service.enrich(req, 1L);

        assertTrue(req.getBrandContext().startsWith("【品牌档案】\n品牌：花西子\n语气：温柔"));
        assertTrue(req.getBrandContext().contains("【品牌联网信息"));
    }

    @Test
    void research_sameBrandUsesCache() {
        when(brandSearchClient.search(anyString())).thenReturn(List.of(hit()));

        BrandResearchService.Research first = service.research("花西子");
        BrandResearchService.Research second = service.research("  花西子 ");

        assertTrue(first.used());
        assertTrue(second.used());
        verify(brandSearchClient, times(1)).search(anyString());
    }

    @Test
    void research_searchFailure_degradesSilently() {
        when(brandSearchClient.search(anyString())).thenThrow(new RuntimeException("network down"));

        BrandResearchService.Research research = service.research("花西子");

        assertFalse(research.used());
        assertTrue(research.contextText().isEmpty());
        assertTrue(research.sources().isEmpty());
    }

    @Test
    void research_emptyHits_returnsUnused() {
        when(brandSearchClient.search(anyString())).thenReturn(List.of());

        BrandResearchService.Research research = service.research("花西子");

        assertFalse(research.used());
        assertTrue(research.sources().isEmpty());
    }
}
