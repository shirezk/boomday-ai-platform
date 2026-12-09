import { createI18n } from 'vue-i18n'

const messages = {
  zh: {
    login: {
      title: '管理后台',
      subtitle: 'MarketGen AI 综合平台',
      username: '用户名',
      password: '密码',
      login: '登录',
      usernamePlaceholder: '请输入用户名',
      passwordPlaceholder: '请输入密码'
    },
    menu: {
      dashboard: '仪表盘',
      users: '用户管理',
      permissions: '权限管理',
      apiKeys: 'API Key 管理',
      prompts: '提示词配置',
      llmModels: 'LLM模型配置',
      mailConfigs: '邮件配置',
      cases: '案例库管理',
      tasks: '任务审计'
    },
    common: {
      logout: '退出登录',
      language: '语言',
      welcomeBack: '欢迎回来'
    }
  },
  en: {
    login: {
      title: 'Admin Panel',
      subtitle: 'MarketGen AI Platform',
      username: 'Username',
      password: 'Password',
      login: 'Login',
      usernamePlaceholder: 'Enter username',
      passwordPlaceholder: 'Enter password'
    },
    menu: {
      dashboard: 'Dashboard',
      users: 'Users',
      permissions: 'Permissions',
      apiKeys: 'API Keys',
      prompts: 'Prompts',
      llmModels: 'LLM Models',
      mailConfigs: 'Mail Configs',
      cases: 'Cases',
      tasks: 'Tasks'
    },
    common: {
      logout: 'Logout',
      language: 'Language',
      welcomeBack: 'Welcome Back'
    }
  }
}

let defaultLocale = 'zh'
if (typeof window !== 'undefined' && window.localStorage) {
  defaultLocale = window.localStorage.getItem('locale') || 'zh'
}

const i18n = createI18n({
  legacy: false,
  locale: defaultLocale,
  fallbackLocale: 'zh',
  messages
})

export default i18n
