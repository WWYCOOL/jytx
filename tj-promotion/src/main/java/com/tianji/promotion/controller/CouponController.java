package com.tianji.promotion.controller;


import com.tianji.common.domain.dto.PageDTO;
import com.tianji.promotion.domain.dto.CouponFormDTO;
import com.tianji.promotion.domain.dto.CouponIssueFormDTO;
import com.tianji.promotion.domain.query.CouponQuery;
import com.tianji.promotion.domain.vo.CouponDetailVO;
import com.tianji.promotion.domain.vo.CouponPageVO;
import com.tianji.promotion.domain.vo.CouponVO;
import com.tianji.promotion.service.ICouponService;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import javax.validation.Valid;
import java.util.List;

/**
 * <p>
 * 优惠券的规则信息 前端控制器
 * </p>
 *
 * @author author
 * @since 2025-03-30
 */
@Api(tags = "优惠券相关接口")
@RestController
@RequestMapping("/coupons")
@RequiredArgsConstructor
public class CouponController {

    private final ICouponService couponService;

    @ApiOperation("新增优惠券接口")
    @PostMapping
    public void addCoupons(@RequestBody @Valid CouponFormDTO couponFormDTO) {
        couponService.addCoupons(couponFormDTO);
    }

    @ApiOperation("分页查询优惠券接口")
    @GetMapping("page")
    public PageDTO<CouponPageVO> page(CouponQuery query) {
        return couponService.getCouponPage(query);
    }

    @ApiOperation("优惠券发放接口")
    @PutMapping("/{id}/issue")
    public void issueCoupon(@PathVariable Long id, @RequestBody @Valid CouponIssueFormDTO couponIssueFormDTO) {
        couponService.issueCoupon(id, couponIssueFormDTO);
    }

    @ApiOperation("修改优惠券")
    @PutMapping("/{id}")
    public void updateCoupon(@PathVariable Long id, @RequestBody @Valid CouponFormDTO couponFormDTO) {
        couponService.updateCoupon(couponFormDTO);
    }

    @ApiOperation("删除优惠券")
    @DeleteMapping("/{id}")
    public void deleteCouponById(@PathVariable Long id) {
        couponService.deleteCoupon(id);
    }

    @ApiOperation("根据id查询优惠券")
    @GetMapping("/{id}")
    public CouponDetailVO getCouponById(@PathVariable Long id) {
        return couponService.getCouponById(id);
    }

    @ApiOperation("暂停发放")
    @PutMapping("/{id}/pause")
    public void pauseCoupon(@PathVariable Long id) {
        couponService.pauseCoupon(id);
    }

    @ApiOperation("查询发放中的优惠券")
    @GetMapping("list")
    public List<CouponVO> listCoupons() {
        return couponService.queryIssuingCoupon();
    }
}
