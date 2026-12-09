<script setup>
import { Document, Files } from '@element-plus/icons-vue'
import HubShell from '../../components/HubShell.vue'
import DocumentAssistant from '../office/DocumentAssistant.vue'
import DocumentGenerator from '../document/DocumentGenerator.vue'

const tabs = [
  { name: 'assistant', label: '文档助手', icon: Document, component: DocumentAssistant },
  { name: 'generator', label: '技术文档', icon: Files, component: DocumentGenerator }
]
</script>

<template>
  <HubShell
    title="文档中心"
    eyebrow="DOCUMENT CENTER"
    description="统一入口：文档助手与技术文档生成"
    :tabs="tabs"
  />
</template>
