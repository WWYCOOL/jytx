package com.tianji.learning.service.impl;

import com.tianji.api.client.course.CourseClient;
import com.tianji.api.dto.course.CourseFullInfoDTO;
import com.tianji.api.dto.leanring.LearningLessonDTO;
import com.tianji.api.dto.leanring.LearningRecordDTO;

import com.tianji.common.autoconfigure.mq.RabbitMqHelper;
import com.tianji.common.constants.MqConstants;
import com.tianji.common.exceptions.BizIllegalException;
import com.tianji.common.exceptions.DbException;
import com.tianji.common.utils.BeanUtils;
import com.tianji.common.utils.UserContext;
import com.tianji.learning.domain.dto.LearningRecordFormDTO;
import com.tianji.learning.domain.po.LearningLesson;
import com.tianji.learning.domain.po.LearningRecord;
import com.tianji.learning.enums.LessonStatus;
import com.tianji.learning.enums.SectionType;
import com.tianji.learning.mapper.LearningRecordMapper;
import com.tianji.learning.service.ILearningLessonService;
import com.tianji.learning.service.ILearningRecordService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.tianji.learning.util.LearningRecordDelayTaskHandler;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * <p>
 * 学习记录表 服务实现类
 * </p>
 *
 * @author author
 * @since 2025-03-10
 */
@Service
@RequiredArgsConstructor
public class LearningRecordServiceImpl extends ServiceImpl<LearningRecordMapper, LearningRecord> implements ILearningRecordService {
    private final ILearningLessonService learningLessonService;
    private final CourseClient courseClient;
    private final LearningRecordDelayTaskHandler learningRecordDelayTaskHandler;
    private final RabbitMqHelper mqHelper;

    @Override
    public LearningLessonDTO queryLearningRecordByCourse(Long courseId) {
        //获取当前用户
        Long userId = UserContext.getUser();
        //获取课表信息
        LearningLesson lesson = learningLessonService.getLessonByUserAndCID(userId, courseId);
        //获取学习状态
        List<LearningRecord> records = lambdaQuery().eq(LearningRecord::getLessonId, lesson.getId()).list();
        // 4.封装结果
        LearningLessonDTO dto = new LearningLessonDTO();
        dto.setId(lesson.getId());
        dto.setLatestSectionId(lesson.getLatestSectionId());
        dto.setRecords(BeanUtils.copyList(records, LearningRecordDTO.class));
        return dto;
    }

    @Override
    @Transactional
    public void addLearningRecord(LearningRecordFormDTO recordDTO) {
        //1.获取当前用户
        Long userId = UserContext.getUser();
        //2.判断小节类型
        //判断小节的状态 true：第一次学完
        boolean finished = false;
        if (recordDTO.getSectionType().equals(SectionType.VIDEO)) {
            //2.1处理视频
            finished = handelVideoRecord(recordDTO, userId);
        } else {
            //2.2处理考试
            finished = handelExamRecord(recordDTO, userId);
        }
        if (finished) {
            mqHelper.send(MqConstants.Exchange.LEARNING_EXCHANGE, MqConstants.Key.LEARN_SECTION, userId);
        }
        //如果没有学完的小节，无需更新课表信息
        if (!finished) {
            return;
        }
        //3.修改课程表信息
        handleLearningLessonsChanges(recordDTO);
    }

    private void handleLearningLessonsChanges(LearningRecordFormDTO recordDTO) {
        // 1.查询课表
        LearningLesson lesson = learningLessonService.getById(recordDTO.getLessonId());
        if (lesson == null) {
            throw new BizIllegalException("课程不存在，无法更新数据！");
        }
        // 2.判断是否有新的完成小节
        boolean allLearned = false;

        // 3.如果有新完成的小节，则需要查询课程数据
        CourseFullInfoDTO cInfo = courseClient.getCourseInfoById(lesson.getCourseId(), false, false);
        if (cInfo == null) {
            throw new BizIllegalException("课程不存在，无法更新数据！");
        }
        // 4.比较课程是否全部学完：已学习小节 >= 课程总小节
        allLearned = lesson.getLearnedSections() + 1 >= cInfo.getSectionNum();

        // 5.更新课表
        learningLessonService.lambdaUpdate()
                .set(lesson.getLearnedSections() == 0, LearningLesson::getStatus, LessonStatus.LEARNING.getValue())
                .set(allLearned, LearningLesson::getStatus, LessonStatus.FINISHED.getValue())
                //如果不是第一次完成学习，修改最后学习的课程id和学习时间

                //如果是第一次学习完成，学习章节+1
                .setSql("learned_sections = learned_sections + 1")
                .eq(LearningLesson::getId, lesson.getId())
                .update();
    }

    private boolean handelExamRecord(LearningRecordFormDTO recordDTO, Long userId) {
        //因为是考试，所以直接添加到数据库
        //将dto拷贝为vo
        LearningRecord learningRecord = BeanUtils.copyBean(recordDTO, LearningRecord.class);
        learningRecord.setUserId(userId);
        learningRecord.setFinished(true);
        learningRecord.setFinishTime(recordDTO.getCommitTime());
        //保存
        boolean flag = save(learningRecord);
        if (!flag) {
            throw new DbException("新增考试记录失败！");
        }
        return true;
    }

    private boolean handelVideoRecord(LearningRecordFormDTO recordDTO, Long userId) {
        //查询旧数据
        LearningRecord old = queryOldRecord(recordDTO.getLessonId(), recordDTO.getSectionId());
        if (old == null) {
            //数据不存在直接新增
            LearningRecord learningRecord = BeanUtils.copyBean(recordDTO, LearningRecord.class);
            learningRecord.setUserId(userId);
            boolean flag = saveOrUpdate(learningRecord);
            if (!flag) {
                throw new DbException("课程记录保存失败");
            }
            return false;
        }
        //存在则更新，判断是否是第一次完成学习
        //如果完成了，但是时间小于提交时间，就是重复学习
        //如果没完成，但是时间大于提交时间，就是第一次完成
        boolean finished = !old.getFinished() && old.getMoment() * 2 > recordDTO.getDuration();

        //如果不是第一次学完，缓存到redis。。。
        if (!finished) {
            LearningRecord record = BeanUtils.copyBean(recordDTO, LearningRecord.class);
            record.setId(old.getId());
            record.setFinished(old.getFinished());
            learningRecordDelayTaskHandler.addLearningRecordTask(record);
            return false;
        }
        boolean success = lambdaUpdate()
                .set(LearningRecord::getMoment, recordDTO.getMoment())
                //如果是第一次完成学习，修改完成状态和完成时间
                .set(LearningRecord::getFinished, true)
                .set(LearningRecord::getFinishTime, recordDTO.getCommitTime())
                .eq(LearningRecord::getId, old.getId())
                .update();
        if (!success) {
            throw new DbException("更新学习记录失败");
        }
        learningRecordDelayTaskHandler.cleanCache(old.getLessonId(), old.getSectionId());
        return true;
    }

    //查询旧的课程记录
    private LearningRecord queryOldRecord(Long lessonId, Long sectionId) {
        //1.查询缓存
        LearningRecord learningRecord = learningRecordDelayTaskHandler.readRecordCache(lessonId, sectionId);
        //2.命中直接返回
        if (learningRecord != null) {
            return learningRecord;
        }
        //3.未命中查询数据库
        learningRecord = lambdaQuery()
                .eq(LearningRecord::getLessonId, lessonId)
                .eq(LearningRecord::getSectionId, sectionId)
                .one();
        //4.写入缓存
        learningRecordDelayTaskHandler.writeRecordCache(learningRecord);
        return learningRecord;
    }
}
