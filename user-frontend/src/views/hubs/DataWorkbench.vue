<script setup>
import { ChatDotRound, Connection, DataAnalysis, Tickets } from '@element-plus/icons-vue'
import HubShell from '../../components/HubShell.vue'
import DataQuery from '../data/DataQuery.vue'
import DataReport from '../data/DataReport.vue'
import DataSource from '../data/DataSource.vue'
import SqlTool from '../data/SqlTool.vue'

const tabs = [
  { name: 'data-query', label: '数据问答', icon: ChatDotRound, component: DataQuery },
  { name: 'data-report', label: '智能报表', icon: DataAnalysis, component: DataReport },
  { name: 'data-source', label: '数据源管理', icon: Connection, component: DataSource },
  { name: 'sql-tool', label: 'SQL工具', icon: Tickets, component: SqlTool }
]
</script>

<template>
  <HubShell
    title="数据工作台"
    eyebrow="DATA WORKBENCH"
    description="统一入口：数据问答、报表、数据源与 SQL 工具"
    :tabs="tabs"
  />
</template>
