package com.tianji.learning.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.conditions.query.LambdaQueryChainWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.tianji.api.client.course.CatalogueClient;
import com.tianji.api.client.course.CategoryClient;
import com.tianji.api.client.course.CourseClient;
import com.tianji.api.dto.IdAndNumDTO;
import com.tianji.api.dto.course.CataSimpleInfoDTO;
import com.tianji.api.dto.course.CategoryBasicDTO;
import com.tianji.api.dto.course.CourseFullInfoDTO;
import com.tianji.api.dto.course.CourseSimpleInfoDTO;
import com.tianji.api.dto.trade.OrderBasicDTO;
import com.tianji.common.domain.R;
import com.tianji.common.domain.dto.PageDTO;
import com.tianji.common.domain.query.PageQuery;
import com.tianji.common.exceptions.BadRequestException;
import com.tianji.common.utils.*;
import com.tianji.learning.domain.dto.LearningPlanDTO;
import com.tianji.learning.domain.po.LearningLesson;
import com.tianji.learning.domain.po.LearningRecord;
import com.tianji.learning.domain.vo.LearningLessonVO;
import com.tianji.learning.domain.vo.LearningPlanPageVO;
import com.tianji.learning.domain.vo.LearningPlanVO;
import com.tianji.learning.enums.LessonStatus;
import com.tianji.learning.enums.PlanStatus;
import com.tianji.learning.mapper.LearningLessonMapper;
import com.tianji.learning.mapper.LearningRecordMapper;
import com.tianji.learning.service.ILearningLessonService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.catalina.User;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.validation.constraints.Min;
import javax.validation.constraints.NotNull;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * <p>
 * 学生课程表 服务实现类
 * </p>
 *
 * @author author
 * @since 2025-03-06
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class LearningLessonServiceImpl extends ServiceImpl<LearningLessonMapper, LearningLesson> implements ILearningLessonService {
    private final CourseClient courseClient;
    private final CatalogueClient catalogueClient;
    private final LearningRecordMapper learningRecordMapper;

    @Override
    @Transactional
    public void addUserLesson(Long userId, List<Long> courseIds) {
        //获取课程信息
        List<CourseSimpleInfoDTO> simpleInfoList = courseClient.getSimpleInfoList(courseIds);
        if (CollUtils.isEmpty(simpleInfoList)) {
            // 课程不存在，无法添加
            log.error("课程信息不存在，无法添加到课表");
            return;
        }
        //创建批量添加的集合
        ArrayList<LearningLesson> list = new ArrayList<>(simpleInfoList.size());
        //遍历课程信息的过期时间
        //创建批量添加对象
        for (CourseSimpleInfoDTO info : simpleInfoList) {
            LearningLesson learningLesson = new LearningLesson();
            //获取过期月数
            Integer validDuration = info.getValidDuration();
            if (validDuration != null && validDuration > 0) {
                LocalDateTime now = LocalDateTime.now();
                learningLesson.setCreateTime(now);
                learningLesson.setExpireTime(now.plusMonths(validDuration));
            }
            learningLesson.setUserId(userId);
            learningLesson.setCourseId(info.getId());
            list.add(learningLesson);
        }
        saveBatch(list);
    }

    @Override
    public PageDTO<LearningLessonVO> pageLesson(PageQuery pageQuery) {
        //从线程中取出用户id
        Long userId = UserContext.getUser();
        //分页查询
        Page<LearningLesson> page = lambdaQuery().eq(LearningLesson::getUserId, userId)
                .page(pageQuery.toMpPage(pageQuery.getSortBy(), false));
        //分页查询结果
        List<LearningLesson> records = page.getRecords();
        //如果结果为空，返回空集合
        if (CollUtils.isEmpty(records)) {
            return PageDTO.empty(page);
        }
//获取课程信息
        Map<Long, CourseSimpleInfoDTO> cmap = getCourseSimpleInfo(records);
        ArrayList<LearningLessonVO> list = new ArrayList<>(records.size());
        for (LearningLesson lesson : records) {
            //将po对象拷贝为vo
            LearningLessonVO learningLessonVO = BeanUtils.copyBean(lesson, LearningLessonVO.class);
            //根据上面获取到的详细课程信息,根据id获取数据
            CourseSimpleInfoDTO courseSimpleInfoDTO = cmap.get(lesson.getCourseId());
            //将信息封装到vo
            learningLessonVO.setCourseCoverUrl(courseSimpleInfoDTO.getCoverUrl());
            learningLessonVO.setCourseName(courseSimpleInfoDTO.getName());
            learningLessonVO.setSections(courseSimpleInfoDTO.getSectionNum());
            //添加到集合
            list.add(learningLessonVO);
        }
        return PageDTO.of(page, list);
    }

    //获取正在学习的课程
    @Override
    public LearningLessonVO getLearningNow() {
        //获取当前操作用户id
        Long userId = UserContext.getUser();
        //获取当前课程信息
        LearningLesson lesson = lambdaQuery()
                .eq(LearningLesson::getUserId, userId)
                .eq(LearningLesson::getStatus, LessonStatus.LEARNING.getValue())
                .orderByDesc(LearningLesson::getLatestLearnTime)
                .last("limit 1")
                .one();
        if (lesson == null) {
            return null;
        }
        //拷贝po到vo
        LearningLessonVO learningLessonVO = BeanUtils.copyProperties(lesson, LearningLessonVO.class);
        //查询课程信息
        CourseFullInfoDTO cInfo = courseClient.getCourseInfoById(learningLessonVO.getCourseId(), false, false);
        if (cInfo == null) {
            throw new BadRequestException("课程不存在");
        }
        //封装课程信息
        learningLessonVO.setCourseCoverUrl(cInfo.getCoverUrl());
        learningLessonVO.setCourseName(cInfo.getName());
        learningLessonVO.setSections(cInfo.getSectionNum());
        //查询总课程
        Integer count = lambdaQuery().eq(LearningLesson::getUserId, userId).count();
        learningLessonVO.setCourseAmount(count);
        List<CataSimpleInfoDTO> cataInfos =
                catalogueClient.batchQueryCatalogue(CollUtils.singletonList(lesson.getLatestSectionId()));
        if (cataInfos != null) {
            CataSimpleInfoDTO cataSimpleInfoDTO = cataInfos.get(0);
            learningLessonVO.setLatestSectionName(cataSimpleInfoDTO.getName());
            learningLessonVO.setLatestSectionIndex(cataSimpleInfoDTO.getCIndex());
        }
        return learningLessonVO;
    }

    @Override
    public void deleteUserLesson(OrderBasicDTO orderBasicDTO) {

        QueryWrapper<LearningLesson> wrapper = new QueryWrapper<>();
        wrapper.eq("user_id", orderBasicDTO.getUserId())
                .in("course_id", orderBasicDTO.getCourseIds());
        baseMapper.delete(wrapper);

    }

    @Override
    public Long isLessonValid(Long courseId) {
        Long userId = UserContext.getUser();
        List<LearningLesson> lessons = lambdaQuery()
                .eq(LearningLesson::getUserId, userId)
                .eq(LearningLesson::getCourseId, courseId).list();
        if (CollUtils.isEmpty(lessons)) {
            return null;
        }
        for (LearningLesson lesson : lessons) {
            //过期日期在
            if (LocalDateTime.now().isAfter(lesson.getExpireTime()) || lesson.getStatus().equals(LessonStatus.EXPIRED.getValue())) {
                return null;
            }
        }
        return lessons.get(0).getId();
    }

    @Override
    public LearningLessonVO getUserLessonStatus(Long courseId) {
        Long userId = UserContext.getUser();
        List<LearningLesson> list = lambdaQuery()
                .eq(LearningLesson::getUserId, userId)
                .eq(LearningLesson::getCourseId, courseId).list();
        if (CollUtils.isEmpty(list)) {
            return null;
        }
        LearningLesson learningLesson = list.get(0);
        LearningLessonVO learningLessonVO = BeanUtils.copyBean(learningLesson, LearningLessonVO.class);
        return learningLessonVO;
    }

    //统计课程学习人数
    @Override
    public Integer countLearningNum(Long courseId) {
        return lambdaQuery().eq(LearningLesson::getCourseId, courseId).count();
    }

    @Override
    public LearningLesson getLessonByUserAndCID(Long userId, Long courseId) {
        return getOne(buildUserIdAndCourseIdWrapper(userId, courseId));
    }

    @Override
    public void savePlans(LearningPlanDTO learningPlanDTO) {
        Long userId = UserContext.getUser();
        LearningLesson lesson = getOne(buildUserIdAndCourseIdWrapper(userId, learningPlanDTO.getCourseId()));
        //健壮性判断
        AssertUtils.isNotNull(lesson, "课程信息不存在！");
//创建修改对象
        LearningLesson l = new LearningLesson();
        l.setId(lesson.getId());
        l.setWeekFreq(learningPlanDTO.getFreq());
        if (lesson.getPlanStatus() == PlanStatus.NO_PLAN) {
            l.setPlanStatus(PlanStatus.PLAN_RUNNING);
        }
        updateById(l);
    }

    @Override
    public LearningPlanPageVO pagePlans(PageQuery pageQuery) {
        LearningPlanPageVO result = new LearningPlanPageVO();
        //1.获取当前用户
        Long userId = UserContext.getUser();
        //2.获取本周起始时间
        LocalDate now = LocalDate.now();
        LocalDateTime weekBeginTime = DateUtils.getWeekBeginTime(now);
        LocalDateTime weekEndTime = DateUtils.getWeekEndTime(now);
        //3.查询总统计数据
        //3.1本周已学完小节数量
        Integer weekFinishTotal = learningRecordMapper.selectCount(new LambdaQueryWrapper<LearningRecord>()
                .eq(LearningRecord::getUserId, userId)
                .eq(LearningRecord::getFinished, true)
                .gt(LearningRecord::getFinishTime, weekBeginTime)
                .lt(LearningRecord::getFinishTime, weekEndTime)
        );
        //3.2本周计划学习小节数量
        Integer WeekTotal = baseMapper.planWeekTotal(userId);
        result.setWeekFinished(weekFinishTotal);
        result.setWeekTotalPlan(WeekTotal);
        //TODO 3.3 本周获得的积分
        //4.查询分页数据
        //4.1分页查询课表信息以及学习计划信息
        Page<LearningLesson> page = lambdaQuery()
                .eq(LearningLesson::getUserId, userId)
                .eq(LearningLesson::getPlanStatus, PlanStatus.PLAN_RUNNING)
                .in(LearningLesson::getStatus, LessonStatus.LEARNING, LessonStatus.NOT_BEGIN)
                .page(pageQuery.toMpPage("latest_learn_time", false));
        List<LearningLesson> records = page.getRecords();
        if (CollUtils.isEmpty(records)) {
            return result.pageInfo(0L, 0L, null);
        }

        //4.2查询课表对应的课程信息
        Map<Long, CourseSimpleInfoDTO> courseSimpleInfo = getCourseSimpleInfo(records);
        //4.3统计每一个课程本周已学习的小节数
        List<IdAndNumDTO> list = learningRecordMapper.countLearnedSections(userId, weekBeginTime, weekEndTime);
        Map<Long, Integer> countMap = IdAndNumDTO.toMap(list);
        //4.4组装vo
        List<LearningPlanVO> voList = new ArrayList<>(records.size());
        for (LearningLesson lesson : records) {
            LearningPlanVO learningPlanVO = BeanUtils.copyBean(lesson, LearningPlanVO.class);
            CourseSimpleInfoDTO cInfo = courseSimpleInfo.get(lesson.getCourseId());
            if (cInfo != null) {
                learningPlanVO.setCourseName(cInfo.getName());
                learningPlanVO.setSections(cInfo.getSectionNum());
            }
            learningPlanVO.setWeekLearnedSections(countMap.getOrDefault(lesson.getId(), 0));
            voList.add(learningPlanVO);
        }
        return result.pageInfo(page.getTotal(), page.getSize(), voList);
    }


    //获取课程详细信息，封装为map集合
    private Map<Long, CourseSimpleInfoDTO> getCourseSimpleInfo(List<LearningLesson> records) {
        Set<Long> ids = records.stream().map(LearningLesson::getCourseId).collect(Collectors.toSet());
        //获取课程信息
        List<CourseSimpleInfoDTO> simpleInfoList = courseClient.getSimpleInfoList(ids);
        if (CollUtils.isEmpty(simpleInfoList)) {
            // 课程不存在，无法添加
            throw new BadRequestException("课程不存在");
        }
        //将查询到的数据封装为map集合，key为课程id,值为本身
        return simpleInfoList.stream()
                .collect(Collectors.toMap(CourseSimpleInfoDTO::getId, c -> c));
    }

    private LambdaQueryWrapper<LearningLesson> buildUserIdAndCourseIdWrapper(Long userId, Long courseId) {
        LambdaQueryWrapper<LearningLesson> queryWrapper = new QueryWrapper<LearningLesson>()
                .lambda()
                .eq(LearningLesson::getUserId, userId)
                .eq(LearningLesson::getCourseId, courseId);
        return queryWrapper;
    }
}
