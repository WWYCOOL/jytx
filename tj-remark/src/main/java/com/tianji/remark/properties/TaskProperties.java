package com.tianji.remark.properties;

import lombok.AllArgsConstructor;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.ConstructorBinding;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
@ConfigurationProperties(prefix = "tj.task")
@Data

public class TaskProperties {
    //点赞的业务类型
    private List<String> BIZ_TYPE;
    //获取最大条数
    private Long BIZ_MAX_SIZE;
    //定时任务时间
    private Long TIME;
}
