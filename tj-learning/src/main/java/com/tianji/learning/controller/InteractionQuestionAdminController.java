package com.tianji.learning.controller;


import com.tianji.common.domain.dto.PageDTO;
import com.tianji.learning.domain.query.QuestionAdminPageQuery;
import com.tianji.learning.domain.vo.QuestionAdminVO;
import com.tianji.learning.service.IInteractionQuestionService;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

/**
 * <p>
 * 互动提问的问题表 前端控制器
 * </p>
 *
 * @author author
 * @since 2025-03-15
 */
@RestController
@RequestMapping("/admin/questions")
@Api(tags = "提问相关接口")
@RequiredArgsConstructor
public class InteractionQuestionAdminController {
    private final IInteractionQuestionService questionService;

    @ApiOperation("管理端分页查询问题")
    @GetMapping("/page")
    public PageDTO<QuestionAdminVO> page(QuestionAdminPageQuery query) {
        PageDTO<QuestionAdminVO> page = questionService.queryQuestionPageAdmin(query);
        return page;
    }

    @ApiOperation("管理端根据id查询问题详情")
    @GetMapping("{id}")
    public QuestionAdminVO getQuestionDetailInfoById(@PathVariable Long id) {
        return questionService.getQuestionDetailInfoById(id);
    }

    @ApiOperation("管理端隐藏或显示问题")
    @PutMapping("{id}/hidden/{hidden}")
    public void updateHidden(@PathVariable Long id, @PathVariable boolean hidden) {
        questionService.updateHidden(id, hidden);
    }

}
