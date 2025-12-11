// backend\src\main\java\com\zepdi\chatframebackend\config\DataSourceConfig.java
package com.zepdi.chatframebackend.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.jdbc.DataSourceBuilder;
import org.springframework.boot.autoconfigure.jdbc.DataSourceProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;

import javax.sql.DataSource;

@Configuration
public class DataSourceConfig {

    // ========== 主数据源：appraise ==========
    @Bean
    @Primary
    @ConfigurationProperties("spring.datasource.primary")
    public DataSourceProperties primaryDataSourceProperties() {
        return new DataSourceProperties();
    }

    @Bean
    @Primary
    public DataSource primaryDataSource() {
        return primaryDataSourceProperties().initializeDataSourceBuilder().build();
    }

    @Bean
    @Primary
    public JdbcTemplate jdbcTemplate() {
        return new JdbcTemplate(primaryDataSource());
    }

    // ========== 第二个数据源：fd_forum ==========
    
    @Bean
    @ConfigurationProperties("spring.datasource.forum")
    public DataSourceProperties forumDataSourceProperties() {
        return new DataSourceProperties();
    }

    @Bean
    public DataSource forumDataSource() {
        return forumDataSourceProperties().initializeDataSourceBuilder().build();
    }

    @Bean
    public JdbcTemplate forumJdbcTemplate() {
        return new JdbcTemplate(forumDataSource());
    }
    
}