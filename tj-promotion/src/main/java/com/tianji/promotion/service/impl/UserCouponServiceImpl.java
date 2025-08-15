package com.tianji.promotion.service.impl;

import cn.hutool.core.bean.copier.CopyOptions;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.tianji.common.autoconfigure.mq.RabbitMqHelper;
import com.tianji.common.autoconfigure.redisson.annotations.Lock;
import com.tianji.common.autoconfigure.redisson.enums.LockStrategy;
import com.tianji.common.constants.MqConstants;
import com.tianji.common.domain.dto.PageDTO;
import com.tianji.common.exceptions.BadRequestException;
import com.tianji.common.exceptions.BizIllegalException;
import com.tianji.common.utils.BeanUtils;
import com.tianji.common.utils.CollUtils;
import com.tianji.common.utils.UserContext;
import com.tianji.promotion.constant.PromotionConstant;
import com.tianji.promotion.domain.dto.UserCouponDTO;
import com.tianji.promotion.domain.po.Coupon;
import com.tianji.promotion.domain.po.ExchangeCode;
import com.tianji.promotion.domain.po.UserCoupon;
import com.tianji.promotion.domain.query.UserCouponQuery;
import com.tianji.promotion.domain.vo.UserCouponVO;
import com.tianji.promotion.enums.ExchangeCodeStatus;
import com.tianji.promotion.enums.UserCouponStatus;
import com.tianji.promotion.mapper.CouponMapper;
import com.tianji.promotion.mapper.UserCouponMapper;
import com.tianji.promotion.service.IExchangeCodeService;
import com.tianji.promotion.service.IUserCouponService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.tianji.promotion.utils.CodeUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.aop.framework.AopContext;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

/**
 * <p>
 * 用户领取优惠券的记录，是真正使用的优惠券信息 服务实现类
 * </p>
 *
 * @author author
 * @since 2025-04-02
 */
@Service
@RequiredArgsConstructor
public class UserCouponServiceImpl extends ServiceImpl<UserCouponMapper, UserCoupon> implements IUserCouponService {
    private final CouponMapper couponMapper;
//    private  CouponMapper couponMapper;
    private final IExchangeCodeService codeService;
    private final StringRedisTemplate redisTemplate;
    private final RabbitMqHelper mqHelper;
    @Lock(name = "lock:coupon:#{couponId}")
    @Override
    public void receiveCoupon(Long couponId) {
        // 1.查询优惠券
//        Coupon coupon = couponMapper.selectById(couponId);
        Coupon coupon = queryCouponByCache(couponId);
        if (coupon == null) {
            throw new BadRequestException("当前优惠券不存在");
        }
        // 2.校验发放时间
        LocalDateTime now = LocalDateTime.now();
        if (now.isBefore(coupon.getIssueBeginTime()) || now.isAfter(coupon.getIssueEndTime())) {
            throw new BadRequestException("不在发放时间");
        }
        // 3.校验库存
        if (coupon.getTotalNum() < 0) {
            throw new BadRequestException("优惠券数量不足");
        }
        //检查并保存优惠券
        Long userId = UserContext.getUser();
        String key = PromotionConstant.USER_PRS_COUPON_MAP_KEY + couponId;
        //获取用户已经领取的优惠券（增加当前value并返回增加后的value）
        Long count = redisTemplate.opsForHash().increment(key, userId.toString(), 1);
        if (count > coupon.getUserLimit()) {
            throw new BadRequestException("每个用户限制领取" + coupon.getUserLimit());
        }
//        扣减优惠券库存
        redisTemplate.opsForHash()
                .increment(PromotionConstant.PRS_COUPON_MAP_KEY + couponId,
                        "totalNum", -1);
        UserCouponDTO userCouponDTO = UserCouponDTO.of(userId, couponId, null);
        //发送mq消息创建用户券
        mqHelper.send(MqConstants.Exchange.PROMOTION_EXCHANGE, MqConstants.Key.COUPON_RECEIVE, userCouponDTO);
        //校验并生成优惠券
//        IUserCouponService userCouponService = (IUserCouponService) AopContext.currentProxy();
//        userCouponService.issAndCheckUserCoupon(userId, coupon);
    }

    //缓存中查询优惠券信息
    private Coupon queryCouponByCache(Long couponId) {
        //组装key
        String key = PromotionConstant.PRS_COUPON_MAP_KEY + couponId;
        //获取缓存中的优惠券信息
        Map<Object, Object> entries = redisTemplate.opsForHash().entries(key);
        if (entries.isEmpty()) {
            return null;
        }
        return BeanUtils.mapToBean(entries, Coupon.class, false, CopyOptions.create());
    }

    //校验并保存用户优惠券
    @Transactional
    @Override
    public void issAndCheckUserCoupon(UserCouponDTO userCouponDTO) {
        //查询当前优惠券
        Coupon coupon = couponMapper.selectById(userCouponDTO.getCouponId());
        if (coupon == null) {
            throw new BizIllegalException("当前优惠券不存在");
        }
        // 5.更新优惠券的已经发放的数量 + 1
        //乐观锁
        int r = couponMapper.incrIssueNum(coupon.getId());
        if (r == 0) {
            throw new BizIllegalException("库存不足");
        }
        // 6.新增一个用户券
        saveUserCoupon(coupon, userCouponDTO.getUserId());
        if (userCouponDTO.getSerialNum() != null) {
            codeService.lambdaUpdate()
                    .eq(ExchangeCode::getExchangeTargetId, userCouponDTO.getCouponId())
                    .eq(ExchangeCode::getId, userCouponDTO.getSerialNum())
                    .set(ExchangeCode::getUserId, userCouponDTO.getUserId())
                    .set(ExchangeCode::getStatus, ExchangeCodeStatus.USED)
                    .update();
        }
    }


    //将领取兑换码优惠券加锁
    @Transactional
    @Lock(name = "lock:coupon:#{code}")
    @Override
    public void exchangeCoupon(String code) {
        //1.校验并解析兑换码
        long serialNum = CodeUtil.parseCode(code);
        //2.校验是否已经兑换 SETBIT KEY INDEX VALUE
        boolean exchanged = codeService.updateExchangeMark(serialNum, true);
        if (exchanged) {
            throw new BizIllegalException("兑换码已经兑换过了");
        }
        try {
            // 3.查询兑换码对应的优惠券id
            Long couponId = codeService.exchangeTargetId(serialNum);
            Coupon coupon = queryCouponByCache(couponId);
            if (couponId == null) {
                throw new BizIllegalException("兑换码不存在！");
            }
            // 4.是否过期
            LocalDateTime now = LocalDateTime.now();
            if (now.isAfter(coupon.getIssueEndTime()) || now.isBefore(coupon.getIssueBeginTime())) {
                throw new BizIllegalException("优惠券活动未开始或已经结束");
            }
            // 5.校验每人限领数量
            Long userId = UserContext.getUser();
            // 5.1.查询领取数量
            String key = PromotionConstant.USER_PRS_COUPON_MAP_KEY + couponId;
            Long count = redisTemplate.opsForHash().increment(key, userId.toString(), 1);
            // 5.2.校验限领数量
            if (count > coupon.getUserLimit()) {
                throw new BadRequestException("超出领取数量");
            }
            // 6.发送MQ消息通知
            UserCouponDTO uc = new UserCouponDTO();
            uc.setUserId(userId);
            uc.setCouponId(couponId);
            uc.setSerialNum(serialNum);
            mqHelper.send(MqConstants.Exchange.PROMOTION_EXCHANGE, MqConstants.Key.COUPON_RECEIVE, uc);
            //扣减优惠券库存
            redisTemplate.opsForHash()
                    .increment(PromotionConstant.PRS_COUPON_MAP_KEY + couponId,
                            "totalNum", -1);
        } catch (Exception e) {
            //如果兑换失败，修改回旧的兑换码状态
            codeService.updateExchangeMark(serialNum, false);
            throw e;
        }

    }

    @Override
    public PageDTO<UserCouponVO> getUserCouponPage(UserCouponQuery userCouponVO) {
        //1.获取分页信息
        //1.1获取当前用户
        Long userId = UserContext.getUser();
        Page<UserCoupon> page = lambdaQuery().eq(UserCoupon::getStatus, userCouponVO.getStatus())
                .eq(UserCoupon::getUserId, userId)
                .page(userCouponVO.toMpPageDefaultSortByCreateTimeDesc());
        List<UserCoupon> records = page.getRecords();
        if (CollUtils.isEmpty(records)) {
            return PageDTO.empty(page);
        }
        //2.取出couponId
        List<Long> couponIds = records.stream().map(UserCoupon::getCouponId).collect(Collectors.toList());
        //3.根据couponId获取优惠券信息
        List<Coupon> coupons = couponMapper.selectBatchIds(couponIds);
        if (CollUtils.isEmpty(coupons)) {
            return PageDTO.empty(page);
        }
        Map<Long, Coupon> couponMap = coupons.stream().collect(Collectors.toMap(Coupon::getId, c -> c));
        //4.封装vo对象
        List<UserCouponVO> vos = new ArrayList<>();
        for (UserCoupon record : records) {
            Coupon coupon = couponMap.get(record.getCouponId());
            UserCouponVO couponVO = BeanUtils.copyProperties(coupon, UserCouponVO.class);
            vos.add(couponVO);
        }
        return new PageDTO<>(page.getTotal(), page.getSize(), vos);
    }

    //保存用户优惠券
    public void saveUserCoupon(Coupon coupon, Long userId) {
        UserCoupon userCoupon = new UserCoupon();
        userCoupon.setCouponId(coupon.getId());
        userCoupon.setUserId(userId);
        userCoupon.setStatus(UserCouponStatus.UNUSED);
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime termBeginTime = coupon.getTermBeginTime();
        LocalDateTime termEndTime = coupon.getTermEndTime();
        if (termEndTime == null) {
            termBeginTime = now;
            termEndTime = now.plusDays(coupon.getTermDays());
        }
        userCoupon.setTermBeginTime(termBeginTime);
        userCoupon.setTermEndTime(termEndTime);
        save(userCoupon);
    }
}
