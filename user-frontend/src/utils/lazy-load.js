/**
 * 路由懒加载工具
 * 封装 () => import() 模式，支持加载失败自动重试与骨架占位
 *
 * @param {string|Function} path - 视图路径字符串（如 '../views/Home.vue'）或加载函数（如 () => import('../views/Home.vue')）
 * @param {number} retries - 加载失败重试次数，默认 2 次
 * @returns {Function} 路由 component 使用的异步加载函数
 */
export function lazyLoad(path, retries = 2) {
  // 统一成 loader 函数
  const loader = typeof path === 'function' ? path : () => import(/* @vite-ignore */ path)

  /**
   * 带重试的加载器
   * @param {number} attempt 剩余重试次数
   */
  const runWithRetry = (attempt) =>
    loader().catch((error) => {
      if (attempt <= 0) {
        // 重试次数用尽，抛出错误由路由兜底处理
        throw error
      }
      // 指数退避：第1次重试等待 300ms，第2次 600ms，依此类推
      const delay = (retries - attempt + 1) * 300
      return new Promise((resolve) => {
        setTimeout(() => resolve(runWithRetry(attempt - 1)), delay)
      })
    })

  return () => runWithRetry(retries)
}

/**
 * 加载失败时使用的兜底占位组件
 * 可在路由配置中配合 onError 使用，避免白屏
 */
export const LazyLoadFallback = {
  name: 'LazyLoadFallback',
  template: `
    <div class="lazy-load-fallback">
      <p>页面加载失败，请刷新重试</p>
    </div>
  `
}
