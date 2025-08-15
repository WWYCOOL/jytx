package com.tianji.learning.mq;

import com.tianji.common.constants.MqConstants;
import com.tianji.learning.enums.PointsRecordType;
import com.tianji.learning.service.IPointsRecordService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.ExchangeTypes;
import org.springframework.amqp.rabbit.annotation.Exchange;
import org.springframework.amqp.rabbit.annotation.Queue;
import org.springframework.amqp.rabbit.annotation.QueueBinding;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class LearningPointsMQ {
    private final IPointsRecordService pointsRecordService;

    //- 写问答 积分+5 每日获得上限为20分
    @RabbitListener(bindings = @QueueBinding(
            value = @Queue(value = "qa.points.queue", durable = "true"),
            exchange = @Exchange(name = MqConstants.Exchange.LEARNING_EXCHANGE, type = ExchangeTypes.TOPIC),
            key = MqConstants.Key.WRITE_REPLY
    ))
    public void learningWriteReplyMessage(Long userId) {
        log.info("监听到了用户：{},写回答增加积分", userId);
        pointsRecordService.addPointsRecord(userId, 5, PointsRecordType.QA);
    }

    // 1. 签到规则
    //连续7天奖励10分  连续14天 奖励20  连续28天奖励40分， 每月签到进度当月第一天重置
    @RabbitListener(bindings = @QueueBinding(
            value = @Queue(value = "sign.points.queue", durable = "true"),
            exchange = @Exchange(name = MqConstants.Exchange.LEARNING_EXCHANGE, type = ExchangeTypes.TOPIC),
            key = MqConstants.Key.SIGN_IN
    ))
    public void learningSignInMessage(SignInMessage message) {
        log.info("监听到了用户：{},签到增加积分", message.getUserId());
        pointsRecordService.addPointsRecord(message.getUserId(), message.getPoints(), PointsRecordType.SIGN);
    }

    // 学习规则
    //每学习一小节，积分+10，每天获得上限50分
    @RabbitListener(bindings = @QueueBinding(
            value = @Queue(value = "section.points.queue", durable = "true"),
            exchange = @Exchange(name = MqConstants.Exchange.LEARNING_EXCHANGE, type = ExchangeTypes.TOPIC),
            key = MqConstants.Key.LEARN_SECTION
    ))
    public void learningSectionMessage(Long userId) {
        log.info("监听到了用户：{},学习增加积分", userId);
        pointsRecordService.addPointsRecord(userId, 10, PointsRecordType.LEARNING);
    }
    //- 写评价 积分+10
}
