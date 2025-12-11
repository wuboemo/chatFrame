<!-- frontend\src\views\ChatView.vue -->

<script setup>
import { computed, ref, watch } from 'vue'
import { useFileStore } from '@/stores/fileStore'
import { getCurrentUserId } from '@/utils/userId'

const store = useFileStore()

const drawerExpanded = ref(true)
const toggleDrawer = () => {
  drawerExpanded.value = !drawerExpanded.value
}

const activePanel = ref(null)
const togglePanel = (panelId) => {
  activePanel.value = activePanel.value === panelId ? null : panelId
}

const sortedGroups = computed(() => {
  return Object.keys(store.userDefinedGroups).sort((a, b) => a.localeCompare(b))
})

const filesInGroup = computed(() => {
  const groups = {}
  sortedGroups.value.forEach(group => {
    groups[group] = store.getFilesInGroup(group)
  })
  return groups
})

const selectedGroups = ref(new Set())
const confirmedGroups = ref([])

const tempSelectedIds = computed(() => {
  const ids = new Set()
  selectedGroups.value.forEach(group => {
    const files = filesInGroup.value[group]
    if (files) {
      files.forEach(file => ids.add(file._id))
    }
  })
  return ids
})

// ✅ 初始化：加载文件和用户配置
store.loadFiles().then(() => {
  // loadUserConfig 会设置 userId
})

const handleGroupCheckboxClick = (group, event) => {
  event.stopPropagation()
  if (activePanel.value !== group) {
    activePanel.value = group
  }

  if (selectedGroups.value.has(group)) {
    selectedGroups.value.delete(group)
  } else {
    selectedGroups.value.add(group)
  }
}

const applySelection = () => {
  store.tempSelectedIds = new Set(tempSelectedIds.value)
  store.applySelection()
  confirmedGroups.value = Array.from(selectedGroups.value).sort()
}

// ✅ 关键修改：iframeSrc 现在只传 userIdS
//const FASTGPT_CHAT_URL = 'http://172.19.80.137:3000//chat/share' //外网服务器
//const FASTGPT_CHAT_URL = 'http://10.136.245.66:3000//chat/share' //内网服务器
const FASTGPT_CHAT_URL = 'http://localhost:3001/chat/share'

const iframeSrc = computed(() => {
  if (!store.userId || !store.shareId) {
    return ''
  }
  const url = new URL(FASTGPT_CHAT_URL)
  url.searchParams.set('shareId', store.shareId) // 👈 动态 shareId
  url.searchParams.set('data', store.userId)
  return url.toString()
})

const chatTitleSuffix = computed(() => {
  if (confirmedGroups.value.length === 0) {
    return '（尚未选择任何资料库）'
  } else {
    return `（基于 ${confirmedGroups.value.join('、')} 选择集）`
  }
})

// ✅ 可选：监听 userId 变化，用于调试
watch(() => store.userId, (newId) => {
  console.log('当前用户 ID:', newId)
})
</script>

<template>
  <div class="chat-layout">
    <aside class="drawer" :class="{ expanded: drawerExpanded }">
      <!-- 左侧抽屉内容不变 -->
      <header class="drawer-header">
        <h2>个人选择集</h2>
        <router-link
          :to="{ path: '/manage', query: { userId: getCurrentUserId() } }"
          class="settings-btn"
        >
          选择集管理
        </router-link>
        <button class="close-btn" @click="toggleDrawer">×</button>
      </header>

      <div class="accordion">
        <div v-for="group in sortedGroups" :key="group" class="accordion-item">
          <div class="accordion-header-wrapper">
            <input
              type="checkbox"
              class="group-checkbox"
              :checked="selectedGroups.has(group)"
              @click="handleGroupCheckboxClick(group, $event)"
            />
            <button
              class="accordion-header"
              :class="{ active: activePanel === group }"
              @click="togglePanel(group)"
            >
              📁 {{ group }}
              <span class="file-count">{{ filesInGroup[group]?.length || 0 }}</span>
            </button>
          </div>
          <div v-show="activePanel === group" class="accordion-body">
            <ul class="file-list">
              <li v-for="file in filesInGroup[group]" :key="file._id" class="file-item">
                <input
                  type="checkbox"
                  :checked="tempSelectedIds.has(file._id)"
                  disabled
                  class="item-checkbox"
                />
                <span class="file-name">{{ store.removeExtension(file.name) }}</span>
              </li>
              <li v-if="!filesInGroup[group] || filesInGroup[group].length === 0" class="file-item empty">
                暂无文件
              </li>
            </ul>
          </div>
        </div>

        <p v-if="sortedGroups.length === 0" class="no-tags">
          还没有创建任何资料库
        </p>
      </div>

      <div class="drawer-footer">
        <button @click="applySelection" class="apply-btn">
          确认
        </button>
      </div>
    </aside>

    <div v-if="!drawerExpanded" class="drawer-toggle-bookmark" @click="toggleDrawer">
      ▶
    </div>

    <main class="iframe-container" :class="{ expanded: drawerExpanded }">
      <h2>AI 对话{{ chatTitleSuffix }}</h2>
      <div class="iframe-wrapper">
        <iframe
          v-if="iframeSrc"
          :src="iframeSrc"
          frameborder="0"
          class="fastgpt-iframe"
          allow="microphone"
        ></iframe>
        <div v-else class="iframe-blocker">
          <p>正在加载用户信息...</p>
        </div>
        <!-- 遮罩层：仅在未确认任何资料库时显示 -->
        <div v-if="confirmedGroups.length === 0" class="iframe-blocker">
          <p>请先选择至少一个资料库并点击“确认”</p>
        </div>
      </div>
    </main>
  </div>
</template>

<style scoped>
/* 全局重置：防止 html/body 默认 margin */
html, body {
  margin: 0;
  padding: 0;
  height: 100%;
  overflow: hidden; /* 防止外部滚动 */
}

*,
*::before,
*::after {
  box-sizing: border-box;
}

.chat-layout {
  display: flex;
  height: 100%; /* ← 改成 100%，填满 .main-content */
  position: relative;
  overflow: hidden;
}

.drawer {
  width: 320px;
  max-width: 400px;
  background: #f8f9fa;
  border-right: 1px solid #ddd;
  transition: transform 0.3s ease;
  overflow: hidden;
  display: flex;
  flex-direction: column;
  transform: translateX(0);
  position: absolute;
  top: 0;
  left: 0;
  height: 100%;
  z-index: 10;
}

.drawer:not(.expanded) {
  transform: translateX(-320px);
}

.drawer.expanded {
  transform: translateX(0);
}

.iframe-container {
  flex: 1;
  display: flex;
  flex-direction: column;
  transition: margin-left 0.3s ease;
  margin-left: 320px;
  height: 100%;
}

.iframe-container:not(.expanded) {
  margin-left: 0;
}

.iframe-container h2 {
  margin: 0;
  padding: 1rem;
  font-size: 1.2rem;
  color: #333;
  background: #f8f9fa;
  border-bottom: 1px solid #eee;
}

.fastgpt-iframe {
  flex: 1;
  width: 100%;
  border: none;
}

.drawer-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 0.8rem 1rem;
  background: #f1f3f5;
  border-bottom: 1px solid #ddd;
  gap: 0.5rem;
}

.drawer-header h2 {
  margin: 0;
  font-size: 1.2rem;
  font-weight: 800;
  white-space: nowrap;
}

.settings-btn {
  font-size: 0.85rem;
  color: #1976d2;
  text-decoration: none;
  padding: 0.3rem 0.6rem;
  border: 1px solid #1976d2;
  border-radius: 4px;
  background: transparent;
  cursor: pointer;
  white-space: nowrap;
  transition: all 0.2s;
}

.settings-btn:hover {
  background: #e3f2fd;
  color: #1565c0;
}

.close-btn {
  background: none;
  border: none;
  font-size: 1.5rem;
  cursor: pointer;
  color: #999;
  width: 30px;
  height: 30px;
  display: flex;
  align-items: center;
  justify-content: center;
}

.close-btn:hover {
  color: #333;
}

.accordion {
  flex: 1;
  overflow-y: auto;
}

.accordion-item {
  border-bottom: 1px solid #eee;
}

.accordion-header-wrapper {
  display: flex;
  align-items: center;
  gap: 0.5rem;
}

.group-checkbox {
  margin: 0 0.5rem;
  cursor: pointer;
}

.accordion-header {
  flex: 1;
  padding: 0.8rem 1rem;
  text-align: left;
  background: #f1f3f5;
  border: none;
  cursor: pointer;
  font-size: 0.95rem;
  font-weight: 500;
  color: #333;
  display: flex;
  justify-content: space-between;
  align-items: center;
  transition: all 0.2s;
}

.accordion-header.active {
  background: #e3f2fd;
  color: #1976d2;
  font-weight: 600;
}

.accordion-header:hover {
  background: #e8eaf6;
}

.file-count {
  font-size: 0.8rem;
  opacity: 0.7;
  min-width: 20px;
  text-align: right;
}

.accordion-body {
  padding: 0.8rem;
  background: #fff;
}

.file-list {
  list-style: none;
  padding: 0;
  margin: 0;
}

.file-item {
  padding: 0.4rem 0;
  border-bottom: 1px dashed #eee;
  font-size: 0.9rem;
  color: #555;
  display: flex;
  align-items: center;
  gap: 0.7rem;
}

.file-item:last-child {
  border-bottom: none;
}

.file-item.empty {
  font-style: italic;
  color: #999;
  text-align: center;
}

.item-checkbox {
  margin: 0;
  cursor: not-allowed;
  opacity: 0.7;
}

.file-name {
  flex: 1;
}

.no-tags {
  text-align: center;
  color: #999;
  font-style: italic;
  padding: 1rem;
  margin: 0;
}

.drawer-footer {
  padding: 0.8rem;
  background: #f8f9fa;
  border-top: 1px solid #ddd;
  display: flex;
  flex-direction: column;
  gap: 0.6rem;
}

.apply-btn {
  width: 100%;
  padding: 0.6rem;
  background: #3496cf;
  color: white;
  border: none;
  border-radius: 6px;
  font-weight: 600;
  font-size: 1rem;
  cursor: pointer;
  transition: background 0.2s;
}

.apply-btn:hover:not(:disabled) {
  background: rgb(57, 123, 167);
}

.drawer-toggle-bookmark {
  position: absolute;
  top: 50%;
  left: 0;
  transform: translateY(-50%);
  width: 20px;
  height: 40px;
  background-color: rgba(0, 0, 0, 0.6);
  color: white;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 14px;
  font-weight: bold;
  border-radius: 0 6px 6px 0;
  cursor: pointer;
  z-index: 9;
  box-shadow: 2px 0 5px rgba(0, 0, 0, 0.2);
  transition: width 0.3s ease, background-color 0.3s ease;
}

.drawer-toggle-bookmark:hover {
  background-color: rgba(0, 0, 0, 0.8);
  width: 24px;
}

.iframe-container h2 {
  margin: 0;
  padding: 1rem;
  font-size: 1.2rem;
  color: #333;
  background: #f8f9fa;
  border-bottom: 1px solid #eee;
}

.iframe-wrapper {
  position: relative;
  flex: 1;
  width: 100%;
}

.fastgpt-iframe {
  flex: 1;
  width: 100%;
  height: 100%;
  border: none;
}

/* 遮罩层：阻止所有交互 + 居中提示 */
.iframe-blocker {
  position: absolute;
  top: 0;
  left: 0;
  width: 100%;
  height: 100%;
  background-color: rgba(248, 249, 250, 0.9); /* 与背景色一致 */
  display: flex;
  align-items: center;
  justify-content: center;
  z-index: 10;
  cursor: not-allowed;
  /* 关键：阻止所有鼠标事件穿透到 iframe */
  pointer-events: all;
}

.iframe-blocker p {
  font-size: 1.1rem;
  color: #666;
  text-align: center;
  max-width: 80%;
  line-height: 1.5;
}
</style>