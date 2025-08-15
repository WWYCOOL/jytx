package com.tianji.learning.mq;

import com.tianji.api.dto.trade.OrderBasicDTO;
import com.tianji.common.constants.MqConstants;
import com.tianji.learning.service.ILearningLessonService;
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
public class LearningLessonMQ {
    private final ILearningLessonService learningLessonService;

    //监听支付成功队列,添加课程到课程表
    @RabbitListener(bindings = @QueueBinding(
            value = @Queue(value = "learning.lesson.pay.queue", durable = "true"),
            exchange = @Exchange(name = MqConstants.Exchange.ORDER_EXCHANGE, type = ExchangeTypes.TOPIC),
            key = MqConstants.Key.ORDER_PAY_KEY
    ))
    public void listenAddLesson(OrderBasicDTO orderBasicDTO) {
        //健壮性判断
        if (orderBasicDTO == null || orderBasicDTO.getOrderId() == null || orderBasicDTO.getUserId() == null) {
            log.error("数据有误");
            return;
        }
        log.debug("监听到用户{}的订单{}，需要添加到课程{}到课程表", orderBasicDTO.getUserId(), orderBasicDTO.getOrderId(), orderBasicDTO.getCourseIds());

        learningLessonService.addUserLesson(orderBasicDTO.getUserId(), orderBasicDTO.getCourseIds());
    }
    //退款后立即删除课程
    @RabbitListener(bindings = @QueueBinding(
            value = @Queue(value = "learning.lesson.refund.queue", durable = "true"),
            exchange = @Exchange(name = MqConstants.Exchange.ORDER_EXCHANGE, type = ExchangeTypes.TOPIC),
            key = MqConstants.Key.ORDER_REFUND_KEY
    ))
    public void listenRefundLesson(OrderBasicDTO orderBasicDTO) {
        //健壮性判断
        if (orderBasicDTO == null || orderBasicDTO.getOrderId() == null || orderBasicDTO.getUserId() == null) {
            log.error("数据有误");
            return;
        }
        log.debug("监听到用户{}删除课程{}", orderBasicDTO.getUserId(), orderBasicDTO.getCourseIds());

        learningLessonService.deleteUserLesson(orderBasicDTO);
    }
}
