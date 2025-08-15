package com.tianji.learning.controller;


import com.tianji.api.dto.trade.OrderBasicDTO;
import com.tianji.common.domain.R;
import com.tianji.common.domain.dto.PageDTO;
import com.tianji.common.domain.query.PageQuery;
import com.tianji.common.utils.CollUtils;
import com.tianji.common.utils.UserContext;
import com.tianji.learning.domain.dto.LearningPlanDTO;
import com.tianji.learning.domain.vo.LearningLessonVO;
import com.tianji.learning.domain.vo.LearningPlanPageVO;
import com.tianji.learning.service.ILearningLessonService;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.ibatis.annotations.Delete;
import org.springframework.web.bind.annotation.*;

/**
 * <p>
 * 学生课程表 前端控制器
 * </p>
 *
 * @author author
 * @since 2025-03-06
 */
@Slf4j
@RestController
@RequestMapping("/lessons")
@RequiredArgsConstructor
@Api(tags = "课程相关接口")
public class LearningLessonController {
    private final ILearningLessonService learningLessonService;

    @GetMapping("page")
    @ApiOperation("查询我的课表，排序字段 latest_learn_time:学习时间排序，create_time:购买时间排序")
    public PageDTO<LearningLessonVO> page(PageQuery pageQuery) {
        return learningLessonService.pageLesson(pageQuery);
    }

    @GetMapping("now")
    @ApiOperation("查询正在学习的课程")
    public R<LearningLessonVO> learningNow() {
        LearningLessonVO r = learningLessonService.getLearningNow();
        return R.ok(r);
    }

    @DeleteMapping("{courseId}")
    @ApiOperation("删除课程")
    public void delete(@PathVariable Long courseId) {
        Long userId = UserContext.getUser();
        OrderBasicDTO build = OrderBasicDTO.builder().userId(userId).courseIds(CollUtils.singletonList(courseId)).build();
        learningLessonService.deleteUserLesson(build);
    }

    @GetMapping("{courseId}/valid")
    @ApiOperation("检查课程是否有效")
    public Long isLessonValid(@PathVariable Long courseId) {
        return learningLessonService.isLessonValid(courseId);
    }

    @GetMapping("{courseId}")
    @ApiOperation("查询用户课表中指定课程状态")
    public R<LearningLessonVO> getUserLessonStatus(@PathVariable Long courseId) {
        return R.ok(learningLessonService.getUserLessonStatus(courseId));
    }

    @GetMapping("/lessons/{courseId}/count")
    @ApiOperation("统计课程的学习人数")
    public Integer countLearningLessonByCourse(@PathVariable("courseId") Long courseId) {
        return learningLessonService.countLearningNum(courseId);
    }

    @PostMapping("/plans")
    @ApiOperation("创建学习计划")
    public void savePlans(@RequestBody LearningPlanDTO learningPlanDTO) {
        learningLessonService.savePlans(learningPlanDTO);
    }

    @GetMapping("/plans")
    @ApiOperation("查询学习计划进度")
    public LearningPlanPageVO pagePlans(PageQuery pageQuery) {
        return learningLessonService.pagePlans(pageQuery);
    }
}
