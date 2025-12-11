// UserConfig.java
package com.zepdi.chatframebackend.entity;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 用户知识库配置实体
 * 对应 MySQL 表 user_knowledge_selection
 */
public class UserConfig {
    private Long id;
    private String userId;
    
    // 核心配置：包含 selectedIds、fileTags 和 userDefinedGroups
    private ConfigData config;
    private String updatedAt;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getUserId() { return userId; }
    public void setUserId(String userId) { this.userId = userId; }

    public ConfigData getConfig() { return config; }
    public void setConfig(ConfigData config) { this.config = config; }

    public String getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(String updatedAt) { this.updatedAt = updatedAt; }

    /**
     * 嵌套类：config JSON 字段的内容
     */
    public static class ConfigData {
        private List<String> selectedIds = new ArrayList<>();
        private Map<String, List<String>> fileTags = new HashMap<>();
        
        // 用户自定义分组（分组名 -> 文件ID列表）
        private Map<String, List<String>> userDefinedGroups = new HashMap<>();

        public List<String> getSelectedIds() { return selectedIds; }
        public void setSelectedIds(List<String> selectedIds) { this.selectedIds = selectedIds; }

        public Map<String, List<String>> getFileTags() { return fileTags; }
        public void setFileTags(Map<String, List<String>> fileTags) { this.fileTags = fileTags; }

        public Map<String, List<String>> getUserDefinedGroups() { return userDefinedGroups; }
        public void setUserDefinedGroups(Map<String, List<String>> userDefinedGroups) { this.userDefinedGroups = userDefinedGroups; }
    }
}