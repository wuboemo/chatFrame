package com.zepdi.chatframebackend.controller;

import com.zepdi.chatframebackend.dto.ApiResponse;
import com.zepdi.chatframebackend.entity.FileItem;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;

@RestController
@RequestMapping("/fastgptApi/forum")
public class ForumFileController {

    private final JdbcTemplate forumJdbcTemplate;

    public ForumFileController(@Qualifier("forumJdbcTemplate") JdbcTemplate forumJdbcTemplate) {
        this.forumJdbcTemplate = forumJdbcTemplate;
    }

    /**
     * 获取 fd_forum.file 表中的 id, title, tagCodes 字段（只读）
     */
    @GetMapping("/files")
    public ApiResponse<List<FileItem>> listFiles() {
        try {
            String sql = "SELECT id, title, tagCodes FROM file ORDER BY id DESC";
            List<FileItem> files = forumJdbcTemplate.query(sql, (rs, rowNum) -> mapRowToEntity(rs));
            return ApiResponse.success(files);
        } catch (Exception e) {
            e.printStackTrace();
            return ApiResponse.error("查询文件列表失败: " + e.getMessage());
        }
    }

    /**
     * 预览文件（返回 PDF 二进制流）
     */
    @GetMapping("/file/previewFile")
    public ResponseEntity<?> previewFile(@RequestParam Long fileId) {
        try {
            // 1. 查询文件记录：现在使用 `url` 字段
            String sql = "SELECT url FROM file WHERE id = ?";
            String fileUrl = forumJdbcTemplate.queryForObject(sql, String.class, fileId);
            
            if (fileUrl == null || fileUrl.trim().isEmpty()) {
                return ResponseEntity.ok()
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{\"success\":false,\"message\":\"文件路径不存在\"}");
            }

            // 2. 构建文件路径（假设 url 是服务器上的绝对路径，如 /data/files/xxx.pdf）
            Path filePath = Paths.get(fileUrl);
            if (!Files.exists(filePath)) {
                return ResponseEntity.ok()
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{\"success\":false,\"message\":\"文件未找到\"}");
            }

            // 3. 读取文件内容
            byte[] fileBytes = Files.readAllBytes(filePath);

            // 4. 设置响应头
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_PDF);

            return new ResponseEntity<>(fileBytes, headers, HttpStatus.OK);

        } catch (Exception e) {
            e.printStackTrace();
            // 返回 JSON 错误格式，与前端 reader.readAsText 兼容
            String errorMsg = "{\"success\":false,\"message\":\"预览失败: " + e.getMessage().replace("\"", "'") + "\"}";
            return ResponseEntity.ok()
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(errorMsg);
        }
    }

    private FileItem mapRowToEntity(ResultSet rs) throws SQLException {
        FileItem item = new FileItem();
        item.setId(rs.getLong("id"));
        item.setTitle(rs.getString("title"));
        item.setTagCodes(rs.getString("tagCodes")); // 可能为 null
        return item;
    }
}