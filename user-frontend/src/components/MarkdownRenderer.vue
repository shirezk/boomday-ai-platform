<script setup>
import { computed } from 'vue'
import { marked } from 'marked'
import DOMPurify from 'dompurify'

const props = defineProps({
  content: {
    type: String,
    default: ''
  }
})

// 配置 marked：开启 GFM、换行转 <br>
marked.setOptions({
  gfm: true,
  breaks: true
})

const html = computed(() => {
  const raw = props.content || ''
  if (!raw.trim()) return ''
  const rendered = marked.parse(raw)
  // DOMPurify 防 XSS
  return DOMPurify.sanitize(typeof rendered === 'string' ? rendered : String(rendered))
})
</script>

<template>
  <div class="markdown-body" v-html="html"></div>
</template>

<style scoped>
.markdown-body {
  font-size: 14px;
  line-height: 1.7;
  color: var(--ds-text);
  word-break: break-word;
}

.markdown-body :deep(h1),
.markdown-body :deep(h2),
.markdown-body :deep(h3),
.markdown-body :deep(h4) {
  font-family: var(--ds-font-display);
  font-weight: 700;
  margin: 14px 0 8px;
  line-height: 1.35;
  color: var(--ds-text);
}

.markdown-body :deep(h1) {
  font-size: 20px;
}
.markdown-body :deep(h2) {
  font-size: 17px;
}
.markdown-body :deep(h3) {
  font-size: 15px;
}
.markdown-body :deep(h4) {
  font-size: 14px;
}

.markdown-body :deep(p) {
  margin: 6px 0;
}

.markdown-body :deep(ul),
.markdown-body :deep(ol) {
  padding-left: 22px;
  margin: 6px 0;
}

.markdown-body :deep(li) {
  margin: 3px 0;
}

.markdown-body :deep(strong) {
  font-weight: 700;
  color: var(--ds-text);
}

.markdown-body :deep(em) {
  font-style: italic;
}

.markdown-body :deep(a) {
  color: var(--ds-primary-dark);
  text-decoration: underline;
  text-underline-offset: 2px;
}

.markdown-body :deep(a:hover) {
  color: var(--ds-primary);
}

.markdown-body :deep(code) {
  font-family: var(--ds-font-mono);
  font-size: 0.9em;
  background: rgba(212, 168, 87, 0.12);
  color: var(--ds-primary-dark);
  padding: 1px 6px;
  border-radius: 4px;
}

.markdown-body :deep(pre) {
  background: #1a1814;
  color: #fdfcf8;
  padding: 12px 14px;
  border-radius: 10px;
  overflow-x: auto;
  margin: 8px 0;
}

.markdown-body :deep(pre code) {
  background: transparent;
  color: inherit;
  padding: 0;
}

.markdown-body :deep(blockquote) {
  margin: 8px 0;
  padding: 4px 12px;
  border-left: 3px solid var(--ds-primary);
  background: rgba(212, 168, 87, 0.06);
  color: var(--ds-text-secondary);
}

.markdown-body :deep(hr) {
  border: none;
  border-top: 1px solid var(--ds-border);
  margin: 12px 0;
}

.markdown-body :deep(table) {
  border-collapse: collapse;
  margin: 8px 0;
  font-size: 13px;
}

.markdown-body :deep(th),
.markdown-body :deep(td) {
  border: 1px solid var(--ds-border);
  padding: 6px 10px;
}

.markdown-body :deep(th) {
  background: rgba(212, 168, 87, 0.08);
  font-weight: 600;
}
</style>
