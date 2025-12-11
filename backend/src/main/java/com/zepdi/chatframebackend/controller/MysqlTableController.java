// backend\src\main\java\com\zepdi\chatframebackend\controller\MysqlTableController.java

package com.zepdi.chatframebackend.controller;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
public class MysqlTableController {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    /**
     * 获取当前 MySQL 数据库中所有的表名
     */
    @GetMapping("/fastgptApi/mysql/tables")
    public List<String> getTables() {
        String sql = "SELECT TABLE_NAME FROM information_schema.TABLES " +
                     "WHERE TABLE_SCHEMA = DATABASE()";
        return jdbcTemplate.queryForList(sql, String.class);
    }

    /**
     * 查询某张表的前 N 条数据
     */
    @GetMapping("/fastgptApi/mysql/data")
    public List<Map<String, Object>> getTableData(
            @RequestParam String table,
            @RequestParam(defaultValue = "5") int limit) {

        // 简单校验表名（防止 SQL 注入）
        if (!table.matches("^[a-zA-Z0-9_]+$")) {
            throw new IllegalArgumentException("非法的表名");
        }

        String sql = "SELECT * FROM `" + table + "` LIMIT " + limit;
        return jdbcTemplate.queryForList(sql);
    }

    /**
     * 创建 user_knowledge_selection 表（用于保存用户知识库选择和标签）
     * 兼容 Java 8，使用字符串拼接
     */
    @PostMapping("/fastgptApi/mysql/create-user-config-table")
    public String createUserConfigTable() {
        String createTableSql = 
            "CREATE TABLE IF NOT EXISTS user_knowledge_selection ( " +
            "  id BIGINT AUTO_INCREMENT PRIMARY KEY, " +
            "  user_id VARCHAR(100) NOT NULL, " +
            "  config JSON NOT NULL, " +
            "  updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP, " +
            "  UNIQUE KEY uk_user_id (user_id) " +
            ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;";

        try {
            jdbcTemplate.execute(createTableSql);
            return "✅ 表 'user_knowledge_selection' 创建成功（或已存在）";
        } catch (Exception e) {
            return "❌ 创建表失败: " + e.getMessage();
        }
    }
}