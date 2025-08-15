package com.tianji.learning.service;

import com.tianji.api.dto.trade.OrderBasicDTO;
import com.tianji.common.domain.R;
import com.tianji.common.domain.dto.PageDTO;
import com.tianji.common.domain.query.PageQuery;
import com.tianji.learning.domain.dto.LearningPlanDTO;
import com.tianji.learning.domain.po.LearningLesson;
import com.baomidou.mybatisplus.extension.service.IService;
import com.tianji.learning.domain.vo.LearningLessonVO;
import com.tianji.learning.domain.vo.LearningPlanPageVO;

import java.util.List;

/**
 * <p>
 * 学生课程表 服务类
 * </p>
 *
 * @author author
 * @since 2025-03-06
 */

public interface ILearningLessonService extends IService<LearningLesson> {

    void addUserLesson(Long userId, List<Long> courseIds);

    PageDTO<LearningLessonVO> pageLesson(PageQuery pageQuery);

    LearningLessonVO getLearningNow();

    void deleteUserLesson(OrderBasicDTO orderBasicDTO);

    Long isLessonValid(Long courseId);


    LearningLessonVO getUserLessonStatus(Long courseId);

    Integer countLearningNum(Long courseId);

    LearningLesson getLessonByUserAndCID(Long userId, Long courseId);

    void savePlans(LearningPlanDTO learningPlanDTO);

    LearningPlanPageVO pagePlans(PageQuery pageQuery);

}
