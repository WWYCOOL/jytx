package com.tianji.learning.config;

import com.baomidou.mybatisplus.extension.plugins.handler.TableNameHandler;
import com.baomidou.mybatisplus.extension.plugins.inner.DynamicTableNameInnerInterceptor;
import com.tianji.learning.util.TableInfoContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.HashMap;
import java.util.Map;

@Configuration
public class MybatisConfiguration {
    @Bean
    public DynamicTableNameInnerInterceptor dynamicTableNameInnerInterceptor() {
        //创建 tableNameHandler
        TableNameHandler tableNameHandler = new TableNameHandler() {
            @Override
            public String dynamicTableName(String sql, String tableName) {
                //获取当前线程的动态表名
                String tableInfo = TableInfoContext.getInfo();
                //如果为空返回原始表名
                return tableInfo==null?tableName:tableInfo;
            }
        };
        Map<String, TableNameHandler> map = new HashMap<>();
        //将需要动态改变表名的插入到map中
        map.put("points_board", tableNameHandler);
        map.put("points_record", tableNameHandler);
        return new DynamicTableNameInnerInterceptor(map);
    }
}
