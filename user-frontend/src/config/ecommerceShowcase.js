// 电商功能效果展示与创作案例静态配置（Phase 1）
// 图片统一通过文生图接口生成，实际部署时可替换为自有 CDN 素材
const IMAGE_BASE = 'https://trae-api-cn.mchost.guru/api/ide/v1/text_to_image'

export const EFFECT_CAPTION = '效果示意，上传素材后即可生成同风格结果'

const img = (prompt, size = 'square_hd') =>
  `${IMAGE_BASE}?prompt=${encodeURIComponent(prompt)}&image_size=${size}`

const createCase = (id, title, tags, description, before, after) => ({
  id,
  title,
  tags,
  description,
  before,
  after
})

export const ECOMMERCE_SHOWCASES = {
  product_set: {
    sceneName: '商品套图',
    effect: {
      before: img(
        'amateur smartphone photo of white wireless earbuds charging case on a gray desk, uneven indoor lighting, cluttered background',
        'landscape_4_3'
      ),
      after: img(
        'ecommerce product image set for white wireless earbuds, seven clean images in one layout: main product shot, pure white background, two lifestyle scenes, two macro detail shots, one selling point graphic, professional studio lighting',
        'landscape_4_3'
      ),
      caption: EFFECT_CAPTION
    },
    cases: [
      createCase(
        'product-set-1',
        '数码耳机套图',
        ['3C', '极简'],
        '单张实拍生成 7 张标准套图',
        img(
          'amateur smartphone photo of white wireless earbuds charging case on a gray desk, uneven indoor lighting, cluttered background',
          'landscape_4_3'
        ),
        img(
          'ecommerce product image set for white wireless earbuds, seven clean images in one layout: main product shot, pure white background, two lifestyle scenes, two macro detail shots, one selling point graphic, professional studio lighting',
          'landscape_4_3'
        )
      ),
      createCase(
        'product-set-2',
        '护肤品套图',
        ['美妆', '清新'],
        '浴室实拍生成主图、白底与场景图',
        img(
          'casual phone photo of a skincare serum bottle on a bathroom counter, mixed warm and cool lighting, cluttered toiletries',
          'landscape_4_3'
        ),
        img(
          'ecommerce product image set for a skincare serum bottle, seven images layout: hero shot, white background, bathroom lifestyle, morning routine scene, texture close-up, dropper detail, selling point graphic, fresh clean style',
          'landscape_4_3'
        )
      ),
      createCase(
        'product-set-3',
        '运动鞋套图',
        ['服饰', '运动'],
        '地面实拍生成多场景鞋类套图',
        img(
          'phone photo of white running shoes on a concrete floor, harsh overhead light, plain background',
          'landscape_4_3'
        ),
        img(
          'ecommerce product image set for white running shoes, seven images layout: main product shot, white background, outdoor running scene, urban lifestyle scene, sole detail, stitching close-up, selling point graphic, energetic sporty style',
          'landscape_4_3'
        )
      )
    ]
  },
  aplus: {
    sceneName: 'A+详情',
    effect: {
      before: img(
        'product photo of a stainless steel water bottle on a wooden table, plain background, simple studio lighting',
        'portrait_16_9'
      ),
      after: img(
        'Amazon A+ content page layout for a stainless steel water bottle, long vertical design with brand story banner, lifestyle scene, comparison chart, feature breakdown, clean typography, premium ecommerce design',
        'portrait_16_9'
      ),
      caption: EFFECT_CAPTION
    },
    cases: [
      createCase(
        'aplus-1',
        '保温杯 A+ 详情',
        ['家居', '高级'],
        '商品图生成品牌故事与功能解析模块',
        img(
          'product photo of a stainless steel water bottle on a wooden table, plain background, simple studio lighting',
          'portrait_16_9'
        ),
        img(
          'Amazon A+ content page layout for a stainless steel water bottle, long vertical design with brand story banner, lifestyle scene, comparison chart, feature breakdown, clean typography, premium ecommerce design',
          'portrait_16_9'
        )
      ),
      createCase(
        'aplus-2',
        '面霜 A+ 详情',
        ['美妆', '自然'],
        '突出成分、使用场景与前后对比',
        img(
          'skincare cream jar on a marble surface, soft daylight, minimal background',
          'portrait_16_9'
        ),
        img(
          'Amazon A+ content page for a skincare cream jar, long vertical layout with ingredient story, texture macro, daily routine scene, before and after comparison, certifications, clean natural aesthetic',
          'portrait_16_9'
        )
      ),
      createCase(
        'aplus-3',
        '料理机 A+ 详情',
        ['家电', '科技'],
        '参数、配件与使用步骤模块化呈现',
        img(
          'kitchen blender on a countertop, simple product photo, neutral background',
          'portrait_16_9'
        ),
        img(
          'Amazon A+ content page for a kitchen blender, long vertical layout with hero banner, accessory overview, step by step usage, specification table, comparison chart, modern tech style',
          'portrait_16_9'
        )
      )
    ]
  },
  wearing: {
    sceneName: '服饰穿搭',
    effect: {
      before: img(
        'flat lay photo of a beige knit sweater on white background, ecommerce clothing photo, soft shadow',
        'portrait_4_3'
      ),
      after: img(
        'fashion photography of a model wearing the beige knit sweater, full body, studio lighting, clean warm background, ecommerce lookbook style',
        'portrait_4_3'
      ),
      caption: EFFECT_CAPTION
    },
    cases: [
      createCase(
        'wearing-1',
        '针织衫上身',
        ['服饰', '通勤'],
        '平铺单品生成模特全身穿搭图',
        img(
          'flat lay photo of a beige knit sweater on white background, ecommerce clothing photo, soft shadow',
          'portrait_4_3'
        ),
        img(
          'fashion photography of a model wearing the beige knit sweater, full body, studio lighting, clean warm background, ecommerce lookbook style',
          'portrait_4_3'
        )
      ),
      createCase(
        'wearing-2',
        '连衣裙街拍',
        ['服饰', '度假'],
        '平铺裙装生成户外街拍上身图',
        img(
          'flat lay photo of a floral summer dress on a light background, clean ecommerce clothing shot',
          'portrait_4_3'
        ),
        img(
          'fashion street photography of a model wearing the floral summer dress, outdoor city scene, natural sunlight, editorial lookbook style',
          'portrait_4_3'
        )
      ),
      createCase(
        'wearing-3',
        '外套形象片',
        ['服饰', '户外'],
        '外套平铺生成户外模特形象大片',
        img(
          'flat lay photo of an olive green utility jacket on a neutral background, ecommerce clothing photo',
          'portrait_4_3'
        ),
        img(
          'outdoor fashion photography of a model wearing the olive green utility jacket, mountain trail background, golden hour light, lifestyle campaign style',
          'portrait_4_3'
        )
      )
    ]
  },
  replica: {
    sceneName: '爆款复刻',
    effect: {
      before: img(
        'viral social media product photo of a perfume bottle on silk fabric, dramatic light and shadow, luxury mood, high contrast',
        'portrait_4_3'
      ),
      after: img(
        'perfume bottle product photo in the same dramatic light and shadow style, silk fabric background, luxury advertising composition, refined retouching',
        'portrait_4_3'
      ),
      caption: EFFECT_CAPTION
    },
    cases: [
      createCase(
        'replica-1',
        '香水光影复刻',
        ['美妆', '高级'],
        '提取爆款光影与构图，复刻到自有商品',
        img(
          'viral social media product photo of a perfume bottle on silk fabric, dramatic light and shadow, luxury mood, high contrast',
          'portrait_4_3'
        ),
        img(
          'perfume bottle product photo in the same dramatic light and shadow style, silk fabric background, luxury advertising composition, refined retouching',
          'portrait_4_3'
        )
      ),
      createCase(
        'replica-2',
        '手袋杂志风复刻',
        ['服饰', '杂志'],
        '参考杂志构图生成同风格手袋大片',
        img(
          'fashion magazine product photo of a leather handbag on a bold red background, hard light, high fashion mood',
          'portrait_4_3'
        ),
        img(
          'leather handbag product photo replicating the bold red background and hard light magazine style, high fashion composition, premium retouching',
          'portrait_4_3'
        )
      ),
      createCase(
        'replica-3',
        '腕表冷调复刻',
        ['3C', '科技'],
        '复刻冷调光影与几何构图',
        img(
          'luxury watch product photo on dark geometric background, cool blue rim light, premium tech mood',
          'portrait_4_3'
        ),
        img(
          'luxury watch product photo replicating the dark geometric background and cool blue rim light, premium tech advertising style',
          'portrait_4_3'
        )
      )
    ]
  },
  detail_page: {
    sceneName: '电商详情页',
    effect: {
      before: img(
        'three product photos of a skincare serum bottle from different angles on a neutral gray background, simple studio shots',
        'landscape_4_3'
      ),
      after: img(
        'complete ecommerce detail page for a skincare serum, long vertical layout with hero visual, core selling points, usage scenes, multi-angle views, detail close-ups, specifications, premium clean design',
        'portrait_16_9'
      ),
      caption: EFFECT_CAPTION
    },
    cases: [
      createCase(
        'detail-page-1',
        '精华液详情页',
        ['美妆', '极简'],
        '3 张多视角图生成 6 模块完整详情页',
        img(
          'three product photos of a skincare serum bottle from different angles on a neutral gray background, simple studio shots',
          'landscape_4_3'
        ),
        img(
          'complete ecommerce detail page for a skincare serum, long vertical layout with hero visual, core selling points, usage scenes, multi-angle views, detail close-ups, specifications, premium clean design',
          'portrait_16_9'
        )
      ),
      createCase(
        'detail-page-2',
        '咖啡机详情页',
        ['家电', '高级'],
        '突出参数、工艺与使用步骤',
        img(
          'product photos of a home espresso machine from three angles on a light gray background',
          'landscape_4_3'
        ),
        img(
          'complete ecommerce detail page for a home espresso machine, long vertical layout with hero banner, core features, kitchen lifestyle scenes, structure breakdown, specification table, step by step guide, premium dark tone',
          'portrait_16_9'
        )
      ),
      createCase(
        'detail-page-3',
        '耳机详情页',
        ['3C', '科技'],
        '首屏、卖点、场景与参数模块组合',
        img(
          'product photos of white wireless headphones from front, side and top angles on a clean background',
          'landscape_4_3'
        ),
        img(
          'complete ecommerce detail page for white wireless headphones, long vertical layout with hero visual, selling points, lifestyle scenes, multi-angle views, structure analysis, spec table, futuristic clean design',
          'portrait_16_9'
        )
      )
    ]
  },
  change_bg: {
    sceneName: '商品换背景',
    effect: {
      before: img(
        'casual phone photo of a ceramic mug on a messy office desk, dim indoor lighting, cluttered background',
        'square_hd'
      ),
      after: img(
        'professional product photo of the same ceramic mug on a warm wooden table in a cozy home interior, soft natural window light, clean composition',
        'square_hd'
      ),
      caption: EFFECT_CAPTION
    },
    cases: [
      createCase(
        'change-bg-1',
        '马克杯换家居背景',
        ['家居', '温馨'],
        '保留杯子主体，替换为暖色家居场景',
        img(
          'casual phone photo of a ceramic mug on a messy office desk, dim indoor lighting, cluttered background',
          'square_hd'
        ),
        img(
          'professional product photo of the same ceramic mug on a warm wooden table in a cozy home interior, soft natural window light, clean composition',
          'square_hd'
        )
      ),
      createCase(
        'change-bg-2',
        '护肤品换户外背景',
        ['美妆', '自然'],
        '替换为自然光户外台面',
        img(
          'skincare bottle on a bathroom shelf, flat indoor lighting, busy background',
          'square_hd'
        ),
        img(
          'skincare bottle on a stone outdoor table with green plants and morning sunlight, fresh natural product photography',
          'square_hd'
        )
      ),
      createCase(
        'change-bg-3',
        '运动鞋换影棚背景',
        ['服饰', '运动'],
        '替换为专业影棚纯色背景',
        img(
          'running shoes on a carpet floor, warm indoor light, home background',
          'square_hd'
        ),
        img(
          'running shoes on a seamless studio backdrop, dramatic softbox lighting, clean commercial product photography',
          'square_hd'
        )
      )
    ]
  },
  white_bg: {
    sceneName: '商品白底图',
    effect: {
      before: img(
        'phone photo of a leather handbag on a patterned sofa, warm indoor light, casual background',
        'square_hd'
      ),
      after: img(
        'leather handbag isolated on pure white background, centered, soft natural shadow, even studio lighting, ecommerce standard',
        'square_hd'
      ),
      caption: EFFECT_CAPTION
    },
    cases: [
      createCase(
        'white-bg-1',
        '手袋白底',
        ['服饰', '过审'],
        '沙发实拍一键转纯白底',
        img(
          'phone photo of a leather handbag on a patterned sofa, warm indoor light, casual background',
          'square_hd'
        ),
        img(
          'leather handbag isolated on pure white background, centered, soft natural shadow, even studio lighting, ecommerce standard',
          'square_hd'
        )
      ),
      createCase(
        'white-bg-2',
        '耳机白底',
        ['3C', '过审'],
        '桌面实拍转平台标准白底图',
        img(
          'white wireless earbuds on a wooden desk, natural window light, visible desk texture',
          'square_hd'
        ),
        img(
          'white wireless earbuds charging case isolated on pure white background, centered, soft shadow, ecommerce standard product photo',
          'square_hd'
        )
      ),
      createCase(
        'white-bg-3',
        '水杯白底',
        ['家居', '过审'],
        '复杂背景一键清理为纯白底',
        img(
          'stainless steel water bottle on a kitchen counter with utensils and clutter',
          'square_hd'
        ),
        img(
          'stainless steel water bottle isolated on pure white background, centered, natural shadow, clean ecommerce product photo',
          'square_hd'
        )
      )
    ]
  },
  multi_view: {
    sceneName: '商品多视角图',
    effect: {
      before: img(
        'single front view product photo of a smart watch on a light gray background, centered',
        'square_hd'
      ),
      after: img(
        'multi-angle product photography of the same smart watch, eight views arranged in a clean grid: front, back, left, right, top, 45 degree, low angle, detail close-up, studio lighting',
        'square_hd'
      ),
      caption: EFFECT_CAPTION
    },
    cases: [
      createCase(
        'multi-view-1',
        '智能手表多视角',
        ['3C', '科技'],
        '单张正面图生成 8 个固定机位',
        img(
          'single front view product photo of a smart watch on a light gray background, centered',
          'square_hd'
        ),
        img(
          'multi-angle product photography of the same smart watch, eight views arranged in a clean grid: front, back, left, right, top, 45 degree, low angle, detail close-up, studio lighting',
          'square_hd'
        )
      ),
      createCase(
        'multi-view-2',
        '相机多视角',
        ['3C', '高级'],
        '单图补齐俯仰与细节视角',
        img(
          'front view product photo of a mirrorless camera on a neutral background',
          'square_hd'
        ),
        img(
          'multi-angle product photography of the same mirrorless camera, six views in a clean grid: front, top, side, 45 degree, low angle, lens detail, studio product lighting',
          'square_hd'
        )
      ),
      createCase(
        'multi-view-3',
        '座椅多视角',
        ['家居', '简约'],
        '单图生成结构多视角展示',
        img(
          'front view product photo of a modern lounge chair on a light background',
          'square_hd'
        ),
        img(
          'multi-angle product photography of the same modern lounge chair, six views in a clean grid: front, side, back, top, 45 degree, material detail, bright studio lighting',
          'square_hd'
        )
      )
    ]
  }
}

export function getEcommerceShowcase(scene) {
  return ECOMMERCE_SHOWCASES[scene] || null
}
