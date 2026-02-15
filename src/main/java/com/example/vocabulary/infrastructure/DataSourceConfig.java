package com.example.vocabulary.infrastructure;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import javax.sql.DataSource;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

@Slf4j
@Configuration
public class DataSourceConfig {

    @Value("${spring.datasource.url:jdbc:sqlite:./data/vocabulary.db}")
    private String url;

    @Bean
    public DataSource dataSource() {
        ensureDataDirectoryExists();
        DriverManagerDataSource ds = new DriverManagerDataSource();
        ds.setDriverClassName("org.sqlite.JDBC");
        ds.setUrl(url);
        return ds;
    }

    private void ensureDataDirectoryExists() {
        if (url.startsWith("jdbc:sqlite:")) {
            String path = url.substring("jdbc:sqlite:".length()).split("\\?")[0];
            Path dir = Paths.get(path).getParent();
            if (dir != null) {
                try {
                    Files.createDirectories(dir);
                } catch (Exception e) {
                    // ignore
                }
            }
        }
    }
}
