package com.tianji.learning.controller;


import com.tianji.common.domain.dto.PageDTO;
import com.tianji.learning.domain.dto.QuestionFormDTO;
import com.tianji.learning.domain.po.LearningLesson;
import com.tianji.learning.domain.query.QuestionPageQuery;
import com.tianji.learning.domain.vo.QuestionVO;
import com.tianji.learning.service.IInteractionQuestionService;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import javax.validation.Valid;

/**
 * <p>
 * 互动提问的问题表 前端控制器
 * </p>
 *
 * @author author
 * @since 2025-03-15
 */
@RestController
@RequestMapping("/questions")
@Api(tags = "提问相关接口")
@RequiredArgsConstructor
public class InteractionQuestionController {
    private final IInteractionQuestionService questionService;

    @ApiOperation("新增问题")
    @PostMapping
//    Valid验证实体内的信息
    public void addQuestion(@Valid @RequestBody QuestionFormDTO questionFormDTO) {
        questionService.saveQuestion(questionFormDTO);
    }

    @ApiOperation("修改问题")
    @PutMapping("{id}")
    public void updateQuestion(@PathVariable Long id, @RequestBody QuestionFormDTO questionFormDTO) {
        questionService.updateQuestion(id, questionFormDTO);
    }

    @ApiOperation("用户端分页查询问题")
    @GetMapping("/page")
    public PageDTO<QuestionVO> page(QuestionPageQuery query) {
        PageDTO<QuestionVO> page = questionService.queryQuestionPage(query);
        return page;
    }

    @ApiOperation("根据id查询问题详情")
    @GetMapping("/{id}")
    public QuestionVO getQuestion(@PathVariable Long id) {
        return questionService.getQuestion(id);
    }
}
