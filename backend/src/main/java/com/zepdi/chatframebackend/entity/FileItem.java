package com.zepdi.chatframebackend.entity;

import lombok.Data;

@Data
public class FileItem {
    private Long id;
    private String title;
    private String tagCodes;  // 如果 tagCodes 是 JSON 数组字符串（如 "[1,2,3]"），前端自行解析
}