package com.tianji.learning.service.impl;

import com.tianji.common.autoconfigure.mq.RabbitMqHelper;
import com.tianji.common.constants.MqConstants;
import com.tianji.common.exceptions.BizIllegalException;
import com.tianji.common.utils.*;
import com.tianji.learning.constants.RedisConstant;
import com.tianji.learning.domain.po.SignRecord;
import com.tianji.learning.domain.vo.SignResultVO;
import com.tianji.learning.mapper.SignRecordMapper;
import com.tianji.learning.mq.SignInMessage;
import com.tianji.learning.service.ISignRecordService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.connection.BitFieldSubCommands;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.validation.BindException;

import java.time.LocalDateTime;
import java.util.List;

/**
 * <p>
 * 签到记录表 服务实现类
 * </p>
 *
 * @author author
 * @since 2025-03-22
 */
@Service
@RequiredArgsConstructor
public class SignRecordServiceImpl extends ServiceImpl<SignRecordMapper, SignRecord> implements ISignRecordService {
    private final StringRedisTemplate redisTemplate;
    private final RabbitMqHelper mqHelper;

    @Override
    public SignResultVO addSignRecords() {
        //1.签到
        //1.1获取登录用户
        Long userId = UserContext.getUser();
        //1.2获取日期
        LocalDateTime now = LocalDateTime.now();
        //1.3拼接key
        String key = RedisConstant.SING_RECORD_KEY_PREFIX + userId + now.format(DateUtils.SIGN_DATE_SUFFIX_FORMATTER);
        //1.4计算offset
        //因为从0开始所以天数-1
        int offset = now.getDayOfMonth() - 1;
        //1.5保存签到信息
        Boolean setBit = redisTemplate.opsForValue().setBit(key, offset, true);
        if (BooleanUtils.isTrue(setBit)) {
            throw new BizIllegalException("不允许重复签到");
        }
        //2.计算连续签到次数
        int signDays = countSignDays(key, offset + 1);

        //3。计算积分
        // 3.计算签到得分
        int rewardPoints = 0;
        switch (signDays) {
            case 7:
                rewardPoints = 10;
                break;
            case 14:
                rewardPoints = 20;
                break;
            case 28:
                rewardPoints = 40;
                break;
        }
        //4.保存积分明细
        mqHelper.send(MqConstants.Exchange.LEARNING_EXCHANGE, MqConstants.Key.SIGN_IN, SignInMessage.of(userId,rewardPoints+5));
        SignResultVO vo = new SignResultVO();
        vo.setSignDays(signDays);
        vo.setRewardPoints(rewardPoints);
        vo.setSignPoints(5);
        return vo;
    }

    @Override
    public List<Long> getSignDayNum() {
        //1.1获取登录用户
        Long userId = UserContext.getUser();
        //1.2获取日期
        LocalDateTime now = LocalDateTime.now();
        //1.3拼接key
        String key = RedisConstant.SING_RECORD_KEY_PREFIX + userId + now.format(DateUtils.SIGN_DATE_SUFFIX_FORMATTER);
        //获取本月的签到数
        int offset = now.getDayOfMonth();
        List<Long> result = redisTemplate.opsForValue()
                .bitField(key, BitFieldSubCommands.create().get(BitFieldSubCommands.BitFieldType.unsigned(offset)).valueAt(0));
        if (CollUtils.isEmpty(result)) {
            return CollUtils.emptyList();
        }
        return result;
    }

    private int countSignDays(String key, int i) {
        // 1.获取本月从第一天开始，到今天为止的所有签到记录
        List<Long> result = redisTemplate.opsForValue().bitField(key, BitFieldSubCommands.create().get(BitFieldSubCommands.BitFieldType.unsigned(i)).valueAt(0));
        if (CollUtils.isEmpty(result)) {
            return 0;
        }
        int num = result.get(0).intValue();
        //2.定义计数器
        int count = 0;
        while ((num & 1) == 1) {
            count++;
            num >>>= 1;
        }
        return count;
    }
}
