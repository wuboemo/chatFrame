<!-- frontend\src\views\ManageView.vue -->
<script setup>
import { ref, computed, watch, onMounted } from 'vue'
import { useFileStore } from '@/stores/fileStore'
import Preview from '@/components/preview.vue';
import { getCurrentUserId } from '@/utils/userId'

// ✅ 改为初始为空对象，或者保持结构但不指定具体 id
const selectedFile = ref({
  id: null,
  folder: 0
});

const store = useFileStore()

// 当前激活的资料库（分组名）
const activeGroup = ref('')

// 新建资料库名称
const newGroupName = ref('')

// 所有资料库列表（即 userDefinedGroups 的键）
const allGroups = computed(() => {
  return Object.keys(store.userDefinedGroups).sort((a, b) => a.localeCompare(b))
})

// 计算当前所有文件实际使用的标签（来自论坛自动分配）
const realTags = computed(() => {
  const tagSet = new Set()
  for (const file of store.files) {
    const tags = store.getTags(file._id)
    tags.forEach(tag => tagSet.add(tag))
  }
  return Array.from(tagSet).sort((a, b) => a.localeCompare(b))
})

// === 新增：按字典分类组织标签 ===
const organizedTags = computed(() => {
  if (!store.dicItemsTree || !Array.isArray(store.dicItemsTree)) {
    return []
  }

  const tagToCategory = new Map()
  const categoryOrder = []

  for (const topCategory of store.dicItemsTree) {
    if (topCategory.id !== 25) continue

    for (const subCategory of topCategory.children || []) {
      categoryOrder.push(subCategory.name)
      for (const tagItem of subCategory.children || []) {
        tagToCategory.set(tagItem.name, subCategory.name)
      }
    }
  }

  const result = new Map()
  for (const categoryName of categoryOrder) {
    result.set(categoryName, [])
  }

  for (const tag of realTags.value) {
    const cat = tagToCategory.get(tag)
    if (cat && result.has(cat)) {
      result.get(cat).push(tag)
    }
  }

  const finalResult = Array.from(result.entries())
    .map(([category, tags]) => ({ category, tags }))
    .filter(item => item.tags.length > 0)
  return finalResult
})

// 当前选中的筛选标签（改为数组，支持多选）
const selectedTags = ref([])

// ✅ 新增：筛选模式，'and' 或 'or'
const filterMode = ref('and') // 默认交集

// 右侧选中的文件（用于“添加进资料库”）—— 局部 UI 状态
const selectedFileIds = ref(new Set())

// 左侧当前资料库中选中的文件（用于“从资料库移除”）—— 局部 UI 状态
const selectedFilesInGroup = ref(new Set())

// 搜索关键词
const searchQuery = ref('')

// 标签展开状态
const tagsExpanded = ref(false)

// 计算过滤后的文件：支持搜索 + 多标签筛选（根据 filterMode 决定 AND/OR）
const filteredFiles = computed(() => {
  let files = store.sortedFiles

  const query = searchQuery.value.trim().toLowerCase()
  if (query) {
    files = files.filter(file =>
      file.name.toLowerCase().includes(query)
    )
  }

  if (selectedTags.value.length > 0) {
    if (filterMode.value === 'and') {
      files = files.filter(file => {
        const fileTags = store.getTags(file._id)
        return selectedTags.value.every(tag => fileTags.includes(tag))
      })
    } else {
      files = files.filter(file => {
        const fileTags = store.getTags(file._id)
        return selectedTags.value.some(tag => fileTags.includes(tag))
      })
    }
  }

  return files
})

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
    activeGroup.value = name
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

const selectFileForPreview = (file) => {
  const forumId = store.fastgptToForumIdMap[file._id] || null
  selectedFile.value = {
    id: forumId, // ✅ 使用论坛 ID！如果没匹配到就为 null
    folder: 0
  }
  console.log('【预览】当前选中文件 FastGPT ID:', file._id, '→ 论坛 ID:', forumId)
}

watch(activeGroup, () => {
  selectedFilesInGroup.value.clear()
})

watch(searchQuery, () => {
  clearSelection()
})

const toggleTagFilter = (tag) => {
  if (selectedTags.value.includes(tag)) {
    selectedTags.value = selectedTags.value.filter(t => t !== tag)
  } else {
    selectedTags.value = [...selectedTags.value, tag]
  }
}

// ✅ 切换筛选模式
const toggleFilterMode = () => {
  filterMode.value = filterMode.value === 'and' ? 'or' : 'and'
}

onMounted(() => {
  store.loadFiles()
  store.loadDicItems()
})
</script>

<template>
  <div class="manage-layout">
    <!-- 左侧固定抽屉 -->
    <aside class="drawer">
      <header class="drawer-header">
        <h2>选择集管理</h2>
        <router-link
          :to="{ path: '/chat', query: { userId: getCurrentUserId() } }"
          class="settings-btn"
        >
          返回
        </router-link>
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
              >
                <span
                  class="checkbox"
                  @click.stop="toggleFileInGroupSelection(file._id)"
                >
                  {{ isSelectedInGroup(file._id) ? '✓' : '□' }}
                </span>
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

        <!-- 分类标签区域 -->
        <div class="applied-tags-section">
          <div class="tags-header" @click="tagsExpanded = !tagsExpanded">
            <span>使用标签筛选</span>
            <!-- 新增：下拉箭头 -->
            <svg
              class="expand-icon"
              width="12"
              height="12"
              viewBox="0 0 24 24"
              fill="none"
              stroke="#666"
              stroke-width="2"
              stroke-linecap="round"
              stroke-linejoin="round"
              :class="{ rotated: tagsExpanded }"
            >
              <polyline points="6 9 12 15 18 9"></polyline>
            </svg>

            <!-- ✅ 改为滑动式 toggle 开关 -->
            <div class="mode-slider-toggle" @click.stop>
              <div
                class="slider-track"
                @click="filterMode = filterMode === 'and' ? 'or' : 'and'"
              >
                <div
                  class="slider-thumb"
                  :class="{ 'to-right': filterMode === 'or' }"
                ></div>
                <span class="label-left">交集</span>
                <span class="label-right">并集</span>
              </div>
            </div>
          </div>

          <div v-show="tagsExpanded" class="compact-tags-content">
            <div v-if="!store.dicItemsTree" class="applied-tags">
              <span class="tag empty">标签分类加载中...</span>
            </div>
            <template v-else>
              <div v-if="organizedTags.length === 0" class="applied-tags">
                <span class="tag empty">暂无可用标签</span>
              </div>
              <div v-for="(item, index) in organizedTags" :key="index" class="compact-tag-row">
                <span class="compact-category">{{ item.category }}：</span>
                <span
                  v-for="tag in item.tags"
                  :key="tag"
                  class="compact-tag"
                  :class="{ active: selectedTags.includes(tag) }"
                  @click="toggleTagFilter(tag)"
                >
                  {{ tag }}
                </span>
              </div>
            </template>
          </div>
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
                  @click="selectFileForPreview(file)" 
                >
                  <div class="file-item-content">
                    <span
                      class="checkbox"
                      @click.stop="toggleFileSelection(file._id)"
                    >
                      {{ isFileSelected(file._id) ? '✓' : '□' }}
                    </span>
                    <div class="file-info">
                      <div class="file-name">{{ store.removeExtension(file.name) }}</div>
                      <div
                        v-if="store.getTags(file._id).length > 0"
                        class="file-tags"
                        :title="store.getTags(file._id).join(', ')"
                      >
                        <span
                          v-for="tag in store.getTags(file._id)"
                          :key="tag"
                          class="file-tag"
                        >
                          {{ tag }}
                        </span>
                      </div>
                    </div>
                  </div>
                </li>
                <li v-if="filteredFiles.length === 0" class="file-item empty">
                  未找到匹配文件
                </li>
              </ul>
          </div>

          <!-- 右侧：预览区域 -->
          <div class="preview-pane">
            <div class="preview-placeholder">
              <!-- 选择文件后可在此预览内容 -->
              <Preview :file="selectedFile" :read="true" />
            </div>
          </div>
        </div>
      </div>
    </main>
  </div>
</template>

<style scoped>
/* ========== 新增：下拉箭头旋转动画 ========== */
.expand-icon {
  transition: transform 0.2s ease;
  flex-shrink: 0;
}

.expand-icon.rotated {
  transform: rotate(180deg);
}

/* ========== 滑动式筛选模式切换 ========== */
.mode-slider-toggle {
  display: flex;
  align-items: center;
  margin-left: 1rem;
}

.slider-track {
  position: relative;
  width: 80px;
  height: 24px;
  background: #e0e0e0;
  border-radius: 12px;
  cursor: pointer;
  user-select: none;
  overflow: hidden;
}

.slider-thumb {
  position: absolute;
  top: 2px;
  left: 2px;
  width: 36px;
  height: 20px;
  background: white;
  border-radius: 10px;
  box-shadow: 0 1px 3px rgba(0,0,0,0.2);
  transition: transform 0.2s ease;
}

.slider-thumb.to-right {
  transform: translateX(40px);
}

.label-left,
.label-right {
  position: absolute;
  top: 50%;
  transform: translateY(-50%);
  font-size: 0.75rem;
  color: #666;
  font-weight: 500;
}

.label-left {
  left: 8px;
}

.label-right {
  right: 8px;
}

/* 其余样式保持不变（略）——你原有的所有样式都保留 */

/* ========== 以下是你原有的样式，保持不变 ========== */
.compact-tags-content {
  padding-top: 0.3rem;
}

.compact-tag-row {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 0.2rem;
  padding: 0.1rem 0;
  margin: 0;
  font-size: 0.8rem;
}

.compact-category {
  font-weight: 600;
  color: #444;
  white-space: nowrap;
  min-width: fit-content;
}

.compact-tag {
  padding: 0.1rem 0.3rem;
  border: 1px solid #2196f3;
  background-color: #ffffff;
  color: #2196f3;
  border-radius: 8px;
  white-space: nowrap;
  cursor: pointer;
  line-height: 1;
}

.compact-tag.active {
  background-color: #e3f2fd;
  font-weight: bold;
}

.tag,
.file-tag {
  padding: 0.1rem 0.3rem;
  border: 1px solid #2196f3;
  background-color: #ffffff;
  color: #2196f3;
  border-radius: 8px;
  font-size: 0.8rem;
  white-space: nowrap;
  display: inline-block;
  cursor: pointer;
  line-height: 1;
}

.tag.active {
  background-color: #e3f2fd;
  font-weight: bold;
}

.tag.empty {
  border-color: #ccc;
  color: #666;
  background-color: #f8f9fa;
  font-style: italic;
}

.file-tag {
  font-size: 0.7rem;
  padding: 0.15rem 0.5rem;
  border-radius: 10px;
}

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

.close-btn-placeholder {
  width: 30px;
  height: 30px;
  flex-shrink: 0;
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
  padding: 0.6rem 0.8rem;
  border-bottom: 1px dashed #eee;
  font-size: 0.9rem;
  color: #555;
  display: flex;
  align-items: flex-start;
  gap: 0;
  cursor: default;
}

.file-item:last-child {
  border-bottom: none;
}

.file-item.empty {
  font-style: italic;
  color: #999;
  text-align: center;
  justify-content: center;
  display: block;
}

.file-list.selectable .file-item:hover {
  background: #f0f7ff;
}

.file-list.selectable .file-item.selected {
  background: #e3f2fd;
  color: #1976d2;
  font-weight: 500;
}

.file-item-content {
  display: flex;
  align-items: flex-start;
  gap: 0.8rem;
  width: 100%;
}

.checkbox {
  width: 1.2em;
  text-align: center;
  font-size: 0.85rem;
  cursor: pointer;
  flex-shrink: 0;
  margin-top: 0.15rem;
}

.file-info {
  flex: 1;
  display: flex;
  flex-direction: column;
  min-width: 0;
}

.main-content .file-name {
  font-weight: 600;
  color: #333;
  word-break: break-word;
  font-size: 1rem;
}

.file-tags {
  display: flex;
  gap: 0.4rem;
  white-space: nowrap;
  overflow: hidden;
  flex-wrap: nowrap;
  max-width: 100%;
  margin-top: 0.2rem;
  position: relative;
}

.file-tags::after {
  content: '';
  position: absolute;
  top: 0;
  right: 0;
  width: 30px;
  height: 100%;
  background: linear-gradient(to right, transparent, #fff 70%);
  pointer-events: none;
}

.no-tags {
  text-align: center;
  color: #999;
  font-style: italic;
  padding: 1rem;
  margin: 0;
}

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

.applied-tags-section {
  margin-bottom: 0.8rem;
}

.tags-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 0.2rem 0;
  cursor: pointer;
  user-select: none;
  font-weight: 600;
  color: #333;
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