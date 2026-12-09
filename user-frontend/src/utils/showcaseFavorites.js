/**
 * 案例收藏本地存储工具
 * 统一按用户隔离（showcase_favorites_{userId}），避免多账号共用同一份收藏
 */
const KEY_PREFIX = 'showcase_favorites_'
// 旧版本使用全局键保存案例 ID，仅迁移给首次登录的用户
const LEGACY_KEY = 'showcase_favorites'

// 未登录或用户信息未加载时归入 guest，登录后自动切换到对应用户
export function favoritesKey(userId) {
  return KEY_PREFIX + (userId != null && userId !== '' ? userId : 'guest')
}

function migrateLegacy(userId) {
  if (userId == null || userId === '') return []
  try {
    const raw = localStorage.getItem(LEGACY_KEY)
    if (!raw) return []
    const list = JSON.parse(raw)
    if (!Array.isArray(list)) return []
    const items = list
      .map((entry) => (entry && typeof entry === 'object' ? entry : { id: entry }))
      .filter((item) => item.id != null)
    localStorage.setItem(favoritesKey(userId), JSON.stringify(items))
    localStorage.removeItem(LEGACY_KEY)
    return items
  } catch (e) {
    return []
  }
}

export function loadFavoriteItems(userId) {
  try {
    const raw = localStorage.getItem(favoritesKey(userId))
    if (!raw) return migrateLegacy(userId)
    const list = JSON.parse(raw)
    return Array.isArray(list) ? list.filter((item) => item && item.id != null) : []
  } catch (e) {
    return []
  }
}

export function loadFavoriteIds(userId) {
  return new Set(loadFavoriteItems(userId).map((item) => item.id))
}

export function saveFavoriteItems(userId, items) {
  try {
    localStorage.setItem(favoritesKey(userId), JSON.stringify(items || []))
    return true
  } catch (e) {
    return false
  }
}

export function removeFavoriteItem(userId, id) {
  return saveFavoriteItems(
    userId,
    loadFavoriteItems(userId).filter((item) => item.id !== id)
  )
}

/**
 * 切换收藏状态，返回切换后是否为已收藏
 * 收藏时保存展示所需快照，供「我的收藏」直接渲染
 */
export function toggleFavoriteItem(userId, item) {
  const items = loadFavoriteItems(userId)
  const exists = items.some((f) => f.id === item.id)
  if (exists) {
    saveFavoriteItems(
      userId,
      items.filter((f) => f.id !== item.id)
    )
    return false
  }
  const record = {
    id: item.id,
    title: item.title || '',
    platform: item.platform || '',
    brand: item.brand || '',
    tags: item.tags || '',
    imageUrl: item.imageUrl || '',
    savedAt: Date.now()
  }
  saveFavoriteItems(userId, [record, ...items])
  return true
}
