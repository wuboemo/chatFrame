// backend/src/main/java/com/zepdi/chatframebackend/controller/DicItemController.java
package com.zepdi.chatframebackend.controller;

import com.zepdi.chatframebackend.dto.ApiResponse;
import com.zepdi.chatframebackend.entity.DicItem;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;

@RestController
@RequestMapping("/fastgptApi/dic")
public class DicItemController {

    private final JdbcTemplate forumJdbcTemplate;

    public DicItemController(@Qualifier("forumJdbcTemplate") JdbcTemplate forumJdbcTemplate) {
        this.forumJdbcTemplate = forumJdbcTemplate;
    }

    /**
     * 获取 fd_forum.dic_item 表中的 id, name, parent_id 字段
     */
    @GetMapping("/items")
    public ApiResponse<List<DicItem>> listDicItems() {
        try {
            String sql = "SELECT id, name, parent_id FROM dic_item ORDER BY id";
            List<DicItem> items = forumJdbcTemplate.query(sql, (rs, rowNum) -> mapRowToEntity(rs));
            return ApiResponse.success(items);
        } catch (Exception e) {
            e.printStackTrace();
            return ApiResponse.error("查询字典项失败: " + e.getMessage());
        }
    }

    private DicItem mapRowToEntity(ResultSet rs) throws SQLException {
        DicItem item = new DicItem();
        item.setId(rs.getLong("id"));
        item.setName(rs.getString("name"));
        // parent_id 可能为 NULL，使用 getLong 会返回 0，所以建议用 getObject 判断
        Long parentId = rs.getObject("parent_id", Long.class);
        item.setParentId(parentId); // 允许为 null
        return item;
    }
}