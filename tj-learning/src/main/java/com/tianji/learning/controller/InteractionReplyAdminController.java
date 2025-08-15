package com.tianji.learning.controller;


import com.tianji.common.domain.dto.PageDTO;
import com.tianji.learning.domain.dto.ReplyDTO;
import com.tianji.learning.domain.query.ReplyPageQuery;
import com.tianji.learning.domain.vo.ReplyVO;
import com.tianji.learning.service.IInteractionReplyService;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import lombok.RequiredArgsConstructor;
import org.springframework.data.repository.query.Param;
import org.springframework.web.bind.annotation.*;

/**
 * <p>
 * 互动问题的回答或评论 前端控制器
 * </p>
 *
 * @author author
 * @since 2025-03-15
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/admin/replies")
@Api(tags = "管理端评论相关接口")
public class InteractionReplyAdminController {
    private final IInteractionReplyService iInteractionReplyService;

    @ApiOperation("管理端分页查询回答或评论列表")
    @GetMapping("page")
    public PageDTO<ReplyVO> page(ReplyPageQuery query) {
        return iInteractionReplyService.ReplyAdminPageQuery(query);
    }

    @ApiOperation("管理端显示或隐藏评论")
    @PutMapping("{id}/hidden/{hidden}")
    public void updateHidden(@PathVariable("id") Long id,
                             @PathVariable("hidden") Boolean hidden) {
        iInteractionReplyService.updateHidden(id,hidden);
    }
}
