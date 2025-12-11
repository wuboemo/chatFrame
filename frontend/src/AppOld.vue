<!-- App.vue -->
<template>
  <div class="app-container">
    <!-- 扁平导航栏（面包屑） -->
    <nav class="breadcrumb-nav">
      <router-link to="/chat" class="breadcrumb-item">AI问答助手</router-link>

      <template v-if="route.path === '/manage'">
        <span class="separator">></span>
        <!-- 当前页面通常不加链接，但如果你希望可点击，也可以用 router-link -->
        <span class="breadcrumb-item active">个人选择集管理</span>
      </template>
    </nav>

    <!-- 页面内容 -->
    <main class="main-content">
      <router-view />
    </main>

    <footer class="footer">© 2025 浙江院AI问答助手</footer>
  </div>
</template>

<script setup>
import { computed } from 'vue'
import { useRoute } from 'vue-router'

const route = useRoute()

const pageTitle = computed(() => {
  if (route.path === '/manage') {
    return '管理标签'
  } else if (route.path === '/chat') {
    return 'AI 对话'
  } else {
    return '规程助手'
  }
})
</script>

<style scoped>
*,
*::before,
*::after {
  box-sizing: border-box;
}

html,
body,
#app {
  margin: 0;
  padding: 0;
  height: 100%;
  overflow: hidden;
}

.app-container {
  display: flex;
  flex-direction: column;
  height: 100vh;
  overflow: hidden;
}

.breadcrumb-nav {
  padding: 0.4rem 1rem;
  background-color: #f8f9fa;
  border-bottom: 1px solid #e9ecef;
  font-size: 0.9rem;
  color: #495057;
  display: flex;
  align-items: center;
  gap: 0.5rem;
  flex-shrink: 0;
}

.breadcrumb-item {
  color: #0d6efd; /* 蓝色链接色 */
  text-decoration: none;
  cursor: pointer;
}

.breadcrumb-item:hover {
  text-decoration: underline;
}

.breadcrumb-item.active {
  color: #495057;
  cursor: default;
  text-decoration: none;
}

.breadcrumb-nav .separator {
  color: #adb5bd;
}

.main-content {
  flex: 1;
  overflow: hidden;
  background: #ffffff;
}

.footer {
  text-align: center;
  padding: 0.5rem;
  font-size: 0.8rem;
  color: #777;
  border-top: 1px solid #eee;
  flex-shrink: 0;
  background: white;
}
</style>