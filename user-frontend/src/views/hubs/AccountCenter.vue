<script setup>
import { Coin, Document, Medal, Tickets, TrendCharts, Wallet } from '@element-plus/icons-vue'
import HubShell from '../../components/HubShell.vue'
import CreditsCenter from '../credits/CreditsCenter.vue'
import CreditsRecharge from '../credits/CreditsRecharge.vue'
import MembershipUpgrade from '../membership/MembershipUpgrade.vue'
import OrderCenter from '../membership/OrderCenter.vue'
import Subscription from '../billing/Subscription.vue'
import UsageBilling from '../billing/UsageBilling.vue'

const tabs = [
  { name: 'credits', label: '积分中心', icon: Coin, component: CreditsCenter },
  { name: 'recharge', label: '积分充值', icon: Wallet, component: CreditsRecharge },
  { name: 'membership', label: '会员升级', icon: Medal, component: MembershipUpgrade },
  { name: 'orders', label: '订单中心', icon: Tickets, component: OrderCenter },
  { name: 'subscription', label: '订阅与发票', icon: Document, component: Subscription },
  { name: 'billing', label: '用量账单', icon: TrendCharts, component: UsageBilling }
]
</script>

<template>
  <HubShell
    title="账户中心"
    eyebrow="ACCOUNT CENTER"
    description="统一入口：积分、会员、订单、订阅与账单"
    :tabs="tabs"
  />
</template>
