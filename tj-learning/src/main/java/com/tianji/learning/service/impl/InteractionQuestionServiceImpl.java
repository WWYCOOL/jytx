package com.tianji.learning.service.impl;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.tianji.api.cache.CategoryCache;
import com.tianji.api.client.course.CatalogueClient;
import com.tianji.api.client.course.CourseClient;
import com.tianji.api.client.search.SearchClient;
import com.tianji.api.client.user.UserClient;
import com.tianji.api.dto.course.CataSimpleInfoDTO;
import com.tianji.api.dto.course.CourseFullInfoDTO;
import com.tianji.api.dto.course.CourseSimpleInfoDTO;
import com.tianji.api.dto.user.UserDTO;
import com.tianji.common.domain.dto.PageDTO;
import com.tianji.common.exceptions.BadRequestException;
import com.tianji.common.utils.BeanUtils;
import com.tianji.common.utils.CollUtils;
import com.tianji.common.utils.StringUtils;
import com.tianji.common.utils.UserContext;
import com.tianji.learning.domain.dto.QuestionFormDTO;
import com.tianji.learning.domain.po.InteractionQuestion;
import com.tianji.learning.domain.po.InteractionReply;
import com.tianji.learning.domain.query.QuestionAdminPageQuery;
import com.tianji.learning.domain.query.QuestionPageQuery;
import com.tianji.learning.domain.vo.QuestionAdminVO;
import com.tianji.learning.domain.vo.QuestionVO;
import com.tianji.learning.mapper.InteractionQuestionMapper;
import com.tianji.learning.service.IInteractionQuestionService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.tianji.learning.service.IInteractionReplyService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

/**
 * <p>
 * 互动提问的问题表 服务实现类
 * </p>
 *
 * @author author
 * @since 2025-03-15
 */
@Service
@RequiredArgsConstructor
public class InteractionQuestionServiceImpl extends ServiceImpl<InteractionQuestionMapper, InteractionQuestion> implements IInteractionQuestionService {
    private final UserClient userClient;
    private final IInteractionReplyService replyService;
    private final SearchClient searchClient;
    private final CourseClient courseClient;
    private final CatalogueClient catalogueClient;
    private final CategoryCache categoryCache;

    @Override
    public void saveQuestion(QuestionFormDTO questionFormDTO) {
        Long userId = UserContext.getUser();
        InteractionQuestion interactionQuestion = BeanUtils.copyBean(questionFormDTO, InteractionQuestion.class);
        interactionQuestion.setUserId(userId);
        save(interactionQuestion);
    }

    @Override
    public void updateQuestion(Long id, QuestionFormDTO questionFormDTO) {
        lambdaUpdate()
                .set(InteractionQuestion::getDescription, questionFormDTO.getDescription())
                .set(InteractionQuestion::getTitle, questionFormDTO.getTitle())
                .set(InteractionQuestion::getAnonymity, questionFormDTO.getAnonymity())
                .eq(InteractionQuestion::getId, id)
                .update();
    }

    @Override
    public PageDTO<QuestionVO> queryQuestionPage(QuestionPageQuery query) {
        // 1.参数校验，课程id和小节id不能都为空
        Long courseId = query.getCourseId();
        Long sectionId = query.getSectionId();
        if (courseId == null && sectionId == null) {
            throw new BadRequestException("课程id和小节id不能都为空");
        }
        // 2.分页查询
        Page<InteractionQuestion> page = lambdaQuery()
                .select(InteractionQuestion.class, info -> !info.getProperty().equals("description"))
                .eq(query.getOnlyMine(), InteractionQuestion::getUserId, UserContext.getUser())
                .eq(courseId != null, InteractionQuestion::getCourseId, courseId)
                .eq(sectionId != null, InteractionQuestion::getSectionId, sectionId)
                .eq(InteractionQuestion::getHidden, false)
                .page(query.toMpPageDefaultSortByCreateTimeDesc());
        List<InteractionQuestion> records = page.getRecords();
        if (CollUtils.isEmpty(records)) {
            return PageDTO.empty(page);
        }
        // 3.根据id查询提问者和最近一次回答的信息
        HashSet<Long> userIds = new HashSet<>();
        HashSet<Long> answerIds = new HashSet<>();
        // 3.1.得到问题当中的提问者id和最近一次回答的id
        for (InteractionQuestion record : records) {
            if (record.getAnonymity().equals(false)) {
                userIds.add(record.getUserId());
            }
            answerIds.add(record.getLatestAnswerId());
        }
        // 3.2.根据id查询最近一次回答
        answerIds.remove(null);
        Map<Long, InteractionReply> replyMap = new HashMap<>();
        if (CollUtils.isNotEmpty(answerIds)) {
            List<InteractionReply> replyList = replyService.listByIds(answerIds);
            for (InteractionReply reply : replyList) {
                replyMap.put(reply.getId(), reply);
                //如果回答没有匿名，将回答者id加入userid
                if (reply.getAnonymity().equals(false)) {
                    userIds.add(reply.getUserId());
                }
            }
        }
        // 3.3.根据id查询用户信息（提问者）
        userIds.remove(null);
        Map<Long, UserDTO> userMap = new HashMap<>();
        if (CollUtils.isNotEmpty(userIds)) {
            List<UserDTO> userList = userClient.queryUserByIds(userIds);
            userMap = userList.stream().collect(Collectors.toMap(UserDTO::getId, user -> user));
        }
        // 4.封装VO
        ArrayList<QuestionVO> questionVOS = new ArrayList<>();
        // 4.1.将PO转为VO
        for (InteractionQuestion record : records) {
            QuestionVO vo = BeanUtils.copyProperties(record, QuestionVO.class);
            // 4.2.封装提问者信息
            if (record.getAnonymity().equals(false)) {
                UserDTO user = userMap.get(record.getUserId());
                if (user != null) {
                    vo.setUserName(user.getUsername());
                    vo.setUserIcon(user.getIcon());
                }
            }
            // 4.3.封装最近一次回答的信息
            InteractionReply reply = replyMap.get(record.getLatestAnswerId());
            if (reply != null) {
                vo.setLatestReplyContent(reply.getContent());
                if (reply.getAnonymity().equals(false)) {
                    UserDTO user = userMap.get(reply.getUserId());
                    vo.setLatestReplyUser(user.getName());
                }
            }
            questionVOS.add(vo);
        }
        return PageDTO.of(page, questionVOS);
    }

    @Override
    public QuestionVO getQuestion(Long id) {
        InteractionQuestion question = getById(id);
        //判断课程状态
        if (question == null || question.getHidden().equals(true)) {
            return null;
        }
        //查询提问者信息
        UserDTO questionUser = null;
        if (!question.getAnonymity()) {
            questionUser = userClient.queryUserById(question.getUserId());
        }
        //封装vo
        QuestionVO vo = BeanUtils.copyBean(question, QuestionVO.class);
        if (questionUser != null) {
            vo.setUserName(questionUser.getUsername());
            vo.setUserIcon(questionUser.getIcon());
        }
        return vo;
    }

    @Override
    public PageDTO<QuestionAdminVO> queryQuestionPageAdmin(QuestionAdminPageQuery query) {
        // 1.处理课程名称，得到课程id
        List<Long> courseIds = null;
        if (StringUtils.isNotBlank(query.getCourseName())) {
            courseIds = searchClient.queryCoursesIdByName(query.getCourseName());
            if (CollUtils.isEmpty(courseIds)) {
                return PageDTO.empty(0L, 0L);
            }
        }
        //2.分页查询
        Integer status = query.getStatus();
        LocalDateTime beginTime = query.getBeginTime();
        LocalDateTime endTime = query.getEndTime();
        Page<InteractionQuestion> page = lambdaQuery()
                .in(courseIds != null, InteractionQuestion::getCourseId, courseIds)
                .eq(status != null, InteractionQuestion::getStatus, status)
                .gt(beginTime != null, InteractionQuestion::getCreateTime, beginTime)
                .lt(endTime != null, InteractionQuestion::getCreateTime, endTime)
                .page(query.toMpPageDefaultSortByCreateTimeDesc());
        List<InteractionQuestion> records = page.getRecords();
        //3.准备vo数据，用户数据，课程数据，章节数据，分类数据
        Set<Long> userIds = new HashSet<>();
        Set<Long> cIds = new HashSet<>();
        Set<Long> cateIds = new HashSet<>();
        // 3.1.获取各种数据的id集合
        for (InteractionQuestion q : records) {
            userIds.add(q.getUserId());
            cIds.add(q.getCourseId());
            cateIds.add(q.getChapterId());
            cateIds.add(q.getSectionId());
        }
        Map<Long, UserDTO> userInfo = new HashMap<>();
        //课程信息包含分类信息
        Map<Long, CourseSimpleInfoDTO> courseInfo = new HashMap<>();
        //章节信息
        Map<Long, String> CateInfo = new HashMap<>();
//将用户数据封装为map
        List<UserDTO> userDTOS = userClient.queryUserByIds(userIds);
        if (CollUtils.isNotEmpty(userDTOS)) {
            userInfo = userDTOS.stream().collect(Collectors.toMap(UserDTO::getId, user -> user));
        }
//将课程数据封装为map
        List<CourseSimpleInfoDTO> simpleInfoList = courseClient.getSimpleInfoList(cIds);
        if (CollUtils.isNotEmpty(simpleInfoList)) {
            courseInfo = simpleInfoList.stream().collect(Collectors.toMap(CourseSimpleInfoDTO::getId, course -> course));
        }
//将章节数据封装为map
        List<CataSimpleInfoDTO> catalogue = catalogueClient.batchQueryCatalogue(cateIds);
        if (CollUtils.isNotEmpty(catalogue)) {
            CateInfo = catalogue.stream().collect(Collectors.toMap(CataSimpleInfoDTO::getId, CataSimpleInfoDTO::getName));
        }
        //4.封装vo
        ArrayList<QuestionAdminVO> vo = new ArrayList<>();
        for (InteractionQuestion record : records) {
            Integer replyNum = replyService.lambdaQuery().eq(InteractionReply::getQuestionId, record.getId()).count();

            QuestionAdminVO questionAdminVO = BeanUtils.copyBean(record, QuestionAdminVO.class);
            //4.1用户信息
            UserDTO user = userInfo.get(record.getUserId());
            if (user != null) {
                questionAdminVO.setUserName(user.getUsername());
            }
            //4.2课程信息和分类信息
            CourseSimpleInfoDTO course = courseInfo.get(record.getCourseId());
            if (course != null) {
                questionAdminVO.setCourseName(course.getName());
                questionAdminVO.setCategoryName(categoryCache.getCategoryNames(course.getCategoryIds()));
            }
            // 4.3章节信息
            questionAdminVO.setChapterName(CateInfo.getOrDefault(record.getChapterId(), ""));
            questionAdminVO.setSectionName(CateInfo.getOrDefault(record.getSectionId(), ""));
            vo.add(questionAdminVO);
        }
        return PageDTO.of(page, vo);
    }

    @Override
    public void updateHidden(Long id, boolean hidden) {
        lambdaUpdate()
                .eq(InteractionQuestion::getId, id)
                .set(InteractionQuestion::getHidden, hidden)
                .update();
    }

    @Override
    public QuestionAdminVO getQuestionDetailInfoById(Long id) {
        //更新查看状态
        lambdaUpdate()
                .eq(InteractionQuestion::getId, id)
                .set(InteractionQuestion::getStatus, true).update();
        //1.获取问题数据
        InteractionQuestion question = getById(id);
        //2.准备vo数据，用户数据，课程数据，章节数据，分类数据，教师名称
        //2.1提问用户数据
        UserDTO userInfo = userClient.queryUserById(question.getUserId());
        //2.2课程数据
        CourseFullInfoDTO courseInfo = courseClient.getCourseInfoById(question.getCourseId(), true, true);
        //2.3章节数据
        Map<Long, String> CateInfo = new HashMap<>();
        List<CataSimpleInfoDTO> cataSimpleInfoDTOS = catalogueClient
                .batchQueryCatalogue(List.of(question.getSectionId(), question.getChapterId()));
        if (CollUtils.isNotEmpty(cataSimpleInfoDTOS)) {
            CateInfo = cataSimpleInfoDTOS.stream().collect(Collectors.toMap(CataSimpleInfoDTO::getId, CataSimpleInfoDTO::getName));
        }
        //2.4教师信息
        String teacherInfo = "";
        if (courseInfo != null && courseInfo.getTeacherIds() != null) {
            List<UserDTO> teachers = userClient.queryUserByIds(courseInfo.getTeacherIds());
            if (teachers != null) {
                teacherInfo = teachers.stream()
                        .map(UserDTO::getName)
                        .collect(Collectors.joining(","));
            }
        }

        //3.封装vo
        QuestionAdminVO vo = BeanUtils.copyBean(question, QuestionAdminVO.class);
        //3.1封装用户信息
        if (userInfo != null) {
            vo.setUserName(userInfo.getUsername());
            vo.setUserIcon(userInfo.getIcon());
            vo.setUserId(question.getUserId());
        }
        //3.2 封装课程信息
        vo.setCourseName(courseInfo.getName());
        vo.setCategoryName(categoryCache.getCategoryNames(courseInfo.getCategoryIds()));
        //3.3封装章节信息
        vo.setChapterName(CateInfo.getOrDefault(question.getChapterId(), ""));
        vo.setSectionName(CateInfo.getOrDefault(question.getSectionId(), ""));
//3.4封装教师信息
        vo.setTeacherName(teacherInfo);
        return vo;
    }
}
