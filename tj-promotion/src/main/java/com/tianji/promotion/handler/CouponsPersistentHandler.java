package com.tianji.promotion.handler;

import com.tianji.common.utils.BeanUtils;
import com.tianji.promotion.domain.dto.CouponFormDTO;
import com.tianji.promotion.domain.dto.CouponIssueFormDTO;
import com.tianji.promotion.domain.po.Coupon;
import com.tianji.promotion.enums.CouponStatus;
import com.tianji.promotion.service.ICouponService;
import com.xxl.job.core.handler.annotation.XxlJob;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
@Slf4j
public class CouponsPersistentHandler {
    private final ICouponService couponService;

    //定时发放优惠券
    @XxlJob("issuingCoupons")
    public void issuingCoupons() {
        List<Coupon> coupons = couponService.lambdaQuery()
                .eq(Coupon::getStatus, CouponStatus.UN_ISSUE)
                .lt(Coupon::getIssueBeginTime, LocalDateTime.now()).list();

        List<Coupon> collect = coupons.stream()
                .peek(c -> c.setStatus(CouponStatus.ISSUING))
                .collect(Collectors.toList());
        couponService.updateBatchById(collect);
    }
//定时结束
    @XxlJob("finishedCoupons")
    public void finishedCoupons() {
        List<Coupon> coupons = couponService.lambdaQuery()
                .eq(Coupon::getStatus, CouponStatus.ISSUING)
                .lt(Coupon::getIssueEndTime, LocalDateTime.now()).list();
        List<Coupon> collect = coupons.stream()
                .peek(c -> c.setStatus(CouponStatus.FINISHED))
                .collect(Collectors.toList());
        couponService.updateBatchById(collect);
    }
}
