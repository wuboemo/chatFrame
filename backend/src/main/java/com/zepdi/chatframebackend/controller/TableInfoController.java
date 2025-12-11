package com.zepdi.chatframebackend.controller;

import com.zepdi.chatframebackend.dto.ApiResponse;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/fastgptApi/debug")
public class TableInfoController {

    private final JdbcTemplate forumJdbcTemplate;

    public TableInfoController(@Qualifier("forumJdbcTemplate") JdbcTemplate forumJdbcTemplate) {
        this.forumJdbcTemplate = forumJdbcTemplate;
    }

    /**
     * 获取指定表的字段信息（列名、类型、是否可为空等）
     *
     * 示例请求: GET /fastgptApi/debug/table-columns?tableName=file
     */
    @GetMapping("/table-columns")
    public ApiResponse<List<Map<String, Object>>> getTableColumns(@RequestParam String tableName) {
        try {
            DatabaseMetaData metaData = forumJdbcTemplate.getDataSource().getConnection().getMetaData();
            // MySQL 表名大小写敏感，但通常小写；catalog 传 null，schemaPattern 传 null
            ResultSet columns = metaData.getColumns(null, null, tableName, null);

            List<Map<String, Object>> result = new ArrayList<>();
            while (columns.next()) {
                Map<String, Object> columnInfo = new LinkedHashMap<>();
                columnInfo.put("column_name", columns.getString("COLUMN_NAME"));
                columnInfo.put("type_name", columns.getString("TYPE_NAME"));
                columnInfo.put("column_size", columns.getInt("COLUMN_SIZE"));
                columnInfo.put("nullable", columns.getInt("NULLABLE") == 1 ? "YES" : "NO");
                columnInfo.put("remarks", columns.getString("REMARKS"));
                columnInfo.put("is_autoincrement", columns.getString("IS_AUTOINCREMENT"));
                result.add(columnInfo);
            }
            return ApiResponse.success(result);
        } catch (Exception e) {
            e.printStackTrace();
            return ApiResponse.error("获取表结构失败: " + e.getMessage());
        }
    }

    /**
     * （可选）顺便查前5条数据，看看实际内容长什么样
     */
    @GetMapping("/table-sample-data")
    public ApiResponse<List<Map<String, Object>>> getSampleData(@RequestParam String tableName) {
        try {
            String sql = String.format("SELECT * FROM `%s` LIMIT 5", tableName);
            List<Map<String, Object>> data = forumJdbcTemplate.queryForList(sql);
            return ApiResponse.success(data);
        } catch (Exception e) {
            e.printStackTrace();
            return ApiResponse.error("查询示例数据失败: " + e.getMessage());
        }
    }
}