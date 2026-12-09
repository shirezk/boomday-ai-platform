<script setup>
import { computed } from 'vue'

const props = defineProps({
  // 当前页码
  page: { type: Number, default: 1 },
  // 每页数量
  size: { type: Number, default: 10 },
  // 总条数
  total: { type: Number, default: 0 },
  // 可选每页数量
  pageSizes: { type: Array, default: () => [10, 20, 50] },
  // 布局
  layout: { type: String, default: 'total, sizes, prev, pager, next, jumper' },
  // 是否带背景
  background: { type: Boolean, default: true }
})

const emit = defineEmits(['update:page', 'update:size', 'change'])

const currentPage = computed({
  get: () => props.page,
  set: (val) => emit('update:page', val)
})
const pageSize = computed({
  get: () => props.size,
  set: (val) => emit('update:size', val)
})

function onCurrentChange(p) {
  emit('update:page', p)
  emit('change', { page: p, size: props.size })
}

function onSizeChange(s) {
  emit('update:size', s)
  emit('update:page', 1)
  emit('change', { page: 1, size: s })
}
</script>

<template>
  <div v-if="total > 0" class="pagination-bar">
    <el-pagination
      v-model:current-page="currentPage"
      v-model:page-size="pageSize"
      :total="total"
      :page-sizes="pageSizes"
      :layout="layout"
      :background="background"
      @current-change="onCurrentChange"
      @size-change="onSizeChange"
    />
  </div>
</template>

<style scoped>
.pagination-bar {
  margin-top: 18px;
  display: flex;
  justify-content: flex-end;
}
</style>
