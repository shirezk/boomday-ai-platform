<script setup>
import { Document, User } from '@element-plus/icons-vue'
import HubShell from '../../components/HubShell.vue'
import Members from '../workspace/Members.vue'
import Subscription from '../billing/Subscription.vue'

const tabs = [
  { name: 'members', label: '工作空间成员', icon: User, component: Members },
  { name: 'subscription', label: '订阅与发票', icon: Document, component: Subscription }
]
</script>

<template>
  <HubShell
    title="团队中心"
    eyebrow="TEAM CENTER"
    description="统一入口：工作空间成员与订阅管理"
    :tabs="tabs"
  />
</template>
