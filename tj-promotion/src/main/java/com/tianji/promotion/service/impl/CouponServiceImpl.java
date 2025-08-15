package com.tianji.promotion.service.impl;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.tianji.common.domain.dto.PageDTO;
import com.tianji.common.exceptions.BadRequestException;
import com.tianji.common.exceptions.BizIllegalException;
import com.tianji.common.utils.BeanUtils;
import com.tianji.common.utils.CollUtils;
import com.tianji.common.utils.DateUtils;
import com.tianji.common.utils.UserContext;
import com.tianji.promotion.constant.PromotionConstant;
import com.tianji.promotion.domain.dto.CouponFormDTO;
import com.tianji.promotion.domain.dto.CouponIssueFormDTO;
import com.tianji.promotion.domain.po.Coupon;
import com.tianji.promotion.domain.po.CouponScope;
import com.tianji.promotion.domain.po.UserCoupon;
import com.tianji.promotion.domain.query.CouponQuery;
import com.tianji.promotion.domain.vo.CouponDetailVO;
import com.tianji.promotion.domain.vo.CouponPageVO;
import com.tianji.promotion.domain.vo.CouponVO;
import com.tianji.promotion.enums.CouponStatus;
import com.tianji.promotion.enums.ObtainType;
import com.tianji.promotion.enums.UserCouponStatus;
import com.tianji.promotion.mapper.CouponMapper;
import com.tianji.promotion.service.ICouponService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.tianji.promotion.service.IExchangeCodeService;
import com.tianji.promotion.service.IUserCouponService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static com.tianji.promotion.enums.CouponStatus.ISSUING;
import static com.tianji.promotion.enums.CouponStatus.UN_ISSUE;

/**
 * <p>
 * 优惠券的规则信息 服务实现类
 * </p>
 *
 * @author author
 * @since 2025-03-30
 */
@Service
@RequiredArgsConstructor
public class CouponServiceImpl extends ServiceImpl<CouponMapper, Coupon> implements ICouponService {

    private final CouponScopeServiceImpl couponScopeService;
    private final IExchangeCodeService codeService;
    private final IUserCouponService userCouponService;
    private final StringRedisTemplate redisTemplate;

    @Override
    @Transactional
    public void addCoupons(CouponFormDTO couponFormDTO) {
        //1.保存优惠券信息
        Coupon coupon = BeanUtils.copyBean(couponFormDTO, Coupon.class);
        save(coupon);
        //判断优惠券的使用范围
        if (!couponFormDTO.getSpecific()) {
            return;
        }
        //2.保存适用范围
        List<Long> scopes = couponFormDTO.getScopes();
        if (CollUtils.isEmpty(scopes)) {
            throw new BadRequestException("限定范围不能为空");
        }
        //转换为CouponScope对象
        List<CouponScope> collect = scopes.stream().map(s -> new CouponScope()
                        .setBizId(s).setCouponId(coupon.getId()).setType(2))
                .collect(Collectors.toList());
        couponScopeService.saveBatch(collect);
    }

    @Override
    public PageDTO<CouponPageVO> getCouponPage(CouponQuery query) {
        //分页查询
        Page<Coupon> page = lambdaQuery()
                .eq(query.getType() != null, Coupon::getType, query.getType())
                .eq(query.getStatus() != null, Coupon::getStatus, query.getStatus())
                .eq(query.getName() != null, Coupon::getName, query.getName())
                .page(query.toMpPageDefaultSortByCreateTimeDesc());
        //组装vo数据
        List<Coupon> records = page.getRecords();
        List<CouponPageVO> couponPageVOS = BeanUtils.copyList(records, CouponPageVO.class);
        return new PageDTO<>(page.getTotal(), page.getPages(), couponPageVOS);
    }

    @Override
    public void issueCoupon(Long id, CouponIssueFormDTO couponIssueFormDTO) {
        //1查询优惠券信息
        Coupon coupon = getById(id);
        if (coupon == null) {
            throw new BadRequestException("优惠券不存在");
        }
        //2判断优惠券状态，是否是暂停或发放
        if (coupon.getStatus() != CouponStatus.DRAFT && coupon.getStatus() != CouponStatus.PAUSE) {
            throw new BizIllegalException("优惠券状态错误！");
        }
        //3判断当前发放优惠券的方式
        LocalDateTime issueBeginTime = couponIssueFormDTO.getIssueBeginTime();
        LocalDateTime now = LocalDateTime.now();
        boolean isBegin = issueBeginTime == null || !issueBeginTime.isAfter(now); //true:立即发放 false:定时发放
        //4更新优惠券信息
        Coupon c = BeanUtils.copyBean(couponIssueFormDTO, Coupon.class);
        if (isBegin) {
            c.setStatus(ISSUING);
            c.setIssueBeginTime(now);
        } else {
            c.setStatus(UN_ISSUE);
        }
        updateById(c);
        //5.缓存优惠券信息
        if (isBegin) {
            c.setTotalNum(coupon.getTotalNum());
            c.setUserLimit(coupon.getUserLimit());
            cacheCouponInfo(c);
        }
        // 6.判断是否需要生成兑换码，优惠券类型必须是兑换码，优惠券状态必须是待发放
        if (coupon.getObtainWay().equals(ObtainType.ISSUE) && coupon.getStatus().equals(CouponStatus.DRAFT)) {
            coupon.setIssueEndTime(c.getIssueEndTime());
            codeService.asyncGenerateCode(coupon);
        }

    }

    //将优惠券信息缓存到redis
    private void cacheCouponInfo(Coupon c) {
        HashMap<String, String> map = new HashMap<>();
        map.put("issueBeginTime", String.valueOf(DateUtils.toEpochMilli(c.getIssueBeginTime())));
        map.put("issueEndTime", String.valueOf(DateUtils.toEpochMilli(c.getIssueEndTime())));
        map.put("totalNum", String.valueOf(c.getTotalNum()));
        map.put("userLimit", String.valueOf(c.getUserLimit()));
        redisTemplate.opsForHash().putAll(PromotionConstant.PRS_COUPON_MAP_KEY + c.getId(), map);

    }

    @Override
    public void updateCoupon(CouponFormDTO couponFormDTO) {
        Coupon coupon = getById(couponFormDTO.getId());
        if (coupon == null) {
            throw new BadRequestException("优惠券不存在");
        }
        BeanUtils.copyProperties(couponFormDTO, coupon);
        if (coupon.getStatus() != CouponStatus.DRAFT) {
            throw new BadRequestException("优惠券状态不能修改");
        }
        updateById(coupon);
    }

    @Override
    public void deleteCoupon(Long id) {
        Coupon coupon = getById(id);
        if (coupon == null) {
            throw new BadRequestException("优惠券不存在");
        }
        if (coupon.getStatus() != CouponStatus.DRAFT) {
            throw new BadRequestException("优惠券不能删除");
        }
        removeById(id);
    }

    @Override
    public CouponDetailVO getCouponById(Long id) {
        Coupon coupon = getById(id);
        if (coupon == null) {
            throw new BadRequestException("优惠券不存在");
        }
        return BeanUtils.copyBean(coupon, CouponDetailVO.class);

    }

    @Override
    public void pauseCoupon(Long id) {
        Coupon coupon = getById(id);
        if (coupon == null) {
            throw new BadRequestException("优惠券不存在");
        }
        if (coupon.getStatus() != CouponStatus.ISSUING) {
            throw new BadRequestException("不可暂停发放");
        }
        coupon.setStatus(CouponStatus.PAUSE);
        updateById(coupon);
        redisTemplate.delete(PromotionConstant.PRS_COUPON_MAP_KEY);
    }

    @Override
    public List<CouponVO> queryIssuingCoupon() {
        //1.查询发放中的优惠券
        List<Coupon> coupons = lambdaQuery().eq(Coupon::getStatus, ISSUING)
                .eq(Coupon::getObtainWay, ObtainType.PUBLIC).list();
        if (CollUtils.isEmpty(coupons)) {
            return CollUtils.emptyList();
        }
        //2.统计当前用户已经领取的优惠券信息
        List<Long> couponIds = coupons.stream().map(Coupon::getId).collect(Collectors.toList());
        //2.1查询当前用户已经领取的优惠券数据
        List<UserCoupon> UserCoupons = userCouponService.lambdaQuery()
                .eq(UserCoupon::getUserId, UserContext.getUser())
                .in(UserCoupon::getCouponId, couponIds).list();
        //2.2统计当前用户对优惠券已经领取的数量
        Map<Long, Long> issCoupon = UserCoupons.stream()
                .collect(Collectors.groupingBy(UserCoupon::getCouponId, Collectors.counting()));
        //2.3统计当前用户对优惠券已经领取未使用的数量
        Map<Long, Long> unisCoupon = UserCoupons.stream()
                .filter(uc -> uc.getStatus() == UserCouponStatus.UNUSED)
                .collect(Collectors.groupingBy(UserCoupon::getCouponId, Collectors.counting()));
        //3.封装vo
        List<CouponVO> voList = new ArrayList<>();
        for (Coupon coupon : coupons) {
            //3.1属性拷贝
            CouponVO couponVO = BeanUtils.copyBean(coupon, CouponVO.class);
            //3.2是否可以领取：已经被领取的数量<优惠券的总数量&&当前用户领取的数量<每人限领的数量
            couponVO.setAvailable(coupon.getIssueNum() < coupon.getTotalNum()
                    && issCoupon.getOrDefault(coupon.getId(), 0L) < coupon.getUserLimit());
            //3.3是否可以使用，当前用户已经领取并且未使用优惠券数量>0
            couponVO.setReceived(unisCoupon.getOrDefault(coupon.getId(), 0L) > 0);
            voList.add(couponVO);
        }
        return voList;
    }
}
