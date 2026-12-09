<script setup>
import { ref, reactive, computed, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { generateDbDesign, optimizeSql, securityReview } from '../../api/dbDesign'
import { toHtml } from '../../utils/markdown'
import PointsEstimate from '../../components/PointsEstimate.vue'
import { getFeaturePoints } from '../../api/featurePoints'
import { getPoints } from '../../api/generate'
import { estimatePointsByFeature } from '../../api/points'
import { useTemplatePrefill } from '../../composables/useTemplatePrefill'
import { downloadBlob, safeFileName } from '../../utils/download'

const points = ref(null)
const featureCosts = ref({})

const fetchPoints = () => {
  getPoints()
    .then((v) => {
      points.value = v
    })
    .catch(() => {})
}

getFeaturePoints()
  .then((list) => {
    const map = {}
    ;(list || []).forEach((f) => {
      map[f.featureCode] = f.pointsCost
    })
    featureCosts.value = map
  })
  .catch(() => {})

fetchPoints()

const mode = ref('design')

// 三种模式使用不同的功能码，需分别校验开放状态与积分价格，
// 否则会因单个功能码未开放而误禁用整页按钮
const FEATURE_CODES = {
  design: 'db_design_generate',
  optimize: 'data_optimize',
  security: 'data_security_audit'
}
const featureStates = ref({})

const fetchFeatureState = async (code) => {
  try {
    const res = await estimatePointsByFeature(code)
    featureStates.value = {
      ...featureStates.value,
      [code]: {
        cost: res?.cost || 0,
        enabled: res?.enabled !== false && res?.hasPermission !== false
      }
    }
  } catch (e) {
    // 预估接口失败时不阻断操作，价格回退到积分配置表
    featureStates.value = {
      ...featureStates.value,
      [code]: { cost: featureCosts.value[code] || 0, enabled: true }
    }
  }
}

Object.values(FEATURE_CODES).forEach(fetchFeatureState)

const modes = [
  { label: '从需求生成设计', value: 'design' },
  { label: 'SQL优化', value: 'optimize' },
  { label: 'SQL安全审查', value: 'security' }
]

const form = reactive({
  requirement: '',
  sql: '',
  databaseType: 'MySQL'
})

useTemplatePrefill(form, { fallbackField: 'requirement' })

const databaseTypes = ['MySQL', 'PostgreSQL', 'SQLite', 'SQL Server', 'Oracle']

const loading = ref(false)
const result = ref(null)
const activeTab = ref('content')
const formRef = ref()
// 请求序号：切换模式后让旧请求结果失效，避免不同模式的内容串页
const requestSeq = ref(0)

// 切换设计模式时清空旧结果、重置 Tab 与表单校验状态
watch(mode, () => {
  requestSeq.value++
  loading.value = false
  result.value = null
  activeTab.value = 'content'
  formRef.value?.clearValidate()
})

const currentFeatureState = computed(() => {
  const code = FEATURE_CODES[mode.value]
  return featureStates.value[code] || null
})

// 当前模式的开放状态：未拿到预估结果前保持可用，避免首屏闪现「未开放」
const featureEnabled = computed(() => {
  const state = currentFeatureState.value
  return state ? state.enabled : true
})

const currentCost = computed(() => {
  const state = currentFeatureState.value
  if (state) return state.cost || 0
  return featureCosts.value[FEATURE_CODES[mode.value]] || 0
})

const currentLabel = computed(() => {
  const labelMap = {
    design: '数据库设计',
    optimize: 'SQL优化',
    security: 'SQL安全审查'
  }
  return labelMap[mode.value] || ''
})

const handleGenerate = async () => {
  if (!featureEnabled.value) {
    ElMessage.warning('该功能暂未开放')
    return
  }
  if (mode.value === 'design' && !form.requirement.trim()) {
    ElMessage.warning('请输入业务需求')
    return
  }
  if ((mode.value === 'optimize' || mode.value === 'security') && !form.sql.trim()) {
    ElMessage.warning('请输入SQL语句')
    return
  }

  const seq = ++requestSeq.value
  loading.value = true
  result.value = null
  try {
    let data
    if (mode.value === 'design') {
      data = await generateDbDesign({
        requirement: form.requirement,
        databaseType: form.databaseType
      })
    } else if (mode.value === 'optimize') {
      data = await optimizeSql({
        sql: form.sql
      })
    } else {
      data = await securityReview({
        sql: form.sql
      })
    }
    if (seq !== requestSeq.value) return
    result.value = data
    ElMessage.success(currentLabel.value + '完成')
    fetchPoints()
  } catch (e) {
    if (seq === requestSeq.value) {
      ElMessage.error('操作失败，请重试')
    }
  } finally {
    if (seq === requestSeq.value) {
      loading.value = false
    }
  }
}

const copyContent = () => {
  if (result.value?.content) {
    navigator.clipboard
      .writeText(result.value.content)
      .then(() => {
        ElMessage.success('已复制到剪贴板')
      })
      .catch(() => {})
  }
}

const copyMermaid = () => {
  if (result.value?.erDiagramCode) {
    navigator.clipboard
      .writeText(result.value.erDiagramCode)
      .then(() => {
        ElMessage.success('已复制Mermaid代码')
      })
      .catch(() => {})
  }
}

// 标识符按数据库方言加引号
const quoteName = (name) => {
  const raw = String(name || '')
    .trim()
    .replace(/^[`"[\]]+|[`"[\]]+$/g, '')
  if (!raw) return ''
  if (form.databaseType === 'MySQL') return '`' + raw + '`'
  if (form.databaseType === 'SQL Server') return '[' + raw + ']'
  return '"' + raw + '"'
}

const escapeSql = (value) => String(value == null ? '' : value).replace(/'/g, "''")

// 各数据库的自增语法不同，按方言生成
const autoIncrementClause = () => {
  switch (form.databaseType) {
    case 'MySQL':
      return ' AUTO_INCREMENT'
    case 'PostgreSQL':
    case 'Oracle':
      return ' GENERATED BY DEFAULT AS IDENTITY'
    case 'SQL Server':
      return ' IDENTITY(1,1)'
    case 'SQLite':
      return ' AUTOINCREMENT'
    default:
      return ' AUTO_INCREMENT'
  }
}

// 由表结构生成 DDL，按 MySQL / PostgreSQL / Oracle 等方言分支处理
const buildDdl = () => {
  const tables = result.value?.tables || []
  const isMySql = form.databaseType === 'MySQL'
  const supportsCommentOn = ['PostgreSQL', 'Oracle'].includes(form.databaseType)
  return tables
    .map((table) => {
      const lines = []
      const comments = []
      ;(table.columns || []).forEach((col) => {
        let line = '  ' + quoteName(col.name) + ' ' + (col.type || 'VARCHAR(255)')
        if (col.autoIncrement) line += autoIncrementClause()
        if (!col.nullable) line += ' NOT NULL'
        if (col.defaultValue) line += ` DEFAULT '${escapeSql(col.defaultValue)}'`
        if (isMySql && col.comment) line += ` COMMENT '${escapeSql(col.comment)}'`
        if (supportsCommentOn && col.comment) {
          comments.push(
            `COMMENT ON COLUMN ${quoteName(table.name)}.${quoteName(col.name)} IS '${escapeSql(col.comment)}';`
          )
        }
        lines.push(line)
      })
      if (table.primaryKey) {
        lines.push('  PRIMARY KEY (' + quoteName(table.primaryKey) + ')')
      }
      if (isMySql) {
        ;(table.indexes || []).forEach((idx) => {
          const text = String(idx)
          lines.push(
            '  INDEX ' +
              (text.includes('(') ? text : quoteName(text) + ' (' + quoteName(text) + ')')
          )
        })
      }
      let ddl = 'CREATE TABLE ' + quoteName(table.name) + ' (\n' + lines.join(',\n') + '\n)'
      if (isMySql && table.comment) {
        ddl += ` COMMENT='${escapeSql(table.comment)}'`
      }
      ddl += ';'
      if (supportsCommentOn && table.comment) {
        comments.push(
          `COMMENT ON TABLE ${quoteName(table.name)} IS '${escapeSql(table.comment)}';`
        )
      }
      // 非 MySQL 方言用独立 CREATE INDEX 语句，避免把 MySQL 内联索引写进 DDL
      const indexStatements = isMySql
        ? []
        : (table.indexes || []).map((idx) => {
            const text = String(idx || '').trim()
            const matched = text.match(/^([^\s(]+)\s*\((.+)\)$/)
            const name = matched ? matched[1].trim() : text
            const cols = matched ? matched[2] : text
            const colSql = cols
              .split(',')
              .map((c) => quoteName(c.trim()))
              .filter(Boolean)
              .join(', ')
            return `CREATE INDEX ${quoteName(name)} ON ${quoteName(table.name)} (${colSql});`
          })
      return [ddl, ...comments, ...indexStatements].join('\n')
    })
    .join('\n\n')
}

const ddlText = computed(() => buildDdl())

const copyDdl = () => {
  if (!ddlText.value) {
    ElMessage.warning('暂无可复制的 DDL')
    return
  }
  navigator.clipboard
    .writeText(ddlText.value)
    .then(() => {
      ElMessage.success('已复制 DDL')
    })
    .catch(() => {})
}

const downloadDdl = () => {
  if (!ddlText.value) {
    ElMessage.warning('暂无可下载的 DDL')
    return
  }
  const name = `${safeFileName('database-design')}-${Date.now()}.sql`
  downloadBlob(new Blob([ddlText.value], { type: 'text/plain;charset=utf-8' }), name)
  ElMessage.success('已下载 DDL')
}

const downloadErDiagram = () => {
  if (!result.value?.erDiagramCode) {
    ElMessage.warning('暂无 ER 图数据')
    return
  }
  const name = `${safeFileName('er-diagram')}-${Date.now()}.mmd`
  downloadBlob(
    new Blob([result.value.erDiagramCode], { type: 'text/plain;charset=utf-8' }),
    name
  )
  ElMessage.success('已下载 ER 图源')
}

/* ---------- 轻量 SVG ER 图 ---------- */
// 布局常量：固定实体宽度，按每行 3 个排列
const ER_BOX_W = 220
const ER_HEADER_H = 32
const ER_ROW_H = 22
const ER_COLS = 3
const ER_GAP_X = 48
const ER_GAP_Y = 44
const ER_PAD = 24
const ER_MAX_FIELDS = 10

const escapeXml = (value) =>
  String(value == null ? '' : value)
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
    .replace(/'/g, '&apos;')

const clipText = (value, max) => {
  const text = String(value == null ? '' : value)
  return text.length > max ? text.slice(0, max - 1) + '…' : text
}

// 从外键描述中匹配被引用表名，绘制关系连线
const collectRelations = (tables) => {
  const relations = []
  const seen = new Set()
  tables.forEach((table) => {
    (table.foreignKeys || []).forEach((fk) => {
      const text = String(fk || '').toLowerCase()
      const target = tables.find(
        (t) => t.name && t.name !== table.name && text.includes(String(t.name).toLowerCase())
      )
      if (!target) return
      const key = table.name + '->' + target.name
      if (seen.has(key)) return
      seen.add(key)
      relations.push({ from: table.name, to: target.name })
    })
  })
  return relations
}

// 根据表与关系数据生成 SVG（无关系时仅渲染实体框）
const buildErSvg = (tables) => {
  if (!tables || !tables.length) return ''
  const boxes = []
  let rowY = ER_PAD
  let rowHeight = 0
  tables.forEach((table, index) => {
    const columns = table.columns || []
    const visible = columns.slice(0, ER_MAX_FIELDS)
    const extra = columns.length > ER_MAX_FIELDS ? 1 : 0
    const height = ER_HEADER_H + (visible.length + extra) * ER_ROW_H + 8
    const col = index % ER_COLS
    if (col === 0 && index > 0) {
      rowY += rowHeight + ER_GAP_Y
      rowHeight = 0
    }
    const x = ER_PAD + col * (ER_BOX_W + ER_GAP_X)
    boxes.push({ table, x, y: rowY, w: ER_BOX_W, h: height, visible, extra })
    rowHeight = Math.max(rowHeight, height)
  })
  const width = ER_PAD * 2 + ER_COLS * ER_BOX_W + (ER_COLS - 1) * ER_GAP_X
  const height = rowY + rowHeight + ER_PAD
  const boxMap = {}
  boxes.forEach((box) => {
    boxMap[box.table.name] = box
  })

  // 关系连线先绘制，实体框覆盖在上层
  const relations = collectRelations(tables)
  let lineSvg = ''
  relations.forEach((rel) => {
    const from = boxMap[rel.from]
    const to = boxMap[rel.to]
    if (!from || !to) return
    const x1 = from.x + from.w / 2
    const y1 = from.y + from.h / 2
    const x2 = to.x + to.w / 2
    const y2 = to.y + to.h / 2
    lineSvg += `<line x1="${x1}" y1="${y1}" x2="${x2}" y2="${y2}" stroke="#4D6BFE" stroke-opacity="0.45" stroke-width="1.5" stroke-dasharray="5 4" marker-end="url(#er-arrow)" />`
  })

  let boxSvg = ''
  boxes.forEach((box) => {
    const table = box.table
    boxSvg += `<g><rect x="${box.x}" y="${box.y}" width="${box.w}" height="${box.h}" rx="10" fill="#FFFFFF" stroke="#E5E6EB" />`
    boxSvg += `<rect x="${box.x}" y="${box.y}" width="${box.w}" height="${ER_HEADER_H}" rx="10" fill="#4D6BFE" />`
    boxSvg += `<rect x="${box.x}" y="${box.y + ER_HEADER_H - 10}" width="${box.w}" height="10" fill="#4D6BFE" />`
    boxSvg += `<text x="${box.x + 12}" y="${box.y + 21}" font-size="13" font-weight="600" fill="#FFFFFF" font-family="Microsoft YaHei, sans-serif">${escapeXml(clipText(table.name, 22))}</text>`
    box.visible.forEach((col, i) => {
      const rowTop = box.y + ER_HEADER_H + i * ER_ROW_H
      const baseline = rowTop + 15
      boxSvg += `<line x1="${box.x}" y1="${rowTop}" x2="${box.x + box.w}" y2="${rowTop}" stroke="#F0F1F5" />`
      boxSvg += `<text x="${box.x + 12}" y="${baseline}" font-size="11" fill="#1D2129" font-family="Microsoft YaHei, sans-serif">${escapeXml(clipText(col.name, 18))}</text>`
      boxSvg += `<text x="${box.x + box.w - 12}" y="${baseline}" font-size="10" fill="#86909C" text-anchor="end" font-family="Microsoft YaHei, sans-serif">${escapeXml(clipText(col.type, 16))}</text>`
    })
    if (box.extra) {
      const baseline = box.y + ER_HEADER_H + box.visible.length * ER_ROW_H + 15
      boxSvg += `<text x="${box.x + 12}" y="${baseline}" font-size="11" fill="#86909C" font-family="Microsoft YaHei, sans-serif">…</text>`
    }
    boxSvg += '</g>'
  })

  return `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 ${width} ${height}" width="100%" role="img" aria-label="ER 图"><defs><marker id="er-arrow" markerWidth="10" markerHeight="10" refX="9" refY="3" orient="auto" markerUnits="strokeWidth"><path d="M0,0 L0,6 L9,3 z" fill="#4D6BFE" /></marker></defs><rect width="100%" height="100%" fill="#FFFFFF" />${lineSvg}${boxSvg}</svg>`
}

const erSvg = computed(() => buildErSvg(result.value?.tables || []))

const downloadErSvg = () => {
  if (!erSvg.value) {
    ElMessage.warning('暂无表结构，无法生成 ER 图')
    return
  }
  const name = `${safeFileName('er-diagram')}-${Date.now()}.svg`
  downloadBlob(new Blob([erSvg.value], { type: 'image/svg+xml;charset=utf-8' }), name)
  ElMessage.success('已下载 ER 图 SVG')
}
</script>

<template>
  <div class="office-page">
    <div class="page-inner">
      <div class="section-header">
        <h1 class="section-title">数据库设计助手</h1>
        <p class="section-subtitle">用自然语言描述业务需求，AI自动生成完整的数据库设计方案</p>
      </div>

      <div class="row">
        <div class="col-left">
          <el-card shadow="never" class="panel-card">
            <template #header>
              <span class="card-title">选择模式</span>
            </template>

            <el-radio-group v-model="mode">
              <el-radio-button v-for="m in modes" :key="m.value" :label="m.value">
                {{ m.label }}
              </el-radio-button>
            </el-radio-group>
          </el-card>

          <el-card shadow="never" class="panel-card" style="margin-top: 16px">
            <template #header>
              <span class="card-title">{{ currentLabel }}</span>
            </template>

            <el-form ref="formRef" label-position="top">
              <el-form-item v-if="mode === 'design'" label="业务需求描述" required>
                <el-input
                  v-model="form.requirement"
                  type="textarea"
                  :rows="6"
                  placeholder="例如：设计一个博客系统，包含用户、文章、评论、分类等实体。用户可以发布文章，文章可以有多个分类，评论属于某个文章和用户..."
                  maxlength="800"
                  show-word-limit
                />
              </el-form-item>

              <el-form-item v-if="mode === 'design'" label="数据库类型">
                <el-select v-model="form.databaseType" placeholder="选择数据库类型">
                  <el-option v-for="t in databaseTypes" :key="t" :label="t" :value="t" />
                </el-select>
              </el-form-item>

              <el-form-item v-if="mode !== 'design'" label="SQL语句" required>
                <el-input
                  v-model="form.sql"
                  type="textarea"
                  :rows="8"
                  placeholder="例如：SELECT * FROM users WHERE name LIKE '%test%' AND status = 1 ORDER BY created_at DESC"
                  maxlength="1000"
                  show-word-limit
                />
              </el-form-item>
            </el-form>

            <div v-if="loading" class="loading-inline">
              <div class="spinner"></div>
              <span>AI正在分析...</span>
            </div>

            <PointsEstimate
              :balance="points ?? 0"
              :cost="currentCost"
              :feature-label="currentLabel"
              :enabled="featureEnabled"
            />

            <div class="action-row">
              <el-button
                type="primary"
                :loading="loading"
                :disabled="!featureEnabled"
                @click="handleGenerate"
                >开始{{ mode === 'design' ? '生成' : '分析' }}</el-button
              >
            </div>
          </el-card>
        </div>

        <div class="col-right">
          <el-card v-if="result" shadow="never" class="panel-card">
            <template #header>
              <div class="card-header">
                <span class="card-title">{{
                  mode === 'design'
                    ? '数据库设计方案'
                    : mode === 'optimize'
                      ? 'SQL优化结果'
                      : '安全审查报告'
                }}</span>
                <div class="header-actions">
                  <el-button size="small" text @click="copyContent">复制内容</el-button>
                  <el-button
                    v-if="mode === 'design' && result.tables && result.tables.length"
                    size="small"
                    text
                    @click="downloadDdl"
                    >下载 DDL</el-button
                  >
                  <el-button v-if="result.erDiagramCode" size="small" text @click="copyMermaid"
                    >复制Mermaid</el-button
                  >
                  <el-button
                    v-if="result.erDiagramCode"
                    size="small"
                    text
                    @click="downloadErDiagram"
                    >下载 ER 图源</el-button
                  >
                </div>
              </div>
            </template>

            <el-tabs v-model="activeTab" type="card">
              <el-tab-pane label="分析报告" name="content">
                <div class="markdown-body" v-html="toHtml(result.content || '')"></div>
              </el-tab-pane>

              <el-tab-pane v-if="mode === 'design'" label="表结构" name="tables">
                <div v-if="result.tables && result.tables.length" class="tables-list">
                  <div v-for="table in result.tables" :key="table.name" class="table-item">
                    <div class="table-header">
                      <span class="table-name">{{ table.name }}</span>
                      <span class="table-comment">{{ table.comment }}</span>
                    </div>
                    <div class="table-columns">
                      <table class="columns-table">
                        <thead>
                          <tr>
                            <th>字段名</th>
                            <th>类型</th>
                            <th>注释</th>
                            <th>可空</th>
                            <th>默认值</th>
                          </tr>
                        </thead>
                        <tbody>
                          <tr v-for="col in table.columns" :key="col.name">
                            <td>{{ col.name }}</td>
                            <td>{{ col.type }}</td>
                            <td>{{ col.comment }}</td>
                            <td>{{ col.nullable ? '是' : '否' }}</td>
                            <td>{{ col.defaultValue || '-' }}</td>
                          </tr>
                        </tbody>
                      </table>
                    </div>
                    <div v-if="table.primaryKey" class="table-pk">
                      <span class="pk-label">主键：</span>
                      <span>{{ table.primaryKey }}</span>
                    </div>
                    <div v-if="table.indexes && table.indexes.length" class="table-indexes">
                      <span class="index-label">索引：</span>
                      <span v-for="(idx, i) in table.indexes" :key="i" class="index-tag">{{
                        idx
                      }}</span>
                    </div>
                  </div>
                </div>
                <div v-else class="empty-hint">暂无表结构数据</div>
              </el-tab-pane>

              <el-tab-pane
                v-if="mode === 'design' && result.tables && result.tables.length"
                label="DDL"
                name="ddl"
              >
                <div class="ddl-block">
                  <div class="ddl-toolbar">
                    <span class="ddl-tip">DDL 由当前表结构生成，请按目标数据库方言微调。</span>
                    <div class="header-actions">
                      <el-button size="small" text @click="copyDdl">复制 DDL</el-button>
                      <el-button size="small" text @click="downloadDdl">下载 DDL</el-button>
                    </div>
                  </div>
                  <pre class="ddl-code">{{ ddlText }}</pre>
                </div>
              </el-tab-pane>

              <el-tab-pane v-if="mode === 'design'" label="ER图" name="er">
                <div v-if="erSvg || result.erDiagramCode" class="er-diagram">
                  <div class="er-toolbar">
                    <span class="er-tip"
                      >依据表结构与外键描述自动绘制 SVG ER 图，可下载 SVG 或使用下方 Mermaid 源。</span
                    >
                    <div class="header-actions">
                      <el-button
                        v-if="erSvg"
                        size="small"
                        text
                        @click="downloadErSvg"
                        >下载 SVG</el-button
                      >
                      <el-button v-if="result.erDiagramCode" size="small" text @click="copyMermaid"
                        >复制 Mermaid</el-button
                      >
                      <el-button
                        v-if="result.erDiagramCode"
                        size="small"
                        text
                        @click="downloadErDiagram"
                        >下载 ER 图源</el-button
                      >
                    </div>
                  </div>
                  <!-- 轻量 SVG 渲染：实体框 + 关系连线 -->
                  <div v-if="erSvg" class="er-svg-wrap" v-html="erSvg"></div>
                  <pre v-if="result.erDiagramCode" class="mermaid-code">{{
                    result.erDiagramCode
                  }}</pre>
                </div>
                <div v-else class="empty-hint">暂无ER图数据</div>
              </el-tab-pane>

              <el-tab-pane v-if="mode === 'optimize'" label="优化建议" name="optimize">
                <div
                  class="suggestions-content"
                  v-html="toHtml(result.optimizationSuggestions || '')"
                ></div>
              </el-tab-pane>

              <el-tab-pane v-if="mode !== 'design'" label="安全问题" name="security">
                <div v-if="result.securityIssues" class="security-content">
                  <div class="security-title">发现的安全问题</div>
                  <div v-html="toHtml(result.securityIssues)"></div>
                </div>
                <div v-else class="empty-hint">未发现安全问题</div>
              </el-tab-pane>
            </el-tabs>
          </el-card>

          <el-card v-else shadow="never" class="panel-card empty-card">
            <div class="empty-state">
              <div class="empty-icon">🗄️</div>
              <div class="empty-title">开始数据库设计</div>
              <div class="empty-desc">选择模式，输入需求或SQL，AI将为您生成设计方案</div>
            </div>
          </el-card>
        </div>
      </div>
    </div>
  </div>
</template>

<style scoped>
.office-page {
  width: 100%;
  box-sizing: border-box;
  min-height: calc(100vh - 64px);
  padding: 32px clamp(16px, 7vw, 100px) 80px;
}
.page-inner {
  max-width: 1100px;
  margin: 0 auto;
}
.section-header {
  margin-bottom: 24px;
  animation: fadeInUp 0.5s ease both;
}
.section-title {
  font-size: 28px;
  font-weight: 700;
  color: var(--ds-text);
  margin: 0 0 8px;
}
.section-subtitle {
  font-size: 14px;
  color: var(--ds-text-tertiary);
  margin: 0;
}
.panel-card {
  border-radius: 16px;
  border: 1px solid var(--ds-border);
  box-shadow: var(--ds-shadow);
}
.panel-card :deep(.el-card__header) {
  padding: 16px 20px;
  border-bottom: 1px solid var(--ds-border);
}
.panel-card :deep(.el-card__body) {
  padding: 24px;
}
.card-title {
  font-size: 14px;
  font-weight: 600;
  color: var(--ds-text-secondary);
}
.card-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
}
.header-actions {
  display: flex;
  gap: 8px;
}
.loading-inline {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 12px 0;
  color: var(--ds-text-tertiary);
  font-size: 13px;
}
.spinner {
  width: 16px;
  height: 16px;
  border: 2px solid var(--ds-border);
  border-top-color: var(--ds-primary);
  border-radius: 50%;
  animation: spin 0.8s linear infinite;
}
@keyframes spin {
  to {
    transform: rotate(360deg);
  }
}
.action-row {
  display: flex;
  gap: 8px;
  margin-top: 16px;
}
@keyframes fadeInUp {
  from {
    opacity: 0;
    transform: translateY(16px);
  }
  to {
    opacity: 1;
    transform: translateY(0);
  }
}
.row {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 24px;
}

.col-left,
.col-right {
  min-width: 0;
}

@media (max-width: 1024px) {
  .row {
    grid-template-columns: 1fr;
  }
}

.card-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.header-actions {
  display: flex;
  gap: 8px;
}

.markdown-body {
  font-size: 14px;
  line-height: 1.8;
  color: var(--ds-text);
}

.markdown-body h1,
.markdown-body h2,
.markdown-body h3 {
  margin: 16px 0 8px;
  font-weight: 600;
}

.markdown-body h1 {
  font-size: 18px;
}
.markdown-body h2 {
  font-size: 16px;
}

.markdown-body p {
  margin: 8px 0;
}
.markdown-body ul,
.markdown-body ol {
  padding-left: 20px;
}

.tables-list {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.table-item {
  padding: 16px;
  background: var(--ds-bg-page);
  border-radius: 10px;
}

.table-header {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 12px;
  padding-bottom: 8px;
  border-bottom: 1px solid var(--ds-border);
}

.table-name {
  font-size: 15px;
  font-weight: 600;
  color: var(--ds-primary);
  font-family: monospace;
}

.table-comment {
  font-size: 13px;
  color: var(--ds-text-secondary);
}

.columns-table {
  width: 100%;
  border-collapse: collapse;
  font-size: 13px;
}

.columns-table th {
  text-align: left;
  padding: 8px 12px;
  background: rgba(77, 107, 254, 0.06);
  color: var(--ds-text-secondary);
  font-weight: 600;
  border-bottom: 1px solid var(--ds-border);
}

.columns-table td {
  padding: 8px 12px;
  border-bottom: 1px solid var(--ds-border-light);
  color: var(--ds-text);
}

.table-pk,
.table-indexes {
  margin-top: 8px;
  font-size: 13px;
}

.pk-label,
.index-label {
  color: var(--ds-text-tertiary);
}

.index-tag {
  display: inline-block;
  padding: 2px 6px;
  background: rgba(77, 107, 254, 0.1);
  color: var(--ds-primary);
  border-radius: 4px;
  margin-left: 4px;
}

.er-diagram {
  padding: 16px;
}

/* 轻量 SVG ER 图容器：窄屏横向滚动 */
.er-svg-wrap {
  margin-bottom: 16px;
  padding: 8px;
  background: #fff;
  border: 1px solid var(--ds-border);
  border-radius: 10px;
  overflow-x: auto;
}

.er-svg-wrap :deep(svg) {
  display: block;
  min-width: 760px;
  height: auto;
}

.er-toolbar,
.ddl-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 12px;
  flex-wrap: wrap;
}

.er-tip,
.ddl-tip {
  font-size: 12px;
  color: var(--ds-text-tertiary);
}

.ddl-block {
  padding: 16px;
}

.ddl-code {
  margin: 0;
  padding: 16px;
  background: #1a1a2e;
  color: #e6e8f0;
  border-radius: 10px;
  font-size: 12px;
  line-height: 1.6;
  overflow-x: auto;
  white-space: pre-wrap;
  word-break: break-word;
}

.mermaid-code {
  background: #1a1a2e;
  color: #e6e8f0;
  padding: 16px;
  border-radius: 10px;
  font-size: 12px;
  overflow-x: auto;
  margin: 0;
}

.suggestions-content,
.security-content {
  font-size: 14px;
  line-height: 1.8;
  color: var(--ds-text-secondary);
}

.security-title {
  font-size: 15px;
  font-weight: 600;
  color: #f56c6c;
  margin-bottom: 12px;
}

.empty-hint {
  text-align: center;
  padding: 32px;
  color: var(--ds-text-tertiary);
}

.empty-card {
  border-style: dashed;
}

.empty-state {
  text-align: center;
  padding: 60px 20px;
}

.empty-icon {
  font-size: 48px;
  margin-bottom: 16px;
}

.empty-title {
  font-size: 16px;
  font-weight: 600;
  color: var(--ds-text);
  margin-bottom: 8px;
}

.empty-desc {
  font-size: 14px;
  color: var(--ds-text-tertiary);
}
</style>
