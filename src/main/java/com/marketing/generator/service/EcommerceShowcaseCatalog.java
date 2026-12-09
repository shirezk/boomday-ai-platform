package com.marketing.generator.service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 电商功能示例图目录：场景 -> 6 个资源（3 组案例的原图/成品）
 * 示例图由平台已配置的图片生成模型按此目录生成并缓存。
 */
public final class EcommerceShowcaseCatalog {

    public record AssetPrompt(String key, String prompt, String aspectRatio) {
    }

    private static final Map<String, List<AssetPrompt>> SCENES = new LinkedHashMap<>();

    static {
        SCENES.put("product_set", List.of(
                new AssetPrompt("case1_before",
                        "amateur smartphone photo of white wireless earbuds charging case on a gray desk, uneven indoor lighting, cluttered background",
                        "4:3"),
                new AssetPrompt("case1_after",
                        "ecommerce product image set for white wireless earbuds, seven clean images in one layout: main product shot, pure white background, two lifestyle scenes, two macro detail shots, one selling point graphic, professional studio lighting",
                        "4:3"),
                new AssetPrompt("case2_before",
                        "casual phone photo of a skincare serum bottle on a bathroom counter, mixed warm and cool lighting, cluttered toiletries",
                        "4:3"),
                new AssetPrompt("case2_after",
                        "ecommerce product image set for a skincare serum bottle, seven images layout: hero shot, white background, bathroom lifestyle, morning routine scene, texture close-up, dropper detail, selling point graphic, fresh clean style",
                        "4:3"),
                new AssetPrompt("case3_before",
                        "phone photo of white running shoes on a concrete floor, harsh overhead light, plain background",
                        "4:3"),
                new AssetPrompt("case3_after",
                        "ecommerce product image set for white running shoes, seven images layout: main product shot, white background, outdoor running scene, urban lifestyle scene, sole detail, stitching close-up, selling point graphic, energetic sporty style",
                        "4:3")
        ));

        SCENES.put("aplus", List.of(
                new AssetPrompt("case1_before",
                        "product photo of a stainless steel water bottle on a wooden table, plain background, simple studio lighting",
                        "9:16"),
                new AssetPrompt("case1_after",
                        "Amazon A+ content page layout for a stainless steel water bottle, long vertical design with brand story banner, lifestyle scene, comparison chart, feature breakdown, clean typography, premium ecommerce design",
                        "9:16"),
                new AssetPrompt("case2_before",
                        "skincare cream jar on a marble surface, soft daylight, minimal background",
                        "9:16"),
                new AssetPrompt("case2_after",
                        "Amazon A+ content page for a skincare cream jar, long vertical layout with ingredient story, texture macro, daily routine scene, before and after comparison, certifications, clean natural aesthetic",
                        "9:16"),
                new AssetPrompt("case3_before",
                        "kitchen blender on a countertop, simple product photo, neutral background",
                        "9:16"),
                new AssetPrompt("case3_after",
                        "Amazon A+ content page for a kitchen blender, long vertical layout with hero banner, accessory overview, step by step usage, specification table, comparison chart, modern tech style",
                        "9:16")
        ));

        SCENES.put("wearing", List.of(
                new AssetPrompt("case1_before",
                        "flat lay photo of a beige knit sweater on white background, ecommerce clothing photo, soft shadow",
                        "3:4"),
                new AssetPrompt("case1_after",
                        "fashion photography of a model wearing the beige knit sweater, full body, studio lighting, clean warm background, ecommerce lookbook style",
                        "3:4"),
                new AssetPrompt("case2_before",
                        "flat lay photo of a floral summer dress on a light background, clean ecommerce clothing shot",
                        "3:4"),
                new AssetPrompt("case2_after",
                        "fashion street photography of a model wearing the floral summer dress, outdoor city scene, natural sunlight, editorial lookbook style",
                        "3:4"),
                new AssetPrompt("case3_before",
                        "flat lay photo of an olive green utility jacket on a neutral background, ecommerce clothing photo",
                        "3:4"),
                new AssetPrompt("case3_after",
                        "outdoor fashion photography of a model wearing the olive green utility jacket, mountain trail background, golden hour light, lifestyle campaign style",
                        "3:4")
        ));

        SCENES.put("replica", List.of(
                new AssetPrompt("case1_before",
                        "viral social media product photo of a perfume bottle on silk fabric, dramatic light and shadow, luxury mood, high contrast",
                        "3:4"),
                new AssetPrompt("case1_after",
                        "perfume bottle product photo in the same dramatic light and shadow style, silk fabric background, luxury advertising composition, refined retouching",
                        "3:4"),
                new AssetPrompt("case2_before",
                        "fashion magazine product photo of a leather handbag on a bold red background, hard light, high fashion mood",
                        "3:4"),
                new AssetPrompt("case2_after",
                        "leather handbag product photo replicating the bold red background and hard light magazine style, high fashion composition, premium retouching",
                        "3:4"),
                new AssetPrompt("case3_before",
                        "luxury watch product photo on dark geometric background, cool blue rim light, premium tech mood",
                        "3:4"),
                new AssetPrompt("case3_after",
                        "luxury watch product photo replicating the dark geometric background and cool blue rim light, premium tech advertising style",
                        "3:4")
        ));

        SCENES.put("detail_page", List.of(
                new AssetPrompt("case1_before",
                        "three product photos of a skincare serum bottle from different angles on a neutral gray background, simple studio shots",
                        "4:3"),
                new AssetPrompt("case1_after",
                        "complete ecommerce detail page for a skincare serum, long vertical layout with hero visual, core selling points, usage scenes, multi-angle views, detail close-ups, specifications, premium clean design",
                        "9:16"),
                new AssetPrompt("case2_before",
                        "product photos of a home espresso machine from three angles on a light gray background",
                        "4:3"),
                new AssetPrompt("case2_after",
                        "complete ecommerce detail page for a home espresso machine, long vertical layout with hero banner, core features, kitchen lifestyle scenes, structure breakdown, specification table, step by step guide, premium dark tone",
                        "9:16"),
                new AssetPrompt("case3_before",
                        "product photos of white wireless headphones from front, side and top angles on a clean background",
                        "4:3"),
                new AssetPrompt("case3_after",
                        "complete ecommerce detail page for white wireless headphones, long vertical layout with hero visual, selling points, lifestyle scenes, multi-angle views, structure analysis, spec table, futuristic clean design",
                        "9:16")
        ));

        SCENES.put("change_bg", List.of(
                new AssetPrompt("case1_before",
                        "casual phone photo of a ceramic mug on a messy office desk, dim indoor lighting, cluttered background",
                        "1:1"),
                new AssetPrompt("case1_after",
                        "professional product photo of the same ceramic mug on a warm wooden table in a cozy home interior, soft natural window light, clean composition",
                        "1:1"),
                new AssetPrompt("case2_before",
                        "skincare bottle on a bathroom shelf, flat indoor lighting, busy background",
                        "1:1"),
                new AssetPrompt("case2_after",
                        "skincare bottle on a stone outdoor table with green plants and morning sunlight, fresh natural product photography",
                        "1:1"),
                new AssetPrompt("case3_before",
                        "running shoes on a carpet floor, warm indoor light, home background",
                        "1:1"),
                new AssetPrompt("case3_after",
                        "running shoes on a seamless studio backdrop, dramatic softbox lighting, clean commercial product photography",
                        "1:1")
        ));

        SCENES.put("white_bg", List.of(
                new AssetPrompt("case1_before",
                        "phone photo of a leather handbag on a patterned sofa, warm indoor light, casual background",
                        "1:1"),
                new AssetPrompt("case1_after",
                        "leather handbag isolated on pure white background, centered, soft natural shadow, even studio lighting, ecommerce standard",
                        "1:1"),
                new AssetPrompt("case2_before",
                        "white wireless earbuds on a wooden desk, natural window light, visible desk texture",
                        "1:1"),
                new AssetPrompt("case2_after",
                        "white wireless earbuds charging case isolated on pure white background, centered, soft shadow, ecommerce standard product photo",
                        "1:1"),
                new AssetPrompt("case3_before",
                        "stainless steel water bottle on a kitchen counter with utensils and clutter",
                        "1:1"),
                new AssetPrompt("case3_after",
                        "stainless steel water bottle isolated on pure white background, centered, natural shadow, clean ecommerce product photo",
                        "1:1")
        ));

        SCENES.put("multi_view", List.of(
                new AssetPrompt("case1_before",
                        "single front view product photo of a smart watch on a light gray background, centered",
                        "1:1"),
                new AssetPrompt("case1_after",
                        "multi-angle product photography of the same smart watch, eight views arranged in a clean grid: front, back, left, right, top, 45 degree, low angle, detail close-up, studio lighting",
                        "1:1"),
                new AssetPrompt("case2_before",
                        "front view product photo of a mirrorless camera on a neutral background",
                        "1:1"),
                new AssetPrompt("case2_after",
                        "multi-angle product photography of the same mirrorless camera, six views in a clean grid: front, top, side, 45 degree, low angle, lens detail, studio product lighting",
                        "1:1"),
                new AssetPrompt("case3_before",
                        "front view product photo of a modern lounge chair on a light background",
                        "1:1"),
                new AssetPrompt("case3_after",
                        "multi-angle product photography of the same modern lounge chair, six views in a clean grid: front, side, back, top, 45 degree, material detail, bright studio lighting",
                        "1:1")
        ));
    }

    private EcommerceShowcaseCatalog() {
    }

    public static List<AssetPrompt> get(String scene) {
        return SCENES.get(scene);
    }

    public static boolean contains(String scene) {
        return SCENES.containsKey(scene);
    }

    public static Map<String, List<AssetPrompt>> all() {
        return SCENES;
    }
}
