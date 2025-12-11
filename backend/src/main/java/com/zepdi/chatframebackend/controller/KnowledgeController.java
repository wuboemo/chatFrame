package com.zepdi.chatframebackend.controller;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.zepdi.chatframebackend.dto.ApiResponse;
import com.zepdi.chatframebackend.entity.UserConfig;
import org.bson.Document;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.*;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/fastgptApi")
public class KnowledgeController {

    @Autowired
    private MongoTemplate mongoTemplate;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    private static final String TEST_USER_ID = "test_user_001";

    /**
     * 根据 shareId 获取该分享链接所关联的知识库列表（只返回 _id 和 name）
     */
    @GetMapping("/dataset/files")
    public ApiResponse<Map<String, Object>> getDatasetFilesByShareId(
            @RequestParam("shareId") String shareId) {

        Map<String, Object> debugInfo = new LinkedHashMap<>(); // 存放所有调试信息
        debugInfo.put("shareId", shareId);

        if (shareId == null || shareId.trim().isEmpty()) {
            return ApiResponse.error("缺少必需参数: shareId");
        }

        try {
            // Step 1: 根据 shareId 查 outlinks 得到 appId
            Document outlink = mongoTemplate.getCollection("outlinks")
                    .find(new Document("shareId", shareId))
                    .first();

            if (outlink == null) {
                System.out.println("❌ 未找到 shareId: " + shareId);
                debugInfo.put("outlink", null);
                return ApiResponse.error("无效的 shareId，未找到对应的共享链接");
            }

            System.out.println("✅ 找到 outlink: " + outlink.toJson());
            debugInfo.put("outlink", outlink.toJson());

            Object appIdObj = outlink.get("appId");
            if (appIdObj == null) {
                System.out.println("❌ appId 为空");
                debugInfo.put("appId", null);
                return ApiResponse.error("该 shareId 未关联任何应用");
            }
            String appId = appIdObj.toString();
            debugInfo.put("appId", appId);
            System.out.println("✅ appId = " + appId);

            // Step 2: 根据 appId 查 apps 集合
            Document app = mongoTemplate.findById(appId, Document.class, "apps");
            if (app == null) {
                System.out.println("❌ 未找到 app: " + appId);
                debugInfo.put("app_exists", false);
                return ApiResponse.error("未找到对应的应用 (appId: " + appId + ")");
            }

            debugInfo.put("app_exists", true);
            System.out.println("✅ 找到 app 文档");

            Object modulesObj = app.get("modules");
            if (!(modulesObj instanceof List)) {
                System.out.println(
                        "❌ modules 不是列表类型: " + (modulesObj != null ? modulesObj.getClass().getName() : "null"));
                debugInfo.put("modules_type", modulesObj != null ? modulesObj.getClass().getName() : "null");
                debugInfo.put("modules_count", 0);
                return ApiResponse.error("应用配置中没有有效的模块定义");
            }

            List<?> modules = (List<?>) modulesObj;
            debugInfo.put("modules_count", modules.size());
            System.out.println("✅ modules 数量: " + modules.size());

            Set<String> datasetIdStrings = new HashSet<>(); // 先存字符串

            boolean foundNode = false;
            for (Object moduleObj : modules) {
                if (!(moduleObj instanceof Document))
                    continue;

                Document module = (Document) moduleObj;
                String nodeType = (String) module.get("flowNodeType");

                if ("datasetSearchNode".equals(nodeType)) {
                    foundNode = true;
                    System.out.println("✅ 发现 datasetSearchNode 节点");

                    Object inputsObj = module.get("inputs");
                    if (inputsObj instanceof List) {
                        List<?> inputs = (List<?>) inputsObj;
                        for (Object inputObj : inputs) {
                            if (!(inputObj instanceof Document))
                                continue;
                            Document input = (Document) inputObj;
                            String key = (String) input.get("key");

                            if ("datasets".equals(key)) {
                                System.out.println("✅ 找到 datasets 输入项");

                                Object valueObj = input.get("value");
                                if (valueObj instanceof List) {
                                    for (Object item : (List<?>) valueObj) {
                                        if (item instanceof Document) {
                                            Document itemDoc = (Document) item;
                                            Object datasetIdObj = itemDoc.get("datasetId");
                                            if (datasetIdObj != null) {
                                                String datasetIdStr = datasetIdObj.toString();
                                                datasetIdStrings.add(datasetIdStr);
                                                System.out.println("📎 成功提取 datasetId (字符串): " + datasetIdStr);
                                            } else {
                                                System.out.println("⚠️ value 中的对象缺少 datasetId 字段: " + itemDoc.toJson());
                                            }
                                        } else {
                                            System.out.println("⚠️ value 中的元素不是对象: " + item);
                                        }
                                    }
                                } else {
                                    System.out.println("⚠️ 'value' 不是数组类型: " + valueObj);
                                }
                            }
                        }
                    }
                }
            }

            debugInfo.put("found_datasetSearchNode", foundNode);
            debugInfo.put("datasetIds_extracted", new ArrayList<>(datasetIdStrings));
            System.out.println("🔍 提取到的 datasetId 字符串: " + datasetIdStrings);

            if (datasetIdStrings.isEmpty()) {
                System.out.println("🟡 未提取到任何 datasetId，可能是未绑定知识库或结构不匹配");
                debugInfo.put("datasets_in_db", 0);
                Map<String, Object> resultData = new LinkedHashMap<>();
                resultData.put("files", new ArrayList<>());
                resultData.put("debug", debugInfo);
                return ApiResponse.success(resultData);
            }

            // ✅ Step 3: 将字符串转换为 ObjectId 列表，并查询 dataset_collections.collectionId 字段！！！
            List<org.bson.types.ObjectId> objectIdList = datasetIdStrings.stream()
                    .map(id -> new org.bson.types.ObjectId(id))
                    .collect(Collectors.toList());

            // ✅ 构建正确的查询条件：{ datasetId: { $in: [...] } }
            Document queryFilter = new Document("datasetId", new Document("$in", objectIdList));

            // ✅ 可选：加上 teamId 过滤更安全（如果你知道 teamId）
            // String teamId = (String) outlink.get("teamId"); // 如果需要严格权限控制
            // if (teamId != null && !teamId.isEmpty()) {
            // queryFilter.append("teamId", new org.bson.types.ObjectId(teamId));
            // }

            System.out.println("🔍 正在执行查询: dataset_collections.find(" + queryFilter.toJson() + ")");

            List<Document> datasets = mongoTemplate.getCollection("dataset_collections")
                    .find(queryFilter)
                    .into(new ArrayList<>());

            debugInfo.put("datasets_in_db", datasets.size());
            System.out.println("✅ 在数据库中查到 " + datasets.size() + " 个知识库");

            // 返回结果：只包含 _id 和 name
            List<Map<String, Object>> fileResult = datasets.stream().map(doc -> {
                Map<String, Object> map = new LinkedHashMap<>();
                map.put("_id", doc.getObjectId("_id").toString()); // 确保 _id 输出为字符串
                map.put("name", doc.getString("name"));
                return map;
            }).collect(Collectors.toList());

            // 构造最终返回数据
            Map<String, Object> resultData = new LinkedHashMap<>();
            resultData.put("files", fileResult);
            resultData.put("debug", debugInfo);

            return ApiResponse.success(resultData);

        } catch (Exception e) {
            e.printStackTrace();
            debugInfo.put("error", e.getMessage());
            Map<String, Object> resultData = new LinkedHashMap<>();
            resultData.put("files", new ArrayList<>());
            resultData.put("debug", debugInfo);
            return ApiResponse.success(resultData); // 即使异常也返回 debug 信息
        }
    }

    /**
     * 获取当前用户的配置（selectedIds + userDefinedGroups）
     */
    @GetMapping("/user/config")
    public ApiResponse<UserConfig> getUserConfig(
            @RequestParam(value = "userId", required = false) String userIdFromQuery) {
        // 优先从 query 参数获取 userId（前端 GET 请求传过来的）
        String userId = userIdFromQuery;
        if (userId == null || userId.trim().isEmpty()) {
            // 如果没有，也可以考虑 fallback 到 header 或 session，但你们是内部用，直接报错或匿名
            // 这里为了安全起见，不允许空 userId（避免污染数据）
            return ApiResponse.error("缺少 userId 参数");
        }

        String sql = "SELECT id, user_id, config, updated_at FROM user_knowledge_selection WHERE user_id = ?";

        try {
            List<UserConfig> result = jdbcTemplate.query(sql,
                    (rs, rowNum) -> {
                        UserConfig config = new UserConfig();
                        config.setId(rs.getLong("id"));
                        config.setUserId(rs.getString("user_id"));

                        String jsonStr = rs.getString("config");
                        UserConfig.ConfigData configData = new UserConfig.ConfigData();

                        if (jsonStr != null && !jsonStr.trim().isEmpty()) {
                            try {
                                configData = objectMapper.readValue(jsonStr, UserConfig.ConfigData.class);
                                if (configData.getUserDefinedGroups() == null) {
                                    configData.setUserDefinedGroups(new HashMap<>());
                                }
                                if (configData.getFileTags() == null) {
                                    configData.setFileTags(new HashMap<>());
                                }
                            } catch (Exception e) {
                                System.err.println("JSON 反序列化失败，使用默认配置: " + e.getMessage());
                                configData = new UserConfig.ConfigData();
                            }
                        } else {
                            configData = new UserConfig.ConfigData();
                        }

                        config.setConfig(configData);
                        config.setUpdatedAt(rs.getString("updated_at"));
                        return config;
                    }, userId);

            if (result.isEmpty()) {
                UserConfig defaultConfig = new UserConfig();
                defaultConfig.setUserId(userId);
                defaultConfig.setConfig(new UserConfig.ConfigData());
                return ApiResponse.success(defaultConfig);
            }

            return ApiResponse.success(result.get(0));
        } catch (Exception e) {
            return ApiResponse.error("查询用户配置失败: " + e.getMessage());
        }
    }

    /**
     * 保存用户的配置
     */
    @PostMapping("/user/config")
    public ApiResponse<String> saveUserConfig(@RequestBody UserConfig userConfig) {
        // 这里仍从 body 获取 userId（前端 POST 时已传）
        String userId = userConfig.getUserId();
        if (userId == null || userId.trim().isEmpty()) {
            return ApiResponse.error("userId 不能为空");
        }

        String upsertSql = "INSERT INTO user_knowledge_selection (user_id, config) VALUES (?, ?) " +
                "ON DUPLICATE KEY UPDATE config = VALUES(config)";

        try {
            String configJson = objectMapper.writeValueAsString(userConfig.getConfig());
            jdbcTemplate.update(upsertSql, userId, configJson);
            return ApiResponse.success("配置保存成功");
        } catch (JsonProcessingException e) {
            return ApiResponse.error("配置数据格式错误: " + e.getMessage());
        } catch (Exception e) {
            return ApiResponse.error("保存失败: " + e.getMessage());
        }
    }

    /**
     * FastGPT 调用专用接口：根据 userId 获取用户当前选中的文件 ID 列表
     * ⚠️ 此接口无身份认证，请确保 userId 不可轻易猜测（如使用 UUID）
     */
    @GetMapping("/fastgpt/files/{userId}")
    public Map<String, Object> getSelectedFileIdsForFastGpt(@PathVariable String userId) {
        if (userId == null || userId.trim().isEmpty()) {
            Map<String, Object> errorResponse = new HashMap<>();
            errorResponse.put("error", "userId is required");
            return errorResponse;
        }

        try {
            String sql = "SELECT config FROM user_knowledge_selection WHERE user_id = ?";
            String configJson = jdbcTemplate.queryForObject(sql, String.class, userId);

            List<String> fileIds = new ArrayList<>();
            if (configJson != null && !configJson.trim().isEmpty()) {
                UserConfig.ConfigData configData = objectMapper.readValue(configJson, UserConfig.ConfigData.class);
                if (configData.getSelectedIds() != null) {
                    fileIds = configData.getSelectedIds();
                }
            }

            Map<String, Object> response = new HashMap<>();
            response.put("fileIds", fileIds);
            return response;

        } catch (org.springframework.dao.EmptyResultDataAccessException e) {
            Map<String, Object> response = new HashMap<>();
            response.put("fileIds", new ArrayList<String>());
            return response;
        } catch (Exception e) {
            e.printStackTrace();
            Map<String, Object> errorResponse = new HashMap<>();
            errorResponse.put("error", "Internal server error");
            errorResponse.put("fileIds", new ArrayList<String>());
            return errorResponse;
        }
    }

    private String getCurrentUserId() {
        // TODO 上线时替换为真实用户 ID 获取逻辑
        return TEST_USER_ID;
    }

}