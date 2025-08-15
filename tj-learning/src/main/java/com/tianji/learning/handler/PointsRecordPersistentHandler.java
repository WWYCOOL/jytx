package com.tianji.learning.handler;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.tianji.learning.constants.LearningConstant;
import com.tianji.learning.domain.po.PointsRecord;
import com.tianji.learning.service.IPointsBoardSeasonService;
import com.tianji.learning.service.IPointsRecordService;
import com.tianji.learning.util.TableInfoContext;
import com.xxl.job.core.handler.annotation.XxlJob;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import com.tianji.common.utils.DateUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Component
@RequiredArgsConstructor
@Slf4j
//用户积分定时任务
public class PointsRecordPersistentHandler {
    private final IPointsRecordService pointsRecordService;
    private final IPointsBoardSeasonService pointsBoardSeasonService;

    //定时创建历史用户积分明细表
    @XxlJob("createPointsRecordSeasonTable")
    public void createPointsRecordSeasonTable() {
        //1.查询上个月的日期
        LocalDateTime time = LocalDateTime.now().minusMonths(1);
        //2.获取上个月日期对应的赛季
        Integer season = pointsBoardSeasonService.querySeasonByTime(time);
        if (season == null) {
            // 赛季不存在
            return;
        }
        //根据赛季创建赛季用户积分明细表
        pointsRecordService.createPointsRecordTable(LearningConstant.POINTS_RECORD_TABLE_PREFIX + season);
    }

    //定时将历史赛季的数据存入赛季积分表中
    @XxlJob("insertPointsRecordSeasonTable")
    public void insertPointsRecordSeasonTable() {
        //1.查询上个月的日期
        LocalDateTime time = LocalDateTime.now().minusMonths(1);
        LocalDate monthBegin = DateUtils.getMonthBegin(time.toLocalDate());
        LocalDate monthEnd = DateUtils.getMonthEnd(time.toLocalDate());
        //2.获取上个月日期对应的赛季
        Integer season = pointsBoardSeasonService.querySeasonByTime(time);
        if (season == null) {
            // 赛季不存在
            return;
        }
        //获取当前赛季的用户积分明细
        List<PointsRecord> pointsRecords = pointsRecordService.lambdaQuery()
                .between(PointsRecord::getCreateTime, monthBegin, monthEnd).list();
        //将用户积分明细插入历史赛季用户积分明细表

        //设置动态表名
        TableInfoContext.setInfo(LearningConstant.POINTS_RECORD_TABLE_PREFIX + season);
        pointsRecords.forEach(p -> {
            p.setId(null);
        });
        //批量将历史积分明细插入赛季历史积分明细
        pointsRecordService.saveBatch(pointsRecords);
        TableInfoContext.removeInfo();
    }

    @XxlJob("cleanHistoryPointsRecord")
    public void cleanHistoryPointsRecord() {
        //1.查询上个月的日期
        LocalDateTime time = LocalDateTime.now().minusMonths(1);
        LocalDate monthBegin = DateUtils.getMonthBegin(time.toLocalDate());
        LocalDate monthEnd = DateUtils.getMonthEnd(time.toLocalDate());
        //构造删除条件
        LambdaQueryWrapper<PointsRecord> wrapper = new LambdaQueryWrapper<>();
        wrapper.between(PointsRecord::getCreateTime, monthBegin, monthEnd);
        //删除历史积分明细
        pointsRecordService.remove(wrapper);
    }
}
