// backend/src/main/java/com/zepdi/chatframebackend/entity/DicItem.java
package com.zepdi.chatframebackend.entity;

import lombok.Data;

@Data
public class DicItem {
    private Long id;
    private String name;
    private Long parentId; // 对应数据库字段 parent_id
}