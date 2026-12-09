<script setup>
import { ChatLineSquare, Shop, Trophy } from '@element-plus/icons-vue'
import HubShell from '../../components/HubShell.vue'
import MarketPlace from '../market/MarketPlace.vue'
import PromptGallery from '../prompts/PromptGallery.vue'
import Showcases from '../Showcases.vue'

const tabs = [
  { name: 'market', label: '应用市场', icon: Shop, component: MarketPlace },
  { name: 'prompts', label: '提示词模板', icon: ChatLineSquare, component: PromptGallery },
  { name: 'showcases', label: '案例展示', icon: Trophy, component: Showcases }
]
</script>

<template>
  <HubShell
    title="资源中心"
    eyebrow="RESOURCE CENTER"
    description="统一入口：应用市场、提示词模板与案例展示"
    :tabs="tabs"
  />
</template>
