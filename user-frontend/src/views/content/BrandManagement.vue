<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  addBrandAsset,
  createBrand,
  deleteBrand,
  deleteBrandAsset,
  getBrandAssets,
  getBrands,
  updateBrand
} from '../../api/brand'
import { uploadMedia } from '../../api/media'

const loading = ref(false)
const saving = ref(false)
const brands = ref([])

const dialogVisible = ref(false)
const editingId = ref(null)
const form = reactive({
  name: '',
  industry: '',
  audience: '',
  tone: '',
  bannedWordsText: '',
  logoUrl: '',
  paletteText: '',
  fontsText: '',
  cases: '',
  productCatalog: '',
  visualSpec: '',
  toneGuidelines: '',
  forbiddenClaims: ''
})

const assetDrawer = ref(false)
const currentBrand = ref(null)
const assets = ref([])
const assetLoading = ref(false)
const assetForm = reactive({ assetType: 'image', name: '', url: '' })

// 图片上传与本地预览
const logoUploading = ref(false)
const logoLocalPreview = ref('')
const assetUploading = ref(false)
const assetLocalPreview = ref('')

const isImageAsset = (asset) => asset && (asset.assetType === 'image' || asset.assetType === 'logo')

const handleLogoFile = async (uploadFile) => {
  const file = uploadFile?.raw
  if (!file) return
  if (!file.type || !file.type.startsWith('image/')) {
    ElMessage.warning('Logo 仅支持图片格式')
    return
  }
  logoUploading.value = true
  try {
    const url = await uploadMedia(file)
    form.logoUrl = url
    logoLocalPreview.value = ''
    ElMessage.success('Logo 上传成功')
  } catch (e) {
    // 上传接口不可用时至少本地预览并提示
    logoLocalPreview.value = URL.createObjectURL(file)
    ElMessage.warning('上传失败，已使用本地预览；请填写可访问的 Logo 地址后再保存')
  } finally {
    logoUploading.value = false
  }
}

const handleAssetFile = async (uploadFile) => {
  const file = uploadFile?.raw
  if (!file) return
  if (!file.type || !file.type.startsWith('image/')) {
    ElMessage.warning('素材上传仅支持图片格式')
    return
  }
  assetUploading.value = true
  try {
    const url = await uploadMedia(file)
    assetForm.url = url
    assetLocalPreview.value = ''
    ElMessage.success('素材上传成功')
  } catch (e) {
    assetLocalPreview.value = URL.createObjectURL(file)
    ElMessage.warning('上传失败，已使用本地预览；请填写可访问的素材地址后再添加')
  } finally {
    assetUploading.value = false
  }
}

const dialogTitle = computed(() => (editingId.value ? '编辑品牌' : '新建品牌'))

const load = async () => {
  loading.value = true
  try {
    brands.value = await getBrands()
  } catch (e) {
    brands.value = []
  } finally {
    loading.value = false
  }
}

const resetForm = () => {
  editingId.value = null
  logoLocalPreview.value = ''
  Object.assign(form, {
    name: '',
    industry: '',
    audience: '',
    tone: '',
    bannedWordsText: '',
    logoUrl: '',
    paletteText: '',
    fontsText: '',
    cases: '',
    productCatalog: '',
    visualSpec: '',
    toneGuidelines: '',
    forbiddenClaims: ''
  })
}

const openCreate = () => {
  resetForm()
  dialogVisible.value = true
}

const openEdit = (brand) => {
  editingId.value = brand.id
  logoLocalPreview.value = ''
  Object.assign(form, {
    name: brand.name || '',
    industry: brand.industry || '',
    audience: brand.audience || '',
    tone: brand.tone || '',
    bannedWordsText: parseArrayText(brand.bannedWords),
    logoUrl: brand.logoUrl || '',
    paletteText: parseArrayText(brand.palette),
    fontsText: parseArrayText(brand.fonts),
    cases: brand.cases || '',
    productCatalog: brand.productCatalog || '',
    visualSpec: brand.visualSpec || '',
    toneGuidelines: brand.toneGuidelines || '',
    forbiddenClaims: brand.forbiddenClaims || ''
  })
  dialogVisible.value = true
}

const parseArrayText = (value) => {
  if (!value) return ''
  try {
    const arr = JSON.parse(value)
    return Array.isArray(arr) ? arr.join('，') : ''
  } catch (e) {
    return ''
  }
}

const toArray = (text) =>
  (text || '')
    .split(/[,，\n]/)
    .map((s) => s.trim())
    .filter(Boolean)

const handleSave = async () => {
  if (!form.name.trim()) {
    ElMessage.warning('请输入品牌名称')
    return
  }
  const payload = {
    name: form.name.trim(),
    industry: form.industry || undefined,
    audience: form.audience || undefined,
    tone: form.tone || undefined,
    bannedWords: toArray(form.bannedWordsText),
    logoUrl: form.logoUrl || undefined,
    palette: toArray(form.paletteText),
    fonts: toArray(form.fontsText),
    cases: form.cases || undefined,
    productCatalog: form.productCatalog || undefined,
    visualSpec: form.visualSpec || undefined,
    toneGuidelines: form.toneGuidelines || undefined,
    forbiddenClaims: form.forbiddenClaims || undefined
  }
  saving.value = true
  try {
    if (editingId.value) {
      await updateBrand(editingId.value, payload)
      ElMessage.success('品牌已更新')
    } else {
      await createBrand(payload)
      ElMessage.success('品牌已创建')
    }
    dialogVisible.value = false
    await load()
  } catch (e) {
    // 拦截器已提示
  } finally {
    saving.value = false
  }
}

const handleDelete = async (brand) => {
  try {
    await ElMessageBox.confirm(`确认删除品牌「${brand.name}」？`, '删除品牌', {
      type: 'warning',
      confirmButtonText: '删除',
      cancelButtonText: '取消'
    })
    await deleteBrand(brand.id)
    ElMessage.success('已删除')
    await load()
  } catch (e) {
    // 取消或失败
  }
}

const openAssets = async (brand) => {
  currentBrand.value = brand
  assetDrawer.value = true
  await loadAssets()
}

const loadAssets = async () => {
  if (!currentBrand.value) return
  assetLoading.value = true
  try {
    assets.value = await getBrandAssets(currentBrand.value.id)
  } catch (e) {
    assets.value = []
  } finally {
    assetLoading.value = false
  }
}

const handleAddAsset = async () => {
  if (!assetForm.url.trim()) {
    ElMessage.warning('请输入素材地址')
    return
  }
  try {
    await addBrandAsset(currentBrand.value.id, {
      assetType: assetForm.assetType,
      name: assetForm.name || undefined,
      url: assetForm.url.trim()
    })
    assetForm.name = ''
    assetForm.url = ''
    assetLocalPreview.value = ''
    ElMessage.success('素材已添加')
    await loadAssets()
  } catch (e) {
    // 拦截器已提示
  }
}

const handleDeleteAsset = async (asset) => {
  try {
    await deleteBrandAsset(asset.id)
    ElMessage.success('已删除')
    await loadAssets()
  } catch (e) {
    // 拦截器已提示
  }
}

onMounted(load)
</script>

<template>
  <div class="brand-page">
    <div class="page-header">
      <div>
        <h1 class="page-title">品牌资产</h1>
        <p class="page-desc">沉淀品牌语气、受众、禁用词与视觉素材，生成时自动注入品牌档案</p>
      </div>
      <el-button type="primary" @click="openCreate">新建品牌</el-button>
    </div>

    <div v-loading="loading" class="brand-grid">
      <div v-for="brand in brands" :key="brand.id" class="brand-card">
        <div class="brand-head">
          <div class="brand-name">{{ brand.name }}</div>
          <el-tag v-if="brand.industry" size="small" effect="plain">{{ brand.industry }}</el-tag>
        </div>
        <div class="brand-meta">
          <div v-if="brand.audience"><span class="meta-label">受众</span>{{ brand.audience }}</div>
          <div v-if="brand.tone"><span class="meta-label">语气</span>{{ brand.tone }}</div>
          <div v-if="brand.bannedWords">
            <span class="meta-label">禁用词</span>{{ parseArrayText(brand.bannedWords) }}
          </div>
        </div>
        <div class="brand-actions">
          <el-button text size="small" @click="openAssets(brand)">素材</el-button>
          <el-button text size="small" type="primary" @click="openEdit(brand)">编辑</el-button>
          <el-button text size="small" type="danger" @click="handleDelete(brand)">删除</el-button>
        </div>
      </div>
      <div v-if="!loading && !brands.length" class="empty-card">
        还没有品牌档案，点击右上角「新建品牌」开始沉淀品牌资产
      </div>
    </div>

    <el-dialog v-model="dialogVisible" :title="dialogTitle" width="min(560px, 94vw)">
      <el-form :model="form" label-position="top">
        <el-form-item label="品牌名称" required>
          <el-input v-model="form.name" maxlength="100" placeholder="如：花西子" />
        </el-form-item>
        <div class="form-row">
          <el-form-item label="行业">
            <el-input v-model="form.industry" placeholder="如：美妆" />
          </el-form-item>
          <el-form-item label="语气风格">
            <el-input v-model="form.tone" placeholder="如：东方美学、专业理性" />
          </el-form-item>
        </div>
        <el-form-item label="目标受众">
          <el-input v-model="form.audience" placeholder="如：25-35 岁一线城市女性" />
        </el-form-item>
        <el-form-item label="禁用词（逗号分隔）">
          <el-input v-model="form.bannedWordsText" placeholder="最，第一，绝对" />
        </el-form-item>
        <el-form-item label="Logo">
          <div class="media-field">
            <el-input v-model="form.logoUrl" placeholder="https://..." />
            <el-upload
              :auto-upload="false"
              :show-file-list="false"
              accept="image/*"
              :on-change="handleLogoFile"
            >
              <el-button :loading="logoUploading">上传</el-button>
            </el-upload>
          </div>
          <div v-if="form.logoUrl || logoLocalPreview" class="media-preview">
            <el-image :src="form.logoUrl || logoLocalPreview" fit="contain" />
            <span v-if="logoLocalPreview" class="media-preview-tip">本地预览（未上传）</span>
          </div>
        </el-form-item>
        <div class="form-row">
          <el-form-item label="品牌色（逗号分隔）">
            <el-input v-model="form.paletteText" placeholder="#000000，#D4A857" />
          </el-form-item>
          <el-form-item label="字体（逗号分隔）">
            <el-input v-model="form.fontsText" placeholder="思源黑体，Futura" />
          </el-form-item>
        </div>
        <el-form-item label="优秀案例">
          <el-input
            v-model="form.cases"
            type="textarea"
            :rows="3"
            placeholder="记录品牌过往优秀内容特征"
          />
        </el-form-item>
        <el-form-item label="产品目录">
          <el-input
            v-model="form.productCatalog"
            type="textarea"
            :rows="3"
            placeholder='产品名称、卖点与价格，可填 JSON 或文本，如 [{"name":"防晒霜","price":129}]'
          />
        </el-form-item>
        <el-form-item label="视觉规范">
          <el-input
            v-model="form.visualSpec"
            type="textarea"
            :rows="3"
            placeholder='画面风格、构图与配色要求，可填 JSON 或文本'
          />
        </el-form-item>
        <el-form-item label="语气规范">
          <el-input
            v-model="form.toneGuidelines"
            type="textarea"
            :rows="3"
            placeholder="称呼、句式、表达习惯与需避免的语气"
          />
        </el-form-item>
        <el-form-item label="禁用声明">
          <el-input
            v-model="form.forbiddenClaims"
            type="textarea"
            :rows="3"
            placeholder='不可出现的功效或绝对化声明，可填 JSON 或文本'
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="handleSave">保存</el-button>
      </template>
    </el-dialog>

    <el-drawer
      v-model="assetDrawer"
      class="resizable-drawer"
      :title="`品牌素材 · ${currentBrand?.name || ''}`"
      size="min(420px, 94vw)"
      resizable
    >
      <div class="asset-form">
        <el-select v-model="assetForm.assetType" style="width: 120px">
          <el-option label="图片" value="image" />
          <el-option label="Logo" value="logo" />
          <el-option label="字体" value="font" />
          <el-option label="色板" value="color" />
          <el-option label="文档" value="doc" />
        </el-select>
        <el-input v-model="assetForm.name" placeholder="素材名称（可选）" style="flex: 1" />
        <el-input v-model="assetForm.url" placeholder="素材地址 https://..." style="flex: 1" />
        <el-upload
          :auto-upload="false"
          :show-file-list="false"
          accept="image/*"
          :on-change="handleAssetFile"
        >
          <el-button :loading="assetUploading">上传</el-button>
        </el-upload>
        <el-button type="primary" @click="handleAddAsset">添加</el-button>
      </div>
      <div v-if="assetForm.url || assetLocalPreview" class="media-preview asset-preview">
        <el-image :src="assetForm.url || assetLocalPreview" fit="contain" />
        <span v-if="assetLocalPreview" class="media-preview-tip">本地预览（未上传）</span>
      </div>
      <el-table v-loading="assetLoading" :data="assets" size="small" empty-text="暂无素材">
        <el-table-column prop="assetType" label="类型" width="70" />
        <el-table-column label="预览" width="64">
          <template #default="{ row }">
            <el-image
              v-if="isImageAsset(row) && row.url"
              :src="row.url"
              :preview-src-list="[row.url]"
              preview-teleported
              fit="cover"
              class="asset-thumb"
            />
            <span v-else class="muted">-</span>
          </template>
        </el-table-column>
        <el-table-column prop="name" label="名称" min-width="100" show-overflow-tooltip />
        <el-table-column label="地址" min-width="140" show-overflow-tooltip>
          <template #default="{ row }">
            <a :href="row.url" target="_blank" rel="noopener">{{ row.url }}</a>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="70">
          <template #default="{ row }">
            <el-button text size="small" type="danger" @click="handleDeleteAsset(row)"
              >删除</el-button
            >
          </template>
        </el-table-column>
      </el-table>
    </el-drawer>
  </div>
</template>

<style scoped>
.brand-page {
  max-width: 1280px;
  margin: 0 auto;
  padding: 32px clamp(16px, 7vw, 100px) 80px;
}

@media (max-width: 1200px) {
  .brand-page {
    padding: 24px 24px 60px;
  }
}

@media (max-width: 720px) {
  .brand-page {
    padding: 20px 16px 48px;
  }
}

.page-header {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  margin-bottom: 24px;
}

.page-title {
  font-family: var(--ds-font-display, 'Fraunces', 'Noto Serif SC', serif);
  font-size: 28px;
  font-weight: 700;
  color: var(--ds-text, #1a1814);
  margin: 0 0 8px;
}

.page-desc {
  font-size: 14px;
  color: var(--ds-text-tertiary, #9a9483);
  margin: 0;
}

.brand-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(300px, 1fr));
  gap: 16px;
}

.brand-card {
  background: var(--ds-bg-elevated, #fff);
  border: 1px solid var(--ds-border, #ebe5d6);
  border-radius: 14px;
  padding: 18px;
  box-shadow: var(--ds-shadow, 0 1px 2px rgba(26, 24, 20, 0.04));
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.brand-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.brand-name {
  font-size: 17px;
  font-weight: 700;
  color: var(--ds-text, #1a1814);
}

.brand-meta {
  font-size: 13px;
  color: var(--ds-text-secondary, #6b6456);
  display: flex;
  flex-direction: column;
  gap: 6px;
  min-height: 40px;
}

.meta-label {
  display: inline-block;
  min-width: 48px;
  color: var(--ds-text-tertiary, #9a9483);
}

.brand-actions {
  display: flex;
  justify-content: flex-end;
  gap: 4px;
}

.empty-card {
  grid-column: 1 / -1;
  padding: 48px;
  text-align: center;
  color: var(--ds-text-tertiary, #9a9483);
  border: 1px dashed var(--ds-border, #ebe5d6);
  border-radius: 14px;
}

.form-row {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 12px;
}

.asset-form {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-bottom: 12px;
}

.media-field {
  display: flex;
  width: 100%;
  gap: 8px;
}

.media-preview {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-top: 8px;
}

.media-preview :deep(.el-image) {
  width: 64px;
  height: 64px;
  border: 1px solid var(--ds-border, #ebe5d6);
  border-radius: 8px;
  background: var(--ds-bg-page, #f5f0e2);
}

.media-preview-tip,
.muted {
  font-size: 12px;
  color: var(--ds-text-tertiary, #9a9483);
}

.asset-preview {
  margin-bottom: 12px;
}

.asset-thumb {
  width: 36px;
  height: 36px;
  border-radius: 6px;
  border: 1px solid var(--ds-border, #ebe5d6);
}
</style>
