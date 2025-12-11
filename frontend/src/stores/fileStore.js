// frontend\src\stores\fileStore.js

import { defineStore } from 'pinia'
import { ref, computed } from 'vue'
import { getCurrentUserId } from '@/utils/userId'
import { getCurrentShareId } from '@/utils/shareId'

const API_BASE = 'http://localhost:3010'
// const FASTGPT_SHARE_ID = 'iTHHa1mY2OFUtgpBcWeNIBpn'

function getUrlParam(name) {
  const urlParams = new URLSearchParams(window.location.search);
  return urlParams.get(name);
}

export const useFileStore = defineStore('file', () => {
  // ===== 状态 =====
  const files = ref([])
  const selectedIds = ref(new Set())
  const tempSelectedIds = ref(new Set())
  const userDefinedGroups = ref({})
  const pinnedTag = ref(null)
  const loading = ref(false)
  const saving = ref(false)
  const userId = ref(getCurrentUserId()); // 👈 从 URL 读取
  const shareId = ref(getCurrentShareId())
  const fastgptToForumIdMap = ref({})
  const forumAssignedTags = ref({}) 
  const dicItemsFlat = ref([])
  const dicItemsTree = ref([])

  // ===== 计算属性 =====
  const existingFileIds = computed(() => new Set(files.value.map(f => f._id)))

  // ✅ allTagsList 只包含：用户分组名 + 论坛分配的标签
  const allTagsList = computed(() => {
    const tags = new Set(Object.keys(userDefinedGroups.value))
    Object.values(forumAssignedTags.value).forEach(ts => ts.forEach(t => tags.add(t)))
    return Array.from(tags).sort((a, b) => a.localeCompare(b))
  })

  // ===== 工具函数 =====
  function hashString(str) {
    let hash = 0
    for (let i = 0; i < str.length; i++) {
      const char = str.charCodeAt(i)
      hash = (hash << 5) - hash + char
      hash = hash & hash
    }
    return Math.abs(hash)
  }

  function getTagColor(tag) {
    const hash = hashString(tag)
    const hue = hash % 360
    const saturation = 75 + (hash % 15)
    const lightness = 50 + (hash % 10)
    return `hsl(${hue}, ${saturation}%, ${lightness}%)`
  }

  function removeExtension(filename) {
    return filename.replace(/\.\w+$/, '')
  }

  // ✅ 改为从 forumAssignedTags 获取
  function getTags(id) {
    return (forumAssignedTags.value[id] || []).sort((a, b) => a.localeCompare(b))
  }

  function getFilesInGroup(groupName) {
    const ids = userDefinedGroups.value[groupName] || []
    return files.value.filter(f => ids.includes(f._id))
  }

  function isFileInGroup(fileId, groupName) {
    return (userDefinedGroups.value[groupName] || []).includes(fileId)
  }

  function buildTree(items) {
    const map = {}
    const roots = []
    items.forEach(item => {
      map[item.id] = { ...item, children: [] }
    })
    items.forEach(item => {
      const parentId = item.parentId === null ? 0 : item.parentId
      if (parentId === 0 || parentId === '0') {
        roots.push(map[item.id])
      } else {
        if (map[parentId]) {
          map[parentId].children.push(map[item.id])
        } else {
          roots.push(map[item.id])
        }
      }
    })
    return roots
  }

  // ===== 排序逻辑（不变，但 getTags 已指向 forumAssignedTags）=====
  const sortedFiles = computed(() => {
    return [...files.value].sort((a, b) => {
      if (pinnedTag.value) {
        const aHas = getTags(a._id).includes(pinnedTag.value)
        const bHas = getTags(b._id).includes(pinnedTag.value)
        if (aHas && !bHas) return -1
        if (!aHas && bHas) return 1
      }

      const aSelected = tempSelectedIds.value.has(a._id)
      const bSelected = tempSelectedIds.value.has(b._id)
      if (aSelected && !bSelected) return -1
      if (!aSelected && bSelected) return 1

      const aTags = getTags(a._id)
      const bTags = getTags(b._id)

      const aHasTag = aTags.length > 0
      const bHasTag = bTags.length > 0

      if (aHasTag && !bHasTag) return -1
      if (!aHasTag && bHasTag) return 1

      if (!aHasTag && !bHasTag) {
        return removeExtension(a.name).localeCompare(removeExtension(b.name))
      }

      const minLen = Math.min(aTags.length, bTags.length)
      for (let i = 0; i < minLen; i++) {
        const cmp = aTags[i].localeCompare(bTags[i])
        if (cmp !== 0) return cmp
      }

      return aTags.length - bTags.length
    })
  })

  // ===== Actions =====
  async function loadFiles() {
    console.log('🔍 [fileStore] 开始加载文件列表...')
    loading.value = true
    try {
      // ✅ 使用动态 shareId
      const url = `${API_BASE}/fastgptApi/dataset/files?shareId=${encodeURIComponent(shareId.value)}`
      const res = await fetch(url)
      if (!res.ok) throw new Error(`HTTP ${res.status}`)
      const data = await res.json()

      if (data.success && Array.isArray(data.data?.files)) {
        files.value = data.data.files
        tempSelectedIds.value = new Set(files.value.map(f => f._id))
        console.log(`✅ [fileStore] 成功加载 ${files.value.length} 个文件 (shareId: ${shareId.value})`)

        const forumFiles = await loadForumFiles()
        console.log(`📥 [fileStore] 从论坛加载了 ${forumFiles.length} 条带标签的记录`)
        autoAssignTagsFromForum(forumFiles)

        await loadUserConfig()
      } else {
        alert(`❌ 加载失败: ${data.message || '未知错误'}`)
      }
    } catch (err) {
      console.error('🚨 [fileStore] loadFiles 失败:', err)
      alert('加载文件失败，请检查服务')
    } finally {
      loading.value = false
    }
  }

  async function loadDicItems() {
    console.log('🌳 [fileStore] 开始加载字典项...')
    try {
      const res = await fetch(`${API_BASE}/fastgptApi/dic/items`)
      const data = await res.json()
      if (data.success && Array.isArray(data.data)) {
        const normalized = data.data.map(item => ({
          id: Number(item.id),
          name: item.name,
          parentId: item.parentId == null ? 0 : Number(item.parentId)
        }))
        dicItemsFlat.value = normalized
        dicItemsTree.value = buildTree(normalized)
        console.log('✅ [fileStore] 字典项树形结构已构建:', dicItemsTree.value)
      } else {
        console.error('❌ [fileStore] 字典项加载失败:', data.message)
      }
    } catch (err) {
      console.error('🚨 [fileStore] loadDicItems 失败:', err)
    }
  }

  async function loadForumFiles() {
    try {
      const res = await fetch(`${API_BASE}/fastgptApi/forum/files`)
      const data = await res.json()
      if (data.success && Array.isArray(data.data)) {
        const processed = data.data.map(item => ({
          id: item.id,
          rawTitle: item.title,
          cleanTitle: normalizeFilename(item.title),
          tags: JSON.parse(item.tagCodes || '[]')
        }))
        console.log('📚 [fileStore] 论坛原始数据示例（前2条）:', processed.slice(0, 2))
        return processed
      }
    } catch (err) {
      console.warn('⚠️ [fileStore] 无法加载论坛文件标签:', err)
      return []
    }
  }

  function autoAssignTagsFromForum(forumFiles) {
    console.log('🤖 [fileStore] 开始自动匹配标签...')
    const newTags = {}
    const forumIdMap = {} // 新增：记录 FastGPT _id → 论坛 id

    for (const file of files.value) {
      const cleanName = normalizeFilename(file.name)
      let bestMatch = null
      let bestScore = 0

      for (const f of forumFiles) {
        const score = similarity(cleanName, f.cleanTitle)
        if (score > bestScore && score > 0.95) {
          bestScore = score
          bestMatch = f
        }
      }

      if (bestMatch) {
        newTags[file._id] = [...bestMatch.tags]
        forumIdMap[file._id] = bestMatch.id // ✅ 关键：记录论坛 ID
        console.log(`🏷️ [自动打标] 文件 "${file.name}" 匹配到论坛标题 "${bestMatch.rawTitle}" → 标签:`, bestMatch.tags, '论坛ID:', bestMatch.id)
      }
    }

    forumAssignedTags.value = newTags
    // ✅ 新增状态：fastgptId → forumId 映射
    fastgptToForumIdMap.value = forumIdMap
    console.log('✅ [fileStore] 自动打标完成。当前论坛标签:', forumAssignedTags.value)
  }

  async function loadUserConfig() {
    console.log('⚙️ [fileStore] 正在加载用户配置...');
    try {
      // 👇 在 URL 中带上 userId
      const res = await fetch(`${API_BASE}/fastgptApi/user/config?userId=${encodeURIComponent(userId.value)}`);
      const result = await res.json();
      if (result.success && result.data) {
        // 注意：后端返回的 userId 可能和传入的一致，这里仍以 URL 为准（或覆盖）
        // 但我们信任前端传的，所以继续用 userId.value
        const config = result.data.config || {};

        if (Array.isArray(config.selectedIds)) {
          const validIds = config.selectedIds.filter(id => existingFileIds.value.has(id));
          selectedIds.value = new Set(validIds);
          tempSelectedIds.value = new Set(validIds);
          console.log(`✅ [选中状态] 加载了 ${validIds.length} 个有效选中文件`);
        }

        if (config.userDefinedGroups && typeof config.userDefinedGroups === 'object') {
          const cleanedGroups = {}
          Object.entries(config.userDefinedGroups).forEach(([name, ids]) => {
            if (Array.isArray(ids)) {
              cleanedGroups[name] = ids.filter(id => existingFileIds.value.has(id));
            }
          })
          userDefinedGroups.value = cleanedGroups
          console.log('📁 [资料库] 加载用户分组:', cleanedGroups)
        } else {
          userDefinedGroups.value = {}
        }

        if (config.pinnedTag) {
          const currentTags = new Set(Object.keys(userDefinedGroups.value))
          Object.values(forumAssignedTags.value).forEach(ts => ts.forEach(t => currentTags.add(t)))
          if (currentTags.has(config.pinnedTag)) {
            pinnedTag.value = config.pinnedTag
            console.log('📌 [置顶标签] 设置为:', config.pinnedTag)
          } else {
            console.warn('⚠️ [置顶标签] 配置中的标签不存在，忽略:', config.pinnedTag)
          }
        }
      } else {
        console.log('👤 [用户] 无配置，使用默认')
      }
    } catch (err) {
      console.warn('⚠️ [fileStore] 无法加载用户配置:', err)
    }
  }

  async function saveUserConfig() {
    console.log('💾 [fileStore] 正在保存用户配置...', {
      userId: userId.value,
      selectedIds: Array.from(tempSelectedIds.value),
      userDefinedGroups: { ...userDefinedGroups.value },
      pinnedTag: pinnedTag.value
    })
    saving.value = true
    try {
      const payload = {
        userId: userId.value, // ✅ 从 store 读取（稳定）
        config: {
          selectedIds: Array.from(tempSelectedIds.value),
          userDefinedGroups: userDefinedGroups.value,
          pinnedTag: pinnedTag.value
        }
      }
      const res = await fetch(`${API_BASE}/fastgptApi/user/config`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(payload)
      })
      if (res.ok) {
        console.log('✅ [fileStore] 用户配置保存成功')
      } else {
        console.error('❌ [fileStore] 保存响应失败:', await res.text())
        alert('保存失败')
      }
    } catch (err) {
      console.error('❌ [fileStore] 保存失败:', err)
      alert('保存失败')
    } finally {
      saving.value = false
    }
  }

  async function addLibraryGroup(groupName) {
    const name = groupName.trim()
    if (!name) return false
    if (userDefinedGroups.value[name] !== undefined) return false
    userDefinedGroups.value = { ...userDefinedGroups.value, [name]: [] }
    console.log('➕ [资料库] 创建新分组:', name)
    await saveUserConfig()
    return true
  }

  async function addFileToGroup(fileId, groupName) {
    if (userDefinedGroups.value[groupName] === undefined) return
    if (!userDefinedGroups.value[groupName].includes(fileId)) {
      userDefinedGroups.value = {
        ...userDefinedGroups.value,
        [groupName]: [...userDefinedGroups.value[groupName], fileId]
      }
      console.log(`📎 [资料库] 文件 ${fileId} 加入分组 "${groupName}"`)
      await saveUserConfig()
    }
  }

  async function removeFileFromGroup(fileId, groupName) {
    if (userDefinedGroups.value[groupName] === undefined) return
    const filtered = userDefinedGroups.value[groupName].filter(id => id !== fileId)
    userDefinedGroups.value = {
      ...userDefinedGroups.value,
      [groupName]: filtered
    }
    console.log(`✂️ [资料库] 文件 ${fileId} 从分组 "${groupName}" 移除`)
    await saveUserConfig()
  }

  async function removeLibraryGroup(groupName) {
    if (userDefinedGroups.value[groupName] === undefined) return false
    const { [groupName]: _, ...rest } = userDefinedGroups.value
    userDefinedGroups.value = rest
    console.log('🗑️ [资料库] 删除分组:', groupName)
    await saveUserConfig()
    return true
  }

  // ✅ 移除 addTag 和 removeTag 函数（不再需要）

  function pinTag(tag) {
    pinnedTag.value = pinnedTag.value === tag ? null : tag
    console.log(`📌 [置顶切换] 当前 pinnedTag:`, pinnedTag.value)
  }

  // ===== 选中逻辑（不变）=====
  function toggleFile(id) {
    if (tempSelectedIds.value.has(id)) {
      tempSelectedIds.value.delete(id)
    } else {
      tempSelectedIds.value.add(id)
    }
  }

  function selectByTag(tag) {
    files.value.forEach(file => {
      if (getTags(file._id).includes(tag)) {
        tempSelectedIds.value.add(file._id)
      }
    })
    console.log(`✅ [按标签全选] 选中所有带 "${tag}" 的文件`)
  }

  function unselectByTag(tag) {
    files.value.forEach(file => {
      if (getTags(file._id).includes(tag)) {
        tempSelectedIds.value.delete(file._id)
      }
    })
    console.log(`❌ [按标签取消] 取消所有带 "${tag}" 的文件`)
  }

  function selectAllFiles() {
    files.value.forEach(file => tempSelectedIds.value.add(file._id))
    console.log(`✅ [全选] 选中全部 ${files.value.length} 个文件`)
  }

  function clearAllSelection() {
    tempSelectedIds.value.clear()
    console.log('🧹 [清空选择]')
  }

  function applySelection() {
    selectedIds.value = new Set(tempSelectedIds.value)
    saveUserConfig()
  }

  // 标准化文件名用于模糊匹配
  function normalizeFilename(filename) {
    return filename
      .toLowerCase()
      .replace(/\.\w+$/, '')
      .replace(/[/\\]/g, ' ')
      .replace(/[\s\-_().【】\[\]（）]+/g, ' ')
      .trim()
      .replace(/\s+/g, ' ')
  }

  function similarity(strA, strB) {
    if (!strA || !strB) return 0
    const cleanA = strA.replace(/\s+/g, '')
    const cleanB = strB.replace(/\s+/g, '')
    if (!cleanA || !cleanB) return 0
    const charsA = new Set(cleanA)
    const charsB = new Set(cleanB)
    const intersection = [...charsA].filter(c => charsB.has(c)).length
    const union = new Set([...charsA, ...charsB]).size
    return union === 0 ? 0 : intersection / union
  }

  return {
    // State
    files,
    selectedIds,
    tempSelectedIds,
    fastgptToForumIdMap,
    userDefinedGroups,
    pinnedTag,
    loading,
    saving,
    userId,
    shareId,
    dicItemsFlat,
    dicItemsTree,
    forumAssignedTags, // ✅ 可选：如果 UI 需要直接访问

    // Computed
    existingFileIds,
    allTagsList,
    sortedFiles,

    // Getters
    getTags, // ✅ 现在返回论坛标签
    getTagColor,
    removeExtension,
    getFilesInGroup,
    isFileInGroup,

    // Actions
    loadFiles,
    loadDicItems,
    loadUserConfig,
    saveUserConfig,
    addLibraryGroup,
    addFileToGroup,
    removeFileFromGroup,
    removeLibraryGroup,
    pinTag,
    toggleFile,
    selectByTag,
    unselectByTag,
    selectAllFiles,
    clearAllSelection,
    applySelection
  }
})