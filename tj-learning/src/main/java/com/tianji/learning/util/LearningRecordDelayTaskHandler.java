package com.tianji.learning.util;

import cn.hutool.json.JSON;
import com.tianji.common.utils.JsonUtils;
import com.tianji.common.utils.StringUtils;
import com.tianji.learning.domain.po.LearningLesson;
import com.tianji.learning.domain.po.LearningRecord;
import com.tianji.learning.mapper.LearningLessonMapper;
import com.tianji.learning.mapper.LearningRecordMapper;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import javax.annotation.PostConstruct;
import javax.annotation.PreDestroy;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.DelayQueue;

@Slf4j
@Component
@RequiredArgsConstructor
public class LearningRecordDelayTaskHandler {
    private final LearningRecordMapper learningRecordMapper;
    private final LearningLessonMapper learningLessonMapper;
    private final StringRedisTemplate redisTemplate;
    private final DelayQueue<DelayTask<RecordTaskData>> queue = new DelayQueue<>();
    private final static String RECORD_KEY_TEMPLATE = "learning:record:{}";
    private boolean begin = true;

    //在当前类初始化以后调用这个方法
    @PostConstruct
    public void init() {
        CompletableFuture.runAsync(this::handleDelayTask);
    }

    @PreDestroy
    public void destroy() {
        begin = false;
        log.debug("延迟任务停止");
    }

    //添加学习记录任务
    public void addLearningRecordTask(LearningRecord record) {
        //1.添加数据到redis
        writeRecordCache(record);
        //2.提交延迟任务到delayQueue
        addDelayQueue(record);
    }

    //读取缓存数据
    public LearningRecord readRecordCache(Long lessonId, Long sectionId) {
        try {
            //获取key
            String key = StringUtils.format(RECORD_KEY_TEMPLATE, lessonId);
            //读取缓存数据
            Object cacheData = redisTemplate.opsForHash().get(key, sectionId.toString());
            if (cacheData == null) {
                return null;
            }
            //转为LearningRecord
            return JsonUtils.toBean(cacheData.toString(), LearningRecord.class);
        } catch (Exception e) {
            log.error("缓存读取异常", e);
            return null;
        }
    }

    //删除缓存数据
    public void cleanCache(Long lessonId, Long sectionId) {
        String key = StringUtils.format(RECORD_KEY_TEMPLATE, lessonId);
        redisTemplate.opsForHash().delete(key, sectionId.toString());
    }

    public void handleDelayTask() {
        while (begin) {
            try {
                //1.获取到期的延迟数据
                DelayTask<RecordTaskData> take = queue.take();
                RecordTaskData data = take.getData();
                //2.查询redis缓存
                LearningRecord record = readRecordCache(data.getLessonId(), data.getSectionId());
                if (record == null) {
                    continue;
                }
                //3.比较数据，moment

                if (!data.getMoment().equals(record.getMoment())) {
                    //3.1不一致说明用户还在提交视频播放数据，放弃旧数据
                    continue;
                } else {
                    //3.2一致说明用户没有提交视频记录，对数据持久化
                    //更新学习记录
                    record.setFinished(null);
                    learningRecordMapper.updateById(record);
                    //更新课表信息
                    LearningLesson learningLesson = new LearningLesson();
                    learningLesson.setId(record.getLessonId());
                    learningLesson.setLatestLearnTime(LocalDateTime.now());
                    learningLesson.setLatestSectionId(record.getSectionId());
                    learningLessonMapper.updateById(learningLesson);
                }

            } catch (InterruptedException e) {
                log.error("处理延迟任务发生异常", e);
            }
        }
    }

    public void addDelayQueue(LearningRecord record) {
        RecordTaskData recordTaskData = new RecordTaskData(record);
        queue.add(new DelayTask<>(recordTaskData, Duration.ofSeconds(20)));

    }

    public void writeRecordCache(LearningRecord record) {
        log.debug("添加课程数据到缓存");
        try {
            //1.数据转换
            RecordCacheData recordCacheData = new RecordCacheData(record);
            String json = JsonUtils.toJsonStr(recordCacheData);
            //2.添加缓存
            String key = StringUtils.format(RECORD_KEY_TEMPLATE, record.getLessonId());
            redisTemplate.opsForHash().put(key, record.getSectionId().toString(), json);
            //3.添加过期时间
            redisTemplate.expire(key, Duration.ofMinutes(1));
        } catch (Exception e) {
            log.error("添加课程数据到缓存失败");
        }
    }

    @Data
    @NoArgsConstructor
    public static class RecordCacheData {
        private Long id;
        private Integer moment;
        private boolean finished;

        public RecordCacheData(LearningRecord record) {
            this.id = record.getId();
            this.moment = record.getMoment();
            this.finished = record.getFinished();
        }
    }

    @Data
    @NoArgsConstructor
    public static class RecordTaskData {
        private Long lessonId;
        private Long sectionId;
        private Integer moment;

        public RecordTaskData(LearningRecord record) {
            this.lessonId = record.getLessonId();
            this.sectionId = record.getSectionId();
            this.moment = record.getMoment();
        }
    }
}
