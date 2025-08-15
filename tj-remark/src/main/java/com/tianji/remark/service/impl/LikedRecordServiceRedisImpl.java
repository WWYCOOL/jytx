package com.tianji.remark.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.tianji.api.dto.remark.LikesTimesDTO;
import com.tianji.common.autoconfigure.mq.RabbitMqHelper;
import com.tianji.common.constants.MqConstants;
import com.tianji.common.utils.CollUtils;
import com.tianji.common.utils.StringUtils;
import com.tianji.common.utils.UserContext;
import com.tianji.remark.constants.RedisConstants;
import com.tianji.remark.domain.dto.LikeRecordFormDTO;
import com.tianji.remark.domain.dto.LikedTimesDTO;
import com.tianji.remark.domain.po.LikedRecord;
import com.tianji.remark.mapper.LikedRecordMapper;
import com.tianji.remark.service.ILikedRecordService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.connection.StringRedisConnection;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ZSetOperations;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * <p>
 * 点赞记录表 服务实现类
 * </p>
 *
 * @author author
 * @since 2025-03-18
 */
@Service
@RequiredArgsConstructor
public class LikedRecordServiceRedisImpl extends ServiceImpl<LikedRecordMapper, LikedRecord> implements ILikedRecordService {
    private final RabbitMqHelper rabbitMqHelper;
    private final StringRedisTemplate redisTemplate;

    @Override
    public void addOrReLike(LikeRecordFormDTO likeRecordFormDTO) {
        //1.基于dto判断是点赞还是取消
        boolean success = likeRecordFormDTO.getLiked() ? like(likeRecordFormDTO) : unlike(likeRecordFormDTO);
        //2.判断是否执行成功，失败则直接返回
        if (!success) {
            return;
        }
        //3.如果执行成功统计点赞数缓存到redis
//       //3.1获取点赞数量
        Long likedTimes = redisTemplate.opsForSet().size(RedisConstants.LIKE_BIZ_KEY_PREFIX + likeRecordFormDTO.getBizId());
        if (likedTimes == null) {
            return;
        }
        String key = RedisConstants.LIKES_TIMES_KEY_PREFIX + likeRecordFormDTO.getBizType();
        redisTemplate.opsForZSet().add(key,
                likeRecordFormDTO.getBizId().toString(),
                likedTimes);

    }

    @Override
    public Set<Long> isBizLiked(List<Long> bizIds) {
        Long userId = UserContext.getUser();
        //redis批量处理
        List<Object> objects = redisTemplate.executePipelined((RedisCallback<Object>) connection -> {
            StringRedisConnection src = (StringRedisConnection) connection;
            for (Long bizId : bizIds) {
                src.sIsMember(RedisConstants.LIKE_BIZ_KEY_PREFIX + bizId, userId.toString());
            }
            return null;
        });
        //stream流，将结果
        return IntStream.range(0, bizIds.size())
                .filter(i -> (boolean) objects.get(i))
                .mapToObj(bizIds::get)
                .collect(Collectors.toSet());
    }

    //读取点赞数量并一处redis缓存
    @Override
    public void readLikedTimesAndSendMessage(String type, Long bizMaxSize) {
        //读取redis的点赞数据
        Set<ZSetOperations.TypedTuple<String>> typedTuples = redisTemplate.opsForZSet()
                .popMin(RedisConstants.LIKES_TIMES_KEY_PREFIX + type, bizMaxSize);
        if (CollUtils.isEmpty(typedTuples)) {
            return;
        }
        //将查询的数据返回并删除，封装到list集合中
        List<LikesTimesDTO> list = new ArrayList<>();
        for (ZSetOperations.TypedTuple<String> typedTuple : typedTuples) {
            String bizId = typedTuple.getValue();
            Double likedTimes = typedTuple.getScore();
            if (bizId == null || likedTimes == null) {
                continue;
            }
            LikesTimesDTO likesTimesDTO = LikesTimesDTO.of(likedTimes.intValue(), Long.valueOf(bizId));
            list.add(likesTimesDTO);
        }
        //发送mq消息
        rabbitMqHelper.send(MqConstants.Exchange.LIKE_RECORD_EXCHANGE,
                StringUtils.format(MqConstants.Key.LIKED_TIMES_KEY_TEMPLATE, type),
                list);
    }

    private boolean like(LikeRecordFormDTO likeRecordFormDTO) {
        Long userId = UserContext.getUser();
        String key = RedisConstants.LIKE_BIZ_KEY_PREFIX + likeRecordFormDTO.getBizId();
        Long success = redisTemplate.opsForSet().add(key, userId.toString());
        return success != null && success > 0;
    }

    private boolean unlike(LikeRecordFormDTO likeRecordFormDTO) {
        Long userId = UserContext.getUser();
        String key = RedisConstants.LIKE_BIZ_KEY_PREFIX + likeRecordFormDTO.getBizId();
        Long success = redisTemplate.opsForSet().remove(key, userId.toString());
        return success != null && success > 0;
    }

}
