import { defineStore } from 'pinia'
import { ref, computed } from 'vue'

// API 常量
const API_BASE = 'http://localhost:8080'
const FASTGPT_SHARE_ID = 'iTHHa1mY2OFUtgpBcWeNIBpn'

export const useFileStore = defineStore('file', () => {
  // ===== 状态 =====
  const files = ref([])                    // 所有文件 [{ _id, name }]
  const selectedIds = ref(new Set())       // 持久化选中 ID
  const tempSelectedIds = ref(new Set())   // 临时选中（用于预览）
  const fileTags = ref({})                 // 文件标签 { fileId: ['tag1', 'tag2'] }
  const userDefinedGroups = ref({})        // 用户自定义资料库 { groupName: ['fileId1', 'fileId2', ...] }
  const pinnedTag = ref(null)              // 当前置顶标签
  const loading = ref(false)
  const saving = ref(false)

  // ===== 计算属性 =====
  const existingFileIds = computed(() => new Set(files.value.map(f => f._id)))

  // ✅ 合并：用户定义的资料库名 + 文件实际使用的标签
  const allTagsList = computed(() => {
    const tags = new Set(Object.keys(userDefinedGroups.value)) // 分组名作为“虚拟标签”
    // 再加入文件用到的标签
    Object.values(fileTags.value).forEach(ts => ts.forEach(t => tags.add(t)))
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

  function getTags(id) {
    return (fileTags.value[id] || []).sort((a, b) => a.localeCompare(b))
  }

  // 获取某分组中的所有文件
  function getFilesInGroup(groupName) {
    const ids = userDefinedGroups.value[groupName] || []
    return files.value.filter(f => ids.includes(f._id))
  }

  // 判断文件是否在某个分组中
  function isFileInGroup(fileId, groupName) {
    return (userDefinedGroups.value[groupName] || []).includes(fileId)
  }

  // ===== 排序逻辑 =====
  const sortedFiles = computed(() => {
    return [...files.value].sort((a, b) => {
      // 置顶标签优先
      if (pinnedTag.value) {
        const aHas = getTags(a._id).includes(pinnedTag.value)
        const bHas = getTags(b._id).includes(pinnedTag.value)
        if (aHas && !bHas) return -1
        if (!aHas && bHas) return 1
      }

      // 选中状态优先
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

      // 按标签字典序排序
      const minLen = Math.min(aTags.length, bTags.length)
      for (let i = 0; i < minLen; i++) {
        const cmp = aTags[i].localeCompare(bTags[i])
        if (cmp !== 0) return cmp
      }

      // 标签少的在前
      return aTags.length - bTags.length
    })
  })

  // ===== Actions =====
  async function loadFiles() {
    loading.value = true
    try {
      const url = `${API_BASE}/api/dataset/files?shareId=${FASTGPT_SHARE_ID}`
      const res = await fetch(url)
      if (!res.ok) throw new Error(`HTTP ${res.status}`)
      const data = await res.json()

      if (data.success && Array.isArray(data.data?.files)) {
        files.value = data.data.files
        tempSelectedIds.value = new Set(files.value.map(f => f._id))

        // ✅ 关键：文件加载成功后，再加载用户配置
        await loadUserConfig()
      } else {
        alert(`❌ 加载失败: ${data.message || '未知错误'}`)
      }
    } catch (err) {
      console.error('🚨 loadFiles 失败:', err)
      alert('加载文件失败，请检查服务')
    } finally {
      loading.value = false
    }
  }

  async function loadUserConfig() {
    try {
      const res = await fetch(`${API_BASE}/api/user/config`)
      const result = await res.json()
      if (result.success && result.data?.config) {
        const config = result.data.config

        if (Array.isArray(config.selectedIds)) {
          const validIds = config.selectedIds.filter(id => existingFileIds.value.has(id))
          selectedIds.value = new Set(validIds)
          tempSelectedIds.value = new Set(validIds)
        }

        if (config.fileTags) {
          const cleaned = {}
          Object.entries(config.fileTags).forEach(([id, tags]) => {
            if (existingFileIds.value.has(id)) {
              cleaned[id] = Array.isArray(tags) ? tags : []
            }
          })
          fileTags.value = cleaned
        }

        // ✅ 加载 userDefinedGroups（对象结构）
        if (config.userDefinedGroups && typeof config.userDefinedGroups === 'object') {
          const cleanedGroups = {}
          Object.entries(config.userDefinedGroups).forEach(([name, ids]) => {
            if (Array.isArray(ids)) {
              cleanedGroups[name] = ids.filter(id => existingFileIds.value.has(id))
            }
          })
          userDefinedGroups.value = cleanedGroups
        } else {
          userDefinedGroups.value = {}
        }

        if (config.pinnedTag && allTagsList.value.includes(config.pinnedTag)) {
          pinnedTag.value = config.pinnedTag
        }
      }
    } catch (err) {
      console.warn('⚠️ 无法加载用户配置')
    }
  }

  async function saveUserConfig() {
    saving.value = true
    try {
      const config = {
        userId: 'current_user',
        config: {
          selectedIds: Array.from(tempSelectedIds.value),
          fileTags: fileTags.value,
          userDefinedGroups: userDefinedGroups.value, // ✅ 保存为对象
          pinnedTag: pinnedTag.value
        }
      }
      await fetch(`${API_BASE}/api/user/config`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(config)
      })
    } catch (err) {
      console.error('❌ 保存失败:', err)
      alert('保存失败')
    } finally {
      saving.value = false
    }
  }

  // ===== 创建资料库（空分组）=====
  async function addLibraryGroup(groupName) {
    const name = groupName.trim()
    if (!name) return false
    if (userDefinedGroups.value[name] !== undefined) return false
    userDefinedGroups.value = { ...userDefinedGroups.value, [name]: [] }
    await saveUserConfig() 
    return true
  }

  // ===== 分组操作 =====
  async function addFileToGroup(fileId, groupName) {
    if (userDefinedGroups.value[groupName] === undefined) return
    if (!userDefinedGroups.value[groupName].includes(fileId)) {
      userDefinedGroups.value = {
        ...userDefinedGroups.value,
        [groupName]: [...userDefinedGroups.value[groupName], fileId]
      }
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
    await saveUserConfig() 
  }

  async function removeLibraryGroup(groupName) {
    if (userDefinedGroups.value[groupName] === undefined) return false
    const { [groupName]: _, ...rest } = userDefinedGroups.value
    userDefinedGroups.value = rest
    await saveUserConfig() 
    return true
  }

  // ===== 标签操作（不再自动同步到 userDefinedGroups）=====
  function addTag(id, tag) {
    if (!tag.trim()) return
    if (!fileTags.value[id]) fileTags.value[id] = []
    if (!fileTags.value[id].includes(tag)) {
      fileTags.value[id].push(tag)
      fileTags.value = { ...fileTags.value }
    }
  }

  function removeTag(fileId, tag) {
    const tags = fileTags.value[fileId] || []
    const idx = tags.indexOf(tag)
    if (idx !== -1) {
      tags.splice(idx, 1)
      if (tags.length === 0) delete fileTags.value[fileId]
      fileTags.value = { ...fileTags.value }
    }
  }

  function pinTag(tag) {
    pinnedTag.value = pinnedTag.value === tag ? null : tag
  }

  // ===== 选中逻辑 =====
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
  }

  function unselectByTag(tag) {
    files.value.forEach(file => {
      if (getTags(file._id).includes(tag)) {
        tempSelectedIds.value.delete(file._id)
      }
    })
  }

  function selectAllFiles() {
    files.value.forEach(file => tempSelectedIds.value.add(file._id))
  }

  function clearAllSelection() {
    tempSelectedIds.value.clear()
  }

  function applySelection() {
    selectedIds.value = new Set(tempSelectedIds.value)
    saveUserConfig()
  }

  return {
    // State
    files,
    selectedIds,
    tempSelectedIds,
    fileTags,
    userDefinedGroups, 
    pinnedTag,
    loading,
    saving,

    // Computed
    existingFileIds,
    allTagsList,
    sortedFiles,

    // Getters
    getTags,
    getTagColor,
    removeExtension,
    getFilesInGroup,
    isFileInGroup,

    // Actions
    loadFiles,
    loadUserConfig,
    saveUserConfig,
    addLibraryGroup,
    addFileToGroup,
    removeFileFromGroup,
    removeLibraryGroup,
    addTag,
    removeTag,
    pinTag,
    toggleFile,
    selectByTag,
    unselectByTag,
    selectAllFiles,
    clearAllSelection,
    applySelection
  }
})