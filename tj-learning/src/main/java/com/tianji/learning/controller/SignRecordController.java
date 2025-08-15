package com.tianji.learning.controller;


import com.tianji.learning.domain.vo.SignResultVO;
import com.tianji.learning.service.ISignRecordService;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;

import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * <p>
 * 签到记录表 前端控制器
 * </p>
 *
 * @author author
 * @since 2025-03-22
 */
@RestController
@RequestMapping("/sign-records")
@Api(tags = "签到相关接口")
@RequiredArgsConstructor
public class SignRecordController {
    private final ISignRecordService signRecordService;

    @PostMapping
    @ApiOperation("签到功能接口")
    public SignResultVO addSignRecords() {
        return signRecordService.addSignRecords();
    }

    @GetMapping
    @ApiOperation("查询签到记录")
    public List<Long> getSignDayNum() {
        return signRecordService.getSignDayNum();
    }
}
