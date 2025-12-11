<script setup>
import { ref, computed, watch, nextTick } from 'vue'
import { useFileStore } from '@/stores/fileStore'

const store = useFileStore()

// 当前激活的资料库（分组名）
const activeGroup = ref('')

// 新建资料库名称
const newGroupName = ref('')

// 所有资料库列表（即 userDefinedGroups 的键）
const allGroups = computed(() => {
  return Object.keys(store.userDefinedGroups).sort((a, b) => a.localeCompare(b))
})

// 右侧选中的文件（用于“添加进资料库”）—— 局部 UI 状态
const selectedFileIds = ref(new Set())

// 左侧当前资料库中选中的文件（用于“从资料库移除”）—— 局部 UI 状态
const selectedFilesInGroup = ref(new Set())

// 搜索关键词
const searchQuery = ref('')

// 标签展开状态
const tagsExpanded = ref(false)
const appliedTagsRef = ref(null)

// 计算过滤后的文件
const filteredFiles = computed(() => {
  const query = searchQuery.value.trim().toLowerCase()
  if (!query) return store.sortedFiles
  return store.sortedFiles.filter(file =>
    file.name.toLowerCase().includes(query)
  )
})

// 加载数据
store.loadFiles()

// --- 操作方法 ---

const addNewGroup = () => {
  const name = newGroupName.value.trim()
  if (!name) return
  if (allGroups.value.includes(name)) {
    alert(`资料库 "${name}" 已存在！`)
    return
  }
  const success = store.addLibraryGroup(name)
  if (success) {
    newGroupName.value = ''
    activeGroup.value = name // 自动激活新建的资料库
  } else {
    alert('创建失败，请检查名称')
  }
}

const deleteGroup = (groupName) => {
  if (!confirm(`确定要删除资料库 "${groupName}" 吗？该操作不可恢复。`)) return

  if (activeGroup.value === groupName) {
    activeGroup.value = ''
  }

  store.removeLibraryGroup(groupName)
}

const toggleAccordion = (groupName) => {
  activeGroup.value = activeGroup.value === groupName ? '' : groupName
  selectedFilesInGroup.value.clear()
}

const addFilesToGroup = () => {
  if (!activeGroup.value || selectedFileIds.value.size === 0) return
  for (const fileId of selectedFileIds.value) {
    store.addFileToGroup(fileId, activeGroup.value)
  }
  selectedFileIds.value.clear()
}

const removeFilesFromGroup = () => {
  if (!activeGroup.value || selectedFilesInGroup.value.size === 0) return
  for (const fileId of selectedFilesInGroup.value) {
    store.removeFileFromGroup(fileId, activeGroup.value)
  }
  selectedFilesInGroup.value.clear()
}

const selectAllFiles = () => {
  selectedFileIds.value = new Set(filteredFiles.value.map(f => f._id))
}

const clearSelection = () => {
  selectedFileIds.value.clear()
}

const isFileSelected = (fileId) => selectedFileIds.value.has(fileId)

const toggleFileSelection = (fileId) => {
  if (selectedFileIds.value.has(fileId)) {
    selectedFileIds.value.delete(fileId)
  } else {
    selectedFileIds.value.add(fileId)
  }
}

const isSelectedInGroup = (fileId) => selectedFilesInGroup.value.has(fileId)

const toggleFileInGroupSelection = (fileId) => {
  if (selectedFilesInGroup.value.has(fileId)) {
    selectedFilesInGroup.value.delete(fileId)
  } else {
    selectedFilesInGroup.value.add(fileId)
  }
}

watch(activeGroup, () => {
  selectedFilesInGroup.value.clear()
})

// ✅ 关键：搜索变化时清空右侧选中
watch(searchQuery, () => {
  clearSelection()
})

// 判断标签区域是否溢出（是否需要“展开”）
const checkOverflow = () => {
  if (!appliedTagsRef.value) return
  const el = appliedTagsRef.value
  return el.scrollHeight > el.clientHeight
}

// 是否显示展开按钮
const showExpandButton = ref(false)

// 每次更新后检查是否溢出
watch(
  () => [searchQuery.value],
  async () => {
    await nextTick()
    showExpandButton.value = checkOverflow()
  },
  { immediate: true, flush: 'post' }
)
</script>

<template>
  <div class="manage-layout">
    <!-- 左侧固定抽屉 -->
    <aside class="drawer">
      <header class="drawer-header">
        <h2>选择集管理</h2>
        <router-link to="/chat" class="settings-btn">返回</router-link>
        <!-- 占位元素，对齐 ChatView 的关闭按钮 -->
        <div class="close-btn-placeholder"></div>
      </header>

      <div class="accordion">
        <div class="create-library">
          <input
            v-model="newGroupName"
            type="text"
            placeholder="输入资料库名称..."
            @keyup.enter="addNewGroup"
            class="new-tag-input"
          />
          <button @click="addNewGroup" class="btn-add-tag">创建</button>
        </div>

        <div
          v-for="group in allGroups"
          :key="group"
          class="accordion-item"
        >
          <div class="accordion-header-wrapper">
            <button
              class="accordion-header"
              :class="{ active: activeGroup === group }"
              @click="toggleAccordion(group)"
            >
              📁 {{ group }}
              <span class="file-count">{{ store.getFilesInGroup(group).length }}</span>
            </button>
            <button
              class="delete-group-btn"
              @click.stop="deleteGroup(group)"
              title="删除此资料库"
            >
              ×
            </button>
          </div>

          <div
            v-if="activeGroup === group"
            class="accordion-body"
          >
            <ul class="file-list selectable">
              <li
                v-for="file in store.getFilesInGroup(group)"
                :key="file._id"
                class="file-item"
                :class="{ selected: isSelectedInGroup(file._id) }"
                @click="toggleFileInGroupSelection(file._id)"
              >
                <span class="checkbox">{{ isSelectedInGroup(file._id) ? '✓' : '□' }}</span>
                {{ store.removeExtension(file.name) }}
              </li>
              <li v-if="store.getFilesInGroup(group).length === 0" class="file-item empty">
                暂无文件
              </li>
            </ul>
          </div>
        </div>

        <p v-if="allGroups.length === 0" class="no-tags">
          还没有创建任何资料库，请先创建一个。
        </p>
      </div>
    </aside>

    <!-- 中间操作按钮区 -->
    <div class="action-buttons">
      <button
        @click="addFilesToGroup"
        :disabled="!activeGroup || selectedFileIds.size === 0"
        class="btn-action add"
        title="将右侧选中的文件添加到当前资料库"
      >
        ←
      </button>
      <button
        @click="removeFilesFromGroup"
        :disabled="!activeGroup || selectedFilesInGroup.size === 0"
        class="btn-action remove"
        title="将左侧选中的文件从当前资料库中移除"
      >
        →
      </button>
    </div>

    <!-- 右侧主内容区 -->
    <main class="main-content">
      <h2>院内资料</h2>

      <div class="file-main">
        <!-- 顶部扁平筛选栏 -->
        <div class="file-filter-bar">
          <input
            v-model="searchQuery"
            type="text"
            placeholder="搜索规范名称..."
            class="search-input"
          />
        </div>

        <!-- 应用的标签区域（单独一行） -->
        <div
          ref="appliedTagsRef"
          class="applied-tags-container"
          :class="{ expanded: tagsExpanded }"
        >
          <div class="applied-tags">
            <span class="tag">示例标签</span>
          </div>
          <button
            v-if="showExpandButton"
            class="expand-tags-btn"
            @click="tagsExpanded = !tagsExpanded"
          >
            {{ tagsExpanded ? '▲' : '▼' }}
          </button>
        </div>

        <!-- 主体内容：文件列表 + 预览 -->
        <div class="file-content-area">
          <!-- 左侧：文件列表 -->
          <div class="file-list-container">
            <div class="file-toolbar">
              <span>全部文件（{{ filteredFiles.length }}）</span>
              <div class="controls">
                <button @click="selectAllFiles" class="ctrl-btn">全选</button>
                <button @click="clearSelection" class="ctrl-btn">清空</button>
              </div>
            </div>

            <ul class="file-list selectable">
              <li
                v-for="file in filteredFiles"
                :key="file._id"
                class="file-item"
                :class="{ selected: isFileSelected(file._id) }"
                @click="toggleFileSelection(file._id)"
              >
                <span class="checkbox">{{ isFileSelected(file._id) ? '✓' : '□' }}</span>
                <span class="filename">{{ store.removeExtension(file.name) }}</span>
                <div class="file-tags">
                  <span
                    v-for="tag in store.getTags(file._id)"
                    :key="tag"
                    class="mini-tag"
                    :style="{ backgroundColor: store.getTagColor(tag) }"
                  >{{ tag }}</span>
                </div>
              </li>
              <li v-if="filteredFiles.length === 0" class="file-item empty">
                未找到匹配文件
              </li>
            </ul>
          </div>

          <!-- 右侧：预览区域（预留） -->
          <div class="preview-pane">
            <div class="preview-placeholder">
              选择文件后可在此预览内容
            </div>
          </div>
        </div>
      </div>
    </main>
  </div>
</template>

<style scoped>
/* ========== 全局重置 ========== */
html, body {
  margin: 0;
  padding: 0;
  height: 100%;
  overflow: hidden;
}

*,
*::before,
*::after {
  box-sizing: border-box;
}

.manage-layout {
  display: flex;
  height: 100%;
  overflow: hidden;
}

/* ========== 抽屉样式（固定，无动画） ========== */
.drawer {
  width: 320px;
  max-width: 400px;
  background: #f8f9fa;
  border-right: 1px solid #ddd;
  display: flex;
  flex-direction: column;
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

/* 占位关闭按钮，保持与 ChatView 一致的布局高度 */
.close-btn-placeholder {
  width: 30px;
  height: 30px;
  flex-shrink: 0;
}

/* ✅ 复用 ChatView 的 settings-btn 样式 */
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

/* ========== Accordion 完全对齐 ChatView ========== */
.accordion {
  flex: 1;
  overflow-y: auto;
}

.create-library {
  display: flex;
  gap: 0.5rem;
  margin: 1rem;
  align-items: center;
}

.new-tag-input {
  flex: 1;
  padding: 0.6rem;
  border: 1px solid #ccc;
  border-radius: 4px;
  font-size: 0.9rem;
}

.new-tag-input:focus {
  outline: none;
  border-color: #4caf50;
  box-shadow: 0 0 0 2px rgba(76, 175, 80, 0.1);
}

.btn-add-tag {
  padding: 0.6rem 0.8rem;
  background: #2196f3;
  color: white;
  border: none;
  border-radius: 4px;
  cursor: pointer;
  font-size: 0.9rem;
}

.btn-add-tag:hover {
  background: #1976d2;
}

.accordion-item {
  border-bottom: 1px solid #eee;
}

.accordion-item:last-child {
  border-bottom: none;
}

.accordion-header-wrapper {
  display: flex;
  align-items: center;
  gap: 0.5rem;
  position: relative;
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

/* ✅ 删除按钮缩小，右对齐，不干扰布局 */
.delete-group-btn {
  width: 20px;
  height: 20px;
  font-size: 14px;
  line-height: 1;
  background: none;
  color: #999;
  border: none;
  border-radius: 50%;
  cursor: pointer;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
  margin-right: 8px;
}

.delete-group-btn:hover {
  color: #d32f2f;
  background: none;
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

.file-list.selectable .file-item {
  cursor: pointer;
  border-radius: 4px;
  padding: 0.5rem 0.8rem;
}

.file-list.selectable .file-item:hover {
  background: #f0f7ff;
}

.file-list.selectable .file-item.selected {
  background: #e3f2fd;
  color: #1976d2;
  font-weight: 500;
}

.checkbox {
  width: 1.2em;
  text-align: center;
  font-size: 0.85rem;
}

.no-tags {
  text-align: center;
  color: #999;
  font-style: italic;
  padding: 1rem;
  margin: 0;
}

/* ========== 中间操作按钮区 ========== */
.action-buttons {
  display: flex;
  flex-direction: column;
  justify-content: center;
  align-items: center;
  gap: 0.6rem;
  width: 50px;
  background: #fafafa;
  padding: 1rem 0;
}

.btn-action {
  width: 36px;
  height: 36px;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 1.1rem;
  font-weight: bold;
  border: none;
  border-radius: 6px;
  cursor: pointer;
  transition: all 0.2s;
  color: white;
}

.btn-action:disabled {
  opacity: 0.5;
  cursor: not-allowed;
}

.btn-action.add {
  background-color: #4caf50;
}

.btn-action.add:hover:not(:disabled) {
  background-color: #43a047;
}

.btn-action.remove {
  background-color: #f44336;
}

.btn-action.remove:hover:not(:disabled) {
  background-color: #e53935;
}

/* ========== 右侧主内容区 ========== */
.main-content {
  flex: 1;
  display: flex;
  flex-direction: column;
  overflow: hidden;
  padding: 1rem;
}

.main-content h2 {
  margin: 0 0 0 0;
  color: #333;
  font-size: 1.2rem;
  font-weight: 800;
}

.file-main {
  flex: 1;
  display: flex;
  flex-direction: column;
  overflow: hidden;
}

.file-filter-bar {
  display: flex;
  align-items: center;
  gap: 1rem;
  padding: 0.5rem 0;
  margin-bottom: 0.4rem;
}

.search-input {
  flex: 1;
  max-width: 300px;
  padding: 0.4rem 0.8rem;
  font-size: 0.9rem;
  border: 1px solid #ccc;
  border-radius: 4px;
}

.applied-tags-container {
  display: flex;
  align-items: flex-start;
  gap: 0.5rem;
  padding: 0.2rem 0;
  margin-bottom: 0.8rem;
  position: relative;
}

.applied-tags {
  display: flex;
  gap: 0.5rem;
  flex-wrap: wrap;
  min-height: 24px;
  max-height: 24px;
  overflow: hidden;
  transition: max-height 0.3s ease;
}

.applied-tags-container.expanded .applied-tags {
  max-height: 200px;
}

.expand-tags-btn {
  background: none;
  border: none;
  color: #666;
  cursor: pointer;
  font-size: 0.9rem;
  padding: 0;
  line-height: 1;
  flex-shrink: 0;
  margin-top: 2px;
}

.tag {
  background: #e3f2fd;
  color: #1976d2;
  padding: 0.2rem 0.6rem;
  border-radius: 12px;
  font-size: 0.85rem;
  white-space: nowrap;
}

.file-content-area {
  display: flex;
  flex: 1;
  min-height: 0;
  gap: 1rem;
}

.file-list-container,
.preview-pane {
  flex: 1;
  display: flex;
  flex-direction: column;
  overflow: hidden;
}

.file-list-container .file-list {
  flex: 1;
  overflow-y: auto;
  padding-right: 4px;
}

.preview-pane {
  border-left: 1px solid #eee;
  padding: 1rem;
  background: #fafafa;
  overflow-y: auto;
}

.preview-placeholder {
  color: #999;
  font-style: italic;
  text-align: center;
  display: flex;
  align-items: center;
  justify-content: center;
  height: 100%;
}

.file-toolbar {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 0.8rem;
  font-weight: 500;
  color: #333;
  font-size: 0.95rem;
}

.controls {
  display: flex;
  gap: 0.5rem;
}

.ctrl-btn {
  padding: 0.25rem 0.6rem;
  font-size: 0.8rem;
  border: 1px solid #ccc;
  background: #fff;
  border-radius: 4px;
  cursor: pointer;
}

.ctrl-btn:hover {
  background: #f5f5f5;
}

</style>