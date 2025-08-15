package com.tianji.promotion.service.impl;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.tianji.common.domain.dto.PageDTO;
import com.tianji.common.utils.CollUtils;
import com.tianji.promotion.constant.PromotionConstant;
import com.tianji.promotion.domain.po.Coupon;
import com.tianji.promotion.domain.po.ExchangeCode;
import com.tianji.promotion.domain.query.CodeQuery;
import com.tianji.promotion.domain.vo.CodePageVO;
import com.tianji.promotion.mapper.ExchangeCodeMapper;
import com.tianji.promotion.service.IExchangeCodeService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.tianji.promotion.utils.CodeUtil;
import org.springframework.data.redis.core.BoundValueOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static com.tianji.promotion.constant.PromotionConstant.*;

/**
 * <p>
 * 兑换码 服务实现类
 * </p>
 *
 * @author author
 * @since 2025-03-30
 */
@Service
public class ExchangeCodeServiceImpl extends ServiceImpl<ExchangeCodeMapper, ExchangeCode> implements IExchangeCodeService {

    private final BoundValueOperations<String, String> operations;
    private final StringRedisTemplate redisTemplate;

    public ExchangeCodeServiceImpl(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
        this.operations = redisTemplate.boundValueOps(COUPON_CODE_SERIAL_KEY);
    }

    @Override
    //指定使用ioc中的哪个线程池
    @Async("generateExchangeCodeExecutor")
    public void asyncGenerateCode(Coupon coupon) {
        //1.获取redis自增序列号
        //1.1获取生成的兑换码数量
        Integer totalNum = coupon.getTotalNum();
        //从redis获取自增id
        Long result = operations.increment(totalNum);
        if (result == null) {
            return;
        }
        int maxSerialNum = result.intValue();
        ArrayList<ExchangeCode> codeList = new ArrayList<>(totalNum);
        //2.生成兑换码
        for (int SerialNum = maxSerialNum - totalNum + 1; SerialNum < maxSerialNum; SerialNum++) {
            String code = CodeUtil.generateCode(SerialNum, coupon.getId());
            ExchangeCode exchangeCode = ExchangeCode.builder().id(SerialNum)
                    .code(code)
                    .exchangeTargetId(coupon.getId())
                    .expiredTime(coupon.getIssueEndTime()).build();
            codeList.add(exchangeCode);
        }
        //3.保存到数据库
        saveBatch(codeList);
        //保存当前优惠券最大自增序列（id）到redis
        redisTemplate.opsForZSet().add(PromotionConstant.COUPON_CODE_RANGE_KEY,
                coupon.getId().toString(), maxSerialNum);
    }

    @Override
    public PageDTO<CodePageVO> pageCode(CodeQuery query) {
        Page<ExchangeCode> page = lambdaQuery()
                .eq(ExchangeCode::getExchangeTargetId, query.getCouponId())
                .eq(ExchangeCode::getStatus, query.getStatus())
                .page(query.toMpPageDefaultSortByCreateTimeDesc());
        if (query.getCouponId() == null) {
            return PageDTO.empty(page);
        }
        List<ExchangeCode> records = page.getRecords();
        List<CodePageVO> vos = records.stream().map(record -> {
                    CodePageVO vo = new CodePageVO();
                    vo.setId(record.getId());
                    vo.setCode(record.getCode());
                    return vo;
                })
                .collect(Collectors.toList());

        return new PageDTO<>(page.getTotal(), page.getPages(), vos);
    }

    @Override
    public boolean updateExchangeMark(long serialNum, boolean b) {
        Boolean setBit = redisTemplate.opsForValue().setBit(COUPON_CODE_MAP_KEY, serialNum, b);
        return setBit != null && setBit;
    }

    @Override
    public Long exchangeTargetId(long serialNum) {
        // 1.查询score值比当前序列号大的第一个优惠券
        Set<String> results = redisTemplate.opsForZSet().rangeByScore(
                COUPON_CODE_RANGE_KEY, serialNum, serialNum + 5000, 0L, 1L);
        if (CollUtils.isEmpty(results)) {
            return null;
        }
        // 2.数据转换
        String next = results.iterator().next();
        return Long.parseLong(next);
    }
}
