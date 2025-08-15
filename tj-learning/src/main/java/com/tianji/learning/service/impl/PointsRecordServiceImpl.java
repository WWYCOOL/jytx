package com.tianji.learning.service.impl;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.tianji.common.utils.CollUtils;
import com.tianji.common.utils.DateUtils;
import com.tianji.common.utils.UserContext;
import com.tianji.learning.constants.RedisConstant;
import com.tianji.learning.domain.po.PointsRecord;
import com.tianji.learning.domain.vo.PointsStatisticsVO;
import com.tianji.learning.enums.PointsRecordType;
import com.tianji.learning.mapper.PointsRecordMapper;
import com.tianji.learning.service.IPointsRecordService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import com.tianji.common.utils.DateUtils;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * <p>
 * 学习积分记录，每个月底清零 服务实现类
 * </p>
 *
 * @author author
 * @since 2025-03-22
 */
@Service
@RequiredArgsConstructor
public class PointsRecordServiceImpl extends ServiceImpl<PointsRecordMapper, PointsRecord> implements IPointsRecordService {

    private final StringRedisTemplate redisTemplate;

    @Override
    public void addPointsRecord(Long userId, int point, PointsRecordType type) {
        PointsRecord pointsRecord = new PointsRecord();
        pointsRecord.setUserId(userId);
        pointsRecord.setType(type);
        pointsRecord.setPoints(point);
        LocalDateTime now = LocalDateTime.now();
        //1.判断当前方式是否有积分上限
        int maxPoints = type.getMaxPoints();
        if (maxPoints != 0) {
            //2.有，需要判断有没有超过
            //2.1查询今日积分
            LocalDateTime startTime = DateUtils.getDayStartTime(now);
            LocalDateTime endTime = DateUtils.getDayEndTime(now);
            List<PointsRecord> pointsRecords = lambdaQuery()
                    .eq(PointsRecord::getUserId, userId)
                    .eq(PointsRecord::getType, type)
                    .between(PointsRecord::getCreateTime, startTime, endTime)
                    .list();

            //将对象转为list
            List<Integer> collect = pointsRecords.stream().map(PointsRecord::getPoints).collect(Collectors.toList());
            //计算元素和
            int sum = collect.stream()
                    .mapToInt(Integer::intValue)
                    .sum();
            //2.2判断是否超过上线
            if (sum > maxPoints) {
                //2.3超过则结束
                return;
            }
            if ((sum + point) > maxPoints) {
                pointsRecord.setPoints(maxPoints - sum);
            }
        }
        //3.没有上限直接保存
        save(pointsRecord);
        //将积分值缓存到redis
        String key = RedisConstant.POINTS_BOARD_KEY_PREFIX + now.format(DateUtils.POINTS_BOARD_SUFFIX_FORMATTER);
        redisTemplate.opsForZSet().incrementScore(key, userId.toString(), pointsRecord.getPoints());
    }

    @Override
    public List<PointsStatisticsVO> getPointsDay() {
        // 1.获取用户
        Long userId = UserContext.getUser();
        // 2.获取日期
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime begin = DateUtils.getDayStartTime(now);
        LocalDateTime end = DateUtils.getDayEndTime(now);
        //3.构建条件
        QueryWrapper<PointsRecord> wrapper = new QueryWrapper<>();
        wrapper.lambda().eq(PointsRecord::getUserId, userId)
                .between(PointsRecord::getCreateTime, begin, end);
        List<PointsRecord> result = baseMapper.queryUserPointsByDate(wrapper);
        if (CollUtils.isEmpty(result)) {
            return CollUtils.emptyList();
        }
        //封装vo
        List<PointsStatisticsVO> vos = new ArrayList<>();
        for (PointsRecord pointsRecord : result) {
            PointsStatisticsVO pointsStatisticsVO = new PointsStatisticsVO();
            pointsStatisticsVO.setPoints(pointsRecord.getPoints());
            pointsStatisticsVO.setType(pointsRecord.getType().getDesc());
            pointsStatisticsVO.setMaxPoints(pointsRecord.getType().getMaxPoints());
            vos.add(pointsStatisticsVO);
        }
        return vos;
    }

    /***
     * 根据表名创建表
     * @param tableName 表名
     */
    @Override
    public void createPointsRecordTable(String tableName) {
        baseMapper.createPointsRecordTable(tableName);
    }
}

