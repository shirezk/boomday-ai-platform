<script setup>
import { Clock, Document } from '@element-plus/icons-vue'
import HubShell from '../../components/HubShell.vue'
import History from '../History.vue'
import DraftList from '../drafts/DraftList.vue'

const tabs = [
  { name: 'history', label: '任务历史', icon: Clock, component: History },
  { name: 'drafts', label: '草稿箱', icon: Document, component: DraftList }
]
</script>

<template>
  <HubShell
    title="任务中心"
    eyebrow="TASK CENTER"
    description="统一入口：任务历史与草稿箱"
    :tabs="tabs"
  />
</template>
