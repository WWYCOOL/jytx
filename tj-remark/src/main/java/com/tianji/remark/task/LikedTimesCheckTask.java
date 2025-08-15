package com.tianji.remark.task;

import com.tianji.common.autoconfigure.mq.RabbitMqHelper;
import com.tianji.remark.properties.TaskProperties;
import com.tianji.remark.service.ILikedRecordService;
import io.reactivex.annotations.SchedulerSupport;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

@Component
@RequiredArgsConstructor
public class LikedTimesCheckTask {

    private final TaskProperties taskProperties;
    private final ILikedRecordService likedRecordService;

    /***
     * 定时读取redis的点数数量，发送到mq
     */
    @Scheduled(fixedDelayString = "${tj.task.TIME}")
    public void checkLikedTimes() {
        for (String type : taskProperties.getBIZ_TYPE()) {
            likedRecordService.readLikedTimesAndSendMessage(type,taskProperties.getBIZ_MAX_SIZE() );
        }
    }
}
