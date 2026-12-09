import { defineStore } from 'pinia'
import { createWorkspace, getDefaultWorkspace, listWorkspaces } from '../api/workspace'

const STORAGE_KEY = 'user_workspace_id'

function persistCurrentId(id) {
  try {
    if (id == null) {
      localStorage.removeItem(STORAGE_KEY)
    } else {
      localStorage.setItem(STORAGE_KEY, String(id))
    }
  } catch (e) {
    /* localStorage 不可用时仅保存在内存 */
  }
}

function readStoredId() {
  try {
    return localStorage.getItem(STORAGE_KEY)
  } catch (e) {
    return null
  }
}

export const useWorkspaceStore = defineStore('workspace', {
  state: () => ({
    list: [],
    currentId: null,
    loaded: false
  }),
  getters: {
    current: (state) =>
      state.list.find((w) => String(w.id) === String(state.currentId)) || null
  },
  actions: {
    setCurrent(id) {
      this.currentId = id == null || id === '' ? null : id
      persistCurrentId(this.currentId)
    },
    async load(force = false) {
      if (this.loaded && !force) {
        return this.list
      }
      let items = []
      try {
        items = (await listWorkspaces()) || []
      } catch (e) {
        items = []
      }
      // 没有任何空间时回退默认空间（后端不存在会自动创建）
      if (!items.length) {
        try {
          const def = await getDefaultWorkspace()
          if (def && def.id != null) items = [def]
        } catch (e) {
          items = []
        }
      }
      this.list = items
      const stored = readStoredId()
      const matched = this.list.find((w) => String(w.id) === String(stored))
      if (matched) {
        this.currentId = matched.id
      } else if (this.list.length) {
        this.currentId = this.list[0].id
      } else {
        this.currentId = null
      }
      persistCurrentId(this.currentId)
      this.loaded = true
      return this.list
    },
    async create(name) {
      const created = await createWorkspace(name)
      await this.load(true)
      if (created && created.id != null) {
        this.setCurrent(created.id)
      }
      return created
    },
    switch(id) {
      this.setCurrent(id)
      return this.current
    }
  }
})
