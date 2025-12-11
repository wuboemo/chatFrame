// backend\src\main\java\com\zepdi\chatframebackend\controller\MongoCollectionController.java

package com.zepdi.chatframebackend.controller;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.bson.Document;

@RestController
public class MongoCollectionController {

    @Autowired
    private MongoTemplate mongoTemplate;

    /**
     * 获取当前 MongoDB 数据库中所有的集合名
     */
    @GetMapping("/fastgptApi/mongo/collections")
    public List<String> getCollections() {
        return mongoTemplate.getCollectionNames().stream()
                .sorted()
                .collect(Collectors.toList());
    }

    /**
     * 查询某个集合的前 N 条文档
     */
    @GetMapping("/fastgptApi/mongo/data")
    public List<Map<String, Object>> getCollectionData(
            @RequestParam String collection,
            @RequestParam(defaultValue = "5") int limit) {

        return mongoTemplate
                .findAll(Document.class, collection)
                .stream()
                .limit(limit)
                .map(doc -> {
                    Map<String, Object> map = new LinkedHashMap<>();
                    doc.forEach(map::put);
                    return map;
                })
                .collect(Collectors.toList());
    }
}