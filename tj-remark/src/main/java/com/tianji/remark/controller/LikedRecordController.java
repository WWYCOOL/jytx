package com.tianji.remark.controller;


import com.tianji.remark.domain.dto.LikeRecordFormDTO;
import com.tianji.remark.domain.po.LikedRecord;
import com.tianji.remark.service.ILikedRecordService;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Set;

/**
 * <p>
 * 点赞记录表 前端控制器
 * </p>
 *
 * @author author
 * @since 2025-03-18
 */
@RestController
@RequestMapping("/likes")
@Api(tags = "点赞相关接口")
@RequiredArgsConstructor
public class LikedRecordController {
    private final ILikedRecordService likedRecordService;

    @ApiOperation("点赞或取消点赞")
    @PostMapping
    public void like(@RequestBody LikeRecordFormDTO likeRecordFormDTO) {
        likedRecordService.addOrReLike(likeRecordFormDTO);
    }

    @ApiOperation("批量查询点赞状态")
    @GetMapping("list")
    public Set<Long> isBizLiked(@RequestParam List<Long> bizIds) {
        return likedRecordService.isBizLiked(bizIds);
    }
}
