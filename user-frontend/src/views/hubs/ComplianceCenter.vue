<script setup>
import { DocumentChecked, Picture, Tickets } from '@element-plus/icons-vue'
import HubShell from '../../components/HubShell.vue'
import TextAudit from '../audit/TextAudit.vue'
import ImageAudit from '../audit/ImageAudit.vue'
import Appeals from '../audit/Appeals.vue'

const tabs = [
  { name: 'text-audit', label: '文本审核', icon: DocumentChecked, component: TextAudit },
  { name: 'image-audit', label: '图像审核', icon: Picture, component: ImageAudit },
  { name: 'appeals', label: '我的申诉', icon: Tickets, component: Appeals }
]
</script>

<template>
  <HubShell
    title="合规中心"
    eyebrow="COMPLIANCE CENTER"
    description="统一入口：内容审核与申诉处理"
    :tabs="tabs"
  />
</template>
