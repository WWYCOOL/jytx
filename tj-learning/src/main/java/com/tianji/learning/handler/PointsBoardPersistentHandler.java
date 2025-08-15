package com.tianji.learning.handler;

import com.tianji.common.utils.CollUtils;
import com.tianji.common.utils.DateUtils;
import com.tianji.learning.constants.LearningConstant;
import com.tianji.learning.constants.RedisConstant;
import com.tianji.learning.domain.po.PointsBoard;
import com.tianji.learning.service.IPointsBoardSeasonService;
import com.tianji.learning.service.IPointsBoardService;
import com.tianji.learning.service.IPointsRecordService;
import com.tianji.learning.util.TableInfoContext;
import com.xxl.job.core.context.XxlJobHelper;
import com.xxl.job.core.handler.annotation.XxlJob;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;

import java.time.LocalDateTime;
import java.util.List;

@Component
@RequiredArgsConstructor
@Slf4j
//排行榜定时任务
public class PointsBoardPersistentHandler {
    private final IPointsBoardService pointsBoardService;
    private final IPointsBoardSeasonService pointsBoardSeasonService;
    private final StringRedisTemplate redisTemplate;

    //定时任务创建上个赛季结算表
    @XxlJob("createPointsBoardTable")
    public void createPointsBoardTableOfLastSeason() {
        //查询上个月的日期
        LocalDateTime time = LocalDateTime.now().minusMonths(1);
        //查询赛季
        Integer season = pointsBoardSeasonService.querySeasonByTime(time);
        if (season == null) {
            // 赛季不存在
            return;
        }
        //根据赛季创建赛季结算表
        pointsBoardService.createPointsBoardTable(LearningConstant.POINTS_BOARD_TABLE_PREFIX + season);
    }

    //定时任务持久化历史榜单
    @XxlJob("savePointsBoardTable2DB")
    public void savePointsBoardTable2DB() {
        //查询上个月的日期
        LocalDateTime time = LocalDateTime.now().minusMonths(1);
        //查询赛季
        Integer season = pointsBoardSeasonService.querySeasonByTime(time);
        // 2.2.将表名存入ThreadLocal
        TableInfoContext.setInfo(LearningConstant.POINTS_BOARD_TABLE_PREFIX + season);
        //拼接key
        String key = RedisConstant.POINTS_BOARD_KEY_PREFIX + time.format(DateUtils.POINTS_BOARD_SUFFIX_FORMATTER);
        //分页查询积分榜单
        int index = XxlJobHelper.getShardIndex();
        int total = XxlJobHelper.getShardTotal();
        log.info("执行器编号{}", index);
        log.info("执行器数量{}", total);
        int pageNo = index + 1;
        int pageSize = 5;
        //循环分批查询
        while (true) {
            List<PointsBoard> pointsBoards = pointsBoardService.queryCurrentBoardList(key, pageNo, pageSize);
            if (CollUtils.isEmpty(pointsBoards)) {
                break;
            }
            pointsBoards.forEach(p -> {
                p.setRank(p.getId().intValue());
                p.setRank(null);
            });
            //持久化到DB
            pointsBoardService.saveBatch(pointsBoards);
            //翻页
            pageNo += total;
        }
        TableInfoContext.removeInfo();

    }

    //创建历史榜单表和持久化数据完成，删除redis的历史排行榜数据
    @XxlJob("removePointsBoardFromRedis")
    public void removePointsBoardFromRedis() {
        //查询上个月的日期
        LocalDateTime time = LocalDateTime.now().minusMonths(1);
        //拼接key
        String key = RedisConstant.POINTS_BOARD_KEY_PREFIX + time.format(DateUtils.POINTS_BOARD_SUFFIX_FORMATTER);
        redisTemplate.unlink(key);
    }
}
