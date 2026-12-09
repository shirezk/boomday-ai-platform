module.exports = {
  root: true,
  env: {
    browser: true,
    es2022: true,
    node: true
  },
  extends: [
    'eslint:recommended',
    'plugin:vue/vue3-recommended',
    'prettier'
  ],
  parserOptions: {
    ecmaVersion: 'latest',
    sourceType: 'module'
  },
  rules: {
    // 现有代码以单文件单词组件名为主，先关闭以避免大面积误报
    'vue/multi-word-component-names': 'off',
    // 未使用变量降级为警告，不阻断流水线
    'no-unused-vars': ['warn', { argsIgnorePattern: '^_', varsIgnorePattern: '^_' }],
    'no-console': 'off',
    'no-empty': ['error', { allowEmptyCatch: true }]
  },
  ignorePatterns: ['dist/', 'node_modules/', '*.config.js']
}
